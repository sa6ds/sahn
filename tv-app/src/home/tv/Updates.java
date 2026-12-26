package home.tv;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

// New versions, from this app's releases on GitHub. Nothing is downloaded until Update is pressed, and
// Android asks once more before it installs anything.
// state: idle, checking, latest, ready, downloading, asking, failed
final class Updates {
    static final String DONE = "home.tv.INSTALL_STATUS";
    static final long BIGGEST = 60L << 20;
    static final ExecutorService line = Executors.newSingleThreadExecutor();
    static final Handler main = new Handler(Looper.getMainLooper());
    static volatile String state = "idle", version = "", notes = "", why = "";
    static volatile int percent;
    static String url, digest;
    static long size;
    static Page page; // who to tell

    static String have(Context c) {
        try { return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName; } catch (PackageManager.NameNotFoundException e) { return "0"; }
    }

    static String json(Context c) {
        try {
            return new JSONObject().put("state", state).put("have", have(c)).put("version", version).put("notes", notes).put("why", why).put("percent", percent).toString();
        } catch (JSONException e) { return "{}"; }
    }

    static void tell(Context c, String now) {
        state = now;
        main.post(() -> { if (page != null && page.ready) page.js("window.tvUpdate&&tvUpdate(" + json(c) + ")"); });
    }

    static void fail(Context c, String reason) { why = reason; tell(c, "failed"); }

    // 1.10 is newer than 1.9
    static boolean newer(String a, String b) {
        String[] x = a.split("\\."), y = b.split("\\.");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            int d = part(x, i) - part(y, i);
            if (d != 0) return d > 0;
        }
        return false;
    }

    static int part(String[] v, int i) {
        try { return i < v.length ? Integer.parseInt(v[i].replaceAll("\\D.*", "")) : 0; } catch (NumberFormatException e) { return 0; }
    }

    static boolean busy() { return state.equals("checking") || state.equals("downloading"); } // not "asking": someone can press Home on Android's question

    static void check(Context c) {
        if (busy()) return;
        tell(c, "checking");
        line.execute(() -> {
            try {
                JSONObject r = new JSONObject(new String(Page.get(c.getString(R.string.updates)), StandardCharsets.UTF_8));
                String v = r.getString("tag_name").replaceFirst("^v", "");
                JSONArray files = r.getJSONArray("assets");
                url = null;
                for (int i = 0; i < files.length(); i++) {
                    JSONObject f = files.getJSONObject(i);
                    if (!f.getString("name").equals("sahn.apk")) continue;
                    url = f.getString("browser_download_url");
                    size = f.getLong("size");
                    digest = f.isNull("digest") ? "" : f.optString("digest");
                }
                version = v;
                notes = r.isNull("body") ? "" : r.optString("body");
                tell(c, url != null && url.startsWith(c.getString(R.string.updates_from)) && newer(v, have(c)) ? "ready" : "latest");
            } catch (IOException | JSONException | RuntimeException e) { fail(c, "Couldn't check. Is the internet working?"); }
        });
    }

    static void install(Context c) {
        if (busy() || url == null) return;
        percent = 0;
        tell(c, "downloading");
        line.execute(() -> {
            File f = new File(c.getCacheDir(), "sahn.apk");
            try {
                download(c, f);
                String bad = wrong(c, f);
                if (bad != null) { fail(c, bad); return; }
                tell(c, "asking");
                hand(c, f);
            } catch (IOException | RuntimeException e) { fail(c, "The download didn't finish. Try again."); }
            finally { f.delete(); }
        });
    }

    static void download(Context c, File to) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
        h.setConnectTimeout(10000);
        h.setReadTimeout(20000);
        h.setRequestProperty("User-Agent", "Sahn");
        if (h.getResponseCode() != 200) { h.disconnect(); throw new IOException("status"); }
        long got = 0;
        try (InputStream i = h.getInputStream(); OutputStream o = new FileOutputStream(to)) {
            byte[] b = new byte[32768];
            for (int n; (n = i.read(b)) > 0; ) {
                o.write(b, 0, n);
                got += n;
                if (got > BIGGEST) throw new IOException("too big");
                int p = size > 0 ? (int) Math.min(100, got * 100 / size) : 0;
                if (p >= percent + 5) { percent = p; tell(c, "downloading"); }
            }
        }
        if (size > 0 && got != size) throw new IOException("cut short");
    }

    // Only this app, newer, whole, and signed with the same key as the one that's running.
    static String wrong(Context c, File f) throws IOException {
        if (digest.startsWith("sha256:") && !digest.substring(7).equalsIgnoreCase(sha256(f))) return "The download was damaged. Try again.";
        PackageManager pm = c.getPackageManager();
        PackageInfo in = pm.getPackageArchiveInfo(f.getPath(), PackageManager.GET_SIGNATURES), me;
        try { me = pm.getPackageInfo(c.getPackageName(), PackageManager.GET_SIGNATURES); } catch (PackageManager.NameNotFoundException e) { return "Couldn't check the update."; }
        if (in == null || !c.getPackageName().equals(in.packageName) || in.versionCode <= me.versionCode) return "That file isn't a newer Sahn, so it wasn't installed.";
        if (in.signatures == null || in.signatures.length == 0 || !set(in.signatures).equals(set(me.signatures))) return "That file wasn't made by Sahn, so it wasn't installed.";
        return null;
    }

    static Set<Signature> set(Signature[] s) { return new HashSet<>(Arrays.asList(s)); }

    static String sha256(File f) throws IOException {
        try (InputStream i = new FileInputStream(f)) {
            MessageDigest d = MessageDigest.getInstance("SHA-256");
            byte[] b = new byte[32768];
            for (int n; (n = i.read(b)) > 0; ) d.update(b, 0, n);
            StringBuilder o = new StringBuilder();
            for (byte x : d.digest()) o.append(String.format("%02x", x));
            return o.toString();
        } catch (java.security.NoSuchAlgorithmException e) { throw new IOException(e); }
    }

    static void hand(Context c, File f) throws IOException {
        PackageInstaller pi = c.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams p = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        p.setAppPackageName(c.getPackageName());
        p.setSize(f.length());
        if (Build.VERSION.SDK_INT >= 31) p.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED); // Update was already pressed
        int id = pi.createSession(p);
        try (PackageInstaller.Session s = pi.openSession(id)) {
            try (InputStream i = new FileInputStream(f); OutputStream o = s.openWrite("sahn", 0, f.length())) {
                byte[] b = new byte[32768];
                for (int n; (n = i.read(b)) > 0; ) o.write(b, 0, n);
                s.fsync(o);
            }
            s.commit(PendingIntent.getBroadcast(c, id, new Intent(DONE).setClass(c, Answer.class), PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0)).getIntentSender());
        }
    }

    // What Android says about the install, and the first moment after one.
    public static class Answer extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent i) {
            c = c.getApplicationContext();
            if (Intent.ACTION_MY_PACKAGE_REPLACED.equals(i.getAction())) { Apps.start(c, new Intent(c, MainActivity.class)); return; }
            if (!DONE.equals(i.getAction())) return;
            int s = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
            if (s == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                Intent ask = i.getParcelableExtra(Intent.EXTRA_INTENT);
                if (ask == null) { fail(c, "Android couldn't ask about the update."); return; }
                HomeService.pause(false); // Android's question would be behind this page
                Apps.start(c, ask);
                return;
            }
            if (s == PackageInstaller.STATUS_SUCCESS) return; // this app is about to be replaced
            HomeService.pausedUntil = 0;
            if (s == PackageInstaller.STATUS_FAILURE_ABORTED) tell(c, "ready"); // they said no
            else fail(c, s == PackageInstaller.STATUS_FAILURE_STORAGE ? "The TV is out of space." : "The TV didn't install it. Try again.");
            if (HomeService.running != null) HomeService.running.show();
        }
    }
}
