package home.tv;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Prayer notes and goal alerts. The page works out what and when; this keeps time while other apps are open. */
class Reminders {
    static final String ADHAN = "https://cdn.aladhan.com/", ESPN = "https://site.api.espn.com/apis/site/v2/sports/soccer/";

    static final int EARLY = 45000; // the adhan is loaded this long before its time, so it starts together with the note
    static final int WARM = 30000; // the TV is turned on this long before the adhan, if the page asked for that
    static final String WAKE = "home.tv.WAKE";

    final HomeService home;
    final SharedPreferences prefs;
    final PowerManager power;
    final Handler h = new Handler(Looper.getMainLooper());
    final Map<String, int[]> scores = new HashMap<>();
    JSONArray plan = new JSONArray(), games = new JSONArray();
    long last = System.currentTimeMillis(), polled;
    volatile boolean polling, saving;
    MediaPlayer adhan, next; // playing now, and loaded for the coming prayer
    long nextAt;
    boolean ready;
    AudioFocusRequest focus;
    final Runnable tick = this::tick;
    PowerManager.WakeLock awake;

    // Checks the plan again, so a call from anywhere else does nothing.
    final BroadcastReceiver wake = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            long now = System.currentTimeMillis();
            boolean due = false;
            for (int k = 0; k < plan.length(); k++) {
                JSONObject o = plan.optJSONObject(k);
                if (o != null && o.optInt("w") == 1 && o.optLong("at") > now - 60000 && o.optLong("at") <= now + WARM + 5000) due = true;
            }
            if (due && !power.isInteractive()) {
                if (home.shade != null) home.shade.look(); // dark before the screen comes on
                awake.acquire(6 * 60000); // let go when the adhan ends, or by itself after 6 minutes
                h.postDelayed(() -> { if (!power.isInteractive()) home.screenOn(); }, 700);
                h.postDelayed(tick, 1500);
            }
            arm();
        }
    };

    Reminders(HomeService s) {
        home = s;
        prefs = s.getSharedPreferences("reminders", Context.MODE_PRIVATE);
        power = (PowerManager) s.getSystemService(Context.POWER_SERVICE);
        plan = read(prefs.getString("plan", "[]"));
        games = read(prefs.getString("games", "[]"));
        awake = power.newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK | PowerManager.ACQUIRE_CAUSES_WAKEUP, "home.tv:adhan");
        awake.setReferenceCounted(false);
        HomeService.listen(s, wake, new IntentFilter(WAKE), false);
        arm();
        h.postDelayed(tick, 5000);
    }

    static JSONArray read(String j) { try { return new JSONArray(j); } catch (JSONException e) { return new JSONArray(); } }

    void plan(String j) { plan = read(j); prefs.edit().putString("plan", plan.toString()).apply(); drop(); arm(); tick(); }

    /** Sets the TV's alarm for the next adhan that should turn it on, or clears it. */
    void arm() {
        AlarmManager a = (AlarmManager) home.getSystemService(Context.ALARM_SERVICE);
        PendingIntent p = PendingIntent.getBroadcast(home, 0, new Intent(WAKE).setPackage(home.getPackageName()), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        long now = System.currentTimeMillis(), at = 0;
        for (int i = 0; i < plan.length(); i++) {
            JSONObject o = plan.optJSONObject(i);
            long t = o == null || o.optInt("w") != 1 ? 0 : o.optLong("at") - WARM;
            if (t > now && (at == 0 || t < at)) at = t;
        }
        if (at == 0) { a.cancel(p); return; }
        try { a.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p); }
        catch (SecurityException e) { a.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p); } // not allowed to be exact: about on time
    }

    void follow(String j) { games = read(j); prefs.edit().putString("games", games.toString()).apply(); }

    void tick() {
        h.removeCallbacks(tick);
        long now = System.currentTimeMillis(), from = Math.max(last, now - 90000), wait = 10000;
        last = now;
        for (int i = 0; i < plan.length(); i++) {
            JSONObject o = plan.optJSONObject(i);
            long left = o == null ? 0 : o.optLong("at") - now;
            if (left > 0) wait = Math.min(wait, left + 5); // on the second, not up to 10 seconds late
        }
        h.postDelayed(tick, wait);
        if (!power.isInteractive()) { drop(); return; } // the TV is off
        for (int i = 0; i < plan.length(); i++) {
            JSONObject o = plan.optJSONObject(i);
            if (o == null) continue;
            long at = o.optLong("at");
            boolean call = o.optString("a").startsWith(ADHAN);
            if (call && at > now) { save(o.optString("a")); if (at - now <= EARLY && next == null) load(o.optString("a"), o.optInt("f"), at); }
            if (at <= from || at > now) continue;
            home.note(o.optString("t"), o.optString("s") + (call ? ". Press Home to stop the adhan" : ""), call ? 15000 : 9000);
            if (call) play(o.optString("a"), o.optInt("f"), at);
        }
        if (now - polled > 40000) { polled = now; goals(now); }
    }

    void goals(long now) {
        if (polling) return;
        for (int i = 0; i < games.length(); i++) {
            JSONObject g = games.optJSONObject(i);
            if (g == null || now < g.optLong("at") || now > g.optLong("at") + 3 * 3600000L || !g.optString("slug").matches("[a-z0-9._]+")) continue;
            final String id = g.optString("id"), slug = g.optString("slug");
            polling = true;
            new Thread(() -> {
                try { check(id, new JSONObject(new String(Page.get(ESPN + slug + "/scoreboard"), StandardCharsets.UTF_8))); }
                catch (IOException | JSONException | RuntimeException e) { /* next time */ }
                polling = false;
            }).start();
            return;
        }
    }

    void check(String id, JSONObject j) throws JSONException {
        JSONArray l = j.getJSONArray("events");
        for (int i = 0; i < l.length(); i++) {
            JSONObject e = l.getJSONObject(i);
            if (!id.equals(e.optString("id"))) continue;
            JSONObject c = e.getJSONArray("competitions").getJSONObject(0);
            if (!"in".equals(c.getJSONObject("status").getJSONObject("type").optString("state"))) return;
            JSONArray t = c.getJSONArray("competitors");
            int[] now = new int[2];
            String[] name = new String[2];
            for (int k = 0; k < 2; k++) {
                int at = "home".equals(t.getJSONObject(k).optString("homeAway")) ? 0 : 1;
                now[at] = Integer.parseInt(t.getJSONObject(k).optString("score", "0"));
                name[at] = t.getJSONObject(k).getJSONObject("team").optString("shortDisplayName");
            }
            int[] was = scores.put(id, now);
            if (was == null) return;
            for (int k = 0; k < 2; k++) if (now[k] > was[k]) {
                final String who = "Goal for " + name[k], score = name[0] + " " + now[0] + " - " + now[1] + " " + name[1];
                h.post(() -> { if (power.isInteractive()) home.note(who, score, 9000); });
            }
            return;
        }
    }

    File file(String url) { return new File(home.getFilesDir(), "adhan-" + Integer.toHexString(url.hashCode()) + ".mp3"); }

    /** Keeps the adhan on the TV, so it doesn't wait for the internet. */
    void save(String url) {
        File f = file(url);
        if (saving || f.exists()) return;
        saving = true;
        new Thread(() -> {
            File part = new File(f.getPath() + ".part");
            try {
                byte[] b = Page.get(url);
                try (FileOutputStream o = new FileOutputStream(part)) { o.write(b); }
                if (b.length < 100000 || !part.renameTo(f)) part.delete();
            } catch (IOException | RuntimeException e) { part.delete(); /* next time */ }
            saving = false;
        }).start();
    }

    static AudioAttributes sound() { return new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build(); }

    /** Gets the adhan ready to start at once, `from` milliseconds in: recordings can open with silence. */
    void load(String url, int from, long at) {
        drop();
        final MediaPlayer m = next = new MediaPlayer();
        nextAt = at;
        m.setAudioAttributes(sound());
        m.setOnPreparedListener(p -> { if (from > 0 && from < p.getDuration()) p.seekTo(from, MediaPlayer.SEEK_CLOSEST); else loaded(p); });
        m.setOnSeekCompleteListener(this::loaded);
        m.setOnCompletionListener(p -> { if (p == adhan) quiet(); });
        m.setOnErrorListener((p, w, x) -> {
            if (p == adhan) quiet(); else if (p == next) drop();
            file(url).delete(); // a damaged copy is fetched again
            return true;
        });
        File f = file(url);
        try { m.setDataSource(f.exists() ? f.getPath() : url); m.prepareAsync(); } catch (IOException | RuntimeException e) { drop(); }
    }

    void loaded(MediaPlayer m) { if (m == adhan) m.start(); else if (m == next) ready = true; }

    void play(String url, int from, long at) {
        stop();
        home.stopRadio();
        if (next == null || nextAt != at) load(url, from, at);
        if (next == null) return;
        focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(sound()).build(); // the movie pauses, then goes on
        ((AudioManager) home.getSystemService(Context.AUDIO_SERVICE)).requestAudioFocus(focus);
        adhan = next;
        next = null;
        if (ready) adhan.start(); // otherwise it starts as soon as it's loaded
        ready = false;
    }

    /** Lets go of an adhan that was loaded but not played. */
    void drop() {
        if (next != null) { next.release(); next = null; }
        ready = false;
    }

    /** Stops the adhan, and lets the TV sleep again if it was turned on for it. */
    void quiet() { stop(); if (awake.isHeld()) awake.release(); }

    void stop() {
        if (adhan != null) { adhan.release(); adhan = null; }
        if (focus != null) { ((AudioManager) home.getSystemService(Context.AUDIO_SERVICE)).abandonAudioFocusRequest(focus); focus = null; }
    }

    void end() { h.removeCallbacksAndMessages(null); drop(); quiet(); home.unregisterReceiver(wake); }
}
