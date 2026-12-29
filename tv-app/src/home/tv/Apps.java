package home.tv;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.media.tv.TvContract;
import android.media.tv.TvInputInfo;
import android.media.tv.TvInputManager;
import android.net.Uri;
import android.os.Build;
import android.widget.Toast;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

// The only apps the page can open.
final class Apps {
    static final String APPSTORE = HomeService.APPSTORE;
    static final Map<String, String> PACKAGES = new HashMap<>();
    static {
        PACKAGES.put("YouTube", "com.amazon.firetv.youtube");
        PACKAGES.put("Netflix", "com.netflix.ninja");
        PACKAGES.put("Prime Video", "com.amazon.firebat");
        PACKAGES.put("Apple TV", "com.apple.atve.amazon.appletv");
        PACKAGES.put("AirPlay", "com.apple.airplay.amazon.airplay");
        PACKAGES.put("Internet", "com.amazon.cloud9");
        PACKAGES.put("Appstore", "com.amazon.venezia");
        PACKAGES.put("Hulu", "com.hulu.plus");
        PACKAGES.put("Disney+", "com.disney.disneyplus");
    }
    // The same apps on TVs that aren't Amazon's.
    static final Map<String, String> ELSEWHERE = new HashMap<>();
    static {
        ELSEWHERE.put("YouTube", "com.google.android.youtube.tv");
        ELSEWHERE.put("Prime Video", "com.amazon.amazonvideo.livingroom");
        ELSEWHERE.put("Apple TV", "com.apple.atve.androidtv.appletv");
        ELSEWHERE.put("Hulu", "com.hulu.livingroomplus");
        ELSEWHERE.put("Appstore", "com.android.vending");
    }

    static Boolean amazon;

    // Is this a Fire TV?
    static boolean fire(Context c) {
        if (amazon == null) amazon = "Amazon".equalsIgnoreCase(Build.MANUFACTURER) || c.getPackageManager().hasSystemFeature("amazon.hardware.fire_tv");
        return amazon;
    }

    static String called(Context c, String name) {
        String other = fire(c) ? null : ELSEWHERE.get(name);
        return other != null ? other : PACKAGES.get(name);
    }

    static Intent shop(Context c, String p) {
        return new Intent(Intent.ACTION_VIEW, Uri.parse((fire(c) ? "amzn://apps/android?p=" : "market://details?id=") + p));
    }

    static List<ResolveInfo> all(PackageManager pm) {
        List<ResolveInfo> l = pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER), 0);
        for (ResolveInfo r : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0))
            if ((r.activityInfo.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) == 0) l.add(r); // apps made for phones too, but none of Amazon's own parts
        return l;
    }

    // Every app on this TV that can be opened: name and package.
    // What's installed and plugged in, looked up on the side so the page never waits for it.
    static volatile String known, ports;

    static void refresh(final Context c) {
        Store.LISTS.execute(() -> {
            try { known = installed(c); ports = inputs(c); } catch (RuntimeException e) { /* try again next time */ }
        });
    }

    static long updated(Context c, String p) {
        try { return c.getPackageManager().getPackageInfo(p, 0).lastUpdateTime; } catch (PackageManager.NameNotFoundException | RuntimeException e) { return 0; }
    }

    static String installed(Context c) {
        PackageManager pm = c.getPackageManager();
        JSONArray o = new JSONArray();
        Set<String> seen = new HashSet<>();
        seen.add(c.getPackageName());
        try {
            for (String n : new String[] {"YouTube", "Netflix", "Prime Video", "Apple TV", "Hulu", "Disney+"}) { // by the names the page knows
                String p = called(c, n);
                if (seen.add(p) && (pm.getLeanbackLaunchIntentForPackage(p) != null || pm.getLaunchIntentForPackage(p) != null)) o.put(new JSONObject().put("n", n).put("p", p));
            }
            for (String p : new String[] {"com.apple.airplay.amazon.airplay", "com.amazon.cloud9", APPSTORE, "com.android.vending", "com.amazon.avod"}) seen.add(p); // under Tools, or a part of Prime Video
            for (ResolveInfo r : all(pm)) if (seen.add(r.activityInfo.packageName))
                o.put(new JSONObject().put("n", r.activityInfo.applicationInfo.loadLabel(pm).toString()).put("p", r.activityInfo.packageName));
        } catch (JSONException e) { /* leave it out */ }
        return o.toString();
    }

    // What is plugged into the HDMI ports: the port's name and, when it says so, the device's.
    static String inputs(Context c) {
        JSONArray o = new JSONArray();
        try {
            TvInputManager m = (TvInputManager) c.getSystemService(Context.TV_INPUT_SERVICE);
            List<TvInputInfo> l = m.getTvInputList();
            for (TvInputInfo port : l) {
                if (port.getType() != TvInputInfo.TYPE_HDMI || port.getParentId() != null) continue;
                String device = "";
                for (TvInputInfo d : l) if (port.getId().equals(d.getParentId())) device = d.loadLabel(c).toString();
                if (device.isEmpty() && m.getInputState(port.getId()) != TvInputManager.INPUT_STATE_CONNECTED) continue;
                o.put(new JSONObject().put("p", port.loadLabel(c).toString().replace(" ", "")).put("n", device));
            }
        } catch (JSONException | RuntimeException e) { /* no inputs to show */ }
        return o.toString();
    }

    // Fire TV only lets Amazon's apps do this (see HomeService.openInput).
    static void input(Context c, String port) {
        TvInputManager m = (TvInputManager) c.getSystemService(Context.TV_INPUT_SERVICE);
        if (m != null) for (TvInputInfo t : m.getTvInputList())
            if (t.isPassthroughInput() && t.loadLabel(c).toString().replace(" ", "").equals(port)) { start(c, new Intent(Intent.ACTION_VIEW, TvContract.buildChannelUriForPassthroughInput(t.getId()))); return; }
        Toast.makeText(c, "Couldn't open that", Toast.LENGTH_SHORT).show();
    }

    static boolean canOpen(PackageManager pm, String p) {
        for (ResolveInfo r : all(pm)) if (r.activityInfo.packageName.equals(p)) return true;
        return false;
    }

    // The Appstore page of an app that isn't on this TV yet.
    static void find(Context c, String p) {
        if (!p.matches("[\\w.]+")) { open(c, "Appstore"); return; }
        HomeService.pause(false);
        start(c, shop(c, p));
    }

    // The TV's own page about an app: removing it, its storage, its permissions.
    static void about(Context c, String p) {
        HomeService.pause(true);
        start(c, new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", p, null)));
    }

    static void open(Context c, String name) {
        HomeService s = HomeService.running;
        if (name.equals("TV settings")) {
            HomeService.pause(true); // the TV's settings live inside Amazon's home screen
            if (!fire(c)) { start(c, new Intent(android.provider.Settings.ACTION_SETTINGS)); return; }
            start(c, new Intent("amazon.intent.action.MAINSETTINGS").addCategory("android.intent.category.MAINSETTINGS")
                    .setComponent(new ComponentName(HomeService.AMAZON_HOME, "com.amazon.tv.launcher.ui.MainSettingsActivity")));
            return;
        }
        if (name.matches("pluto:[0-9a-f]{12,40}")) { start(c, new Intent(Intent.ACTION_VIEW, Uri.parse("plutotv://live-tv/" + name.substring(6))).setPackage("tv.pluto.android")); return; }
        if (name.equals("live")) { start(c, new Intent(Intent.ACTION_VIEW, Uri.parse("livetv://showEpg"))); return; }
        if (name.startsWith("input:")) { if (!fire(c)) input(c, name.substring(6)); else if (s != null) s.openInput(name.substring(6)); return; }
        if (name.equals("Amazon home")) { if (s != null) s.amazonHome(); return; }
        PackageManager pm = c.getPackageManager();
        String known = called(c, name), p = known != null ? known : canOpen(pm, name) ? name : null;
        if (p == null) return;
        String label = name;
        try { if (known == null) label = pm.getApplicationInfo(p, 0).loadLabel(pm).toString(); } catch (PackageManager.NameNotFoundException e) { /* the package's name will do */ }
        final String title = label;
        Intent i = pm.getLeanbackLaunchIntentForPackage(p);
        if (i == null) i = pm.getLaunchIntentForPackage(p);
        boolean store = p.equals(called(c, "Appstore"));
        if (i == null) { // not installed: its page in the Appstore
            store = true;
            i = shop(c, p);
        }
        final Intent go = i;
        if (store) { HomeService.pause(false); start(c, go); }
        else if (s != null && fire(c) && s.justPressedHome()) s.launchThroughAmazon(title, () -> start(c, go), 0);
        else start(c, go);
    }

    static void video(Context c, String id) {
        start(c, new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=" + id)).setPackage(called(c, "YouTube")));
    }

    static void start(Context c, Intent i) {
        try { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
        catch (RuntimeException e) { Toast.makeText(c, "Couldn't open that", Toast.LENGTH_SHORT).show(); }
    }
}
