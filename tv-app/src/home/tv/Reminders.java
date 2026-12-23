package home.tv;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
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

    final HomeService home;
    final SharedPreferences prefs;
    final PowerManager power;
    final Handler h = new Handler(Looper.getMainLooper());
    final Map<String, int[]> scores = new HashMap<>();
    JSONArray plan = new JSONArray(), games = new JSONArray();
    long last = System.currentTimeMillis(), polled;
    volatile boolean polling;
    MediaPlayer adhan;
    AudioFocusRequest focus;
    final Runnable tick = this::tick;

    Reminders(HomeService s) {
        home = s;
        prefs = s.getSharedPreferences("reminders", Context.MODE_PRIVATE);
        power = (PowerManager) s.getSystemService(Context.POWER_SERVICE);
        plan = read(prefs.getString("plan", "[]"));
        games = read(prefs.getString("games", "[]"));
        h.postDelayed(tick, 5000);
    }

    static JSONArray read(String j) { try { return new JSONArray(j); } catch (JSONException e) { return new JSONArray(); } }

    void plan(String j) { plan = read(j); prefs.edit().putString("plan", plan.toString()).apply(); }

    void follow(String j) { games = read(j); prefs.edit().putString("games", games.toString()).apply(); }

    void tick() {
        h.postDelayed(tick, 10000);
        long now = System.currentTimeMillis(), from = Math.max(last, now - 90000);
        last = now;
        if (!power.isInteractive()) return; // the TV is off
        for (int i = 0; i < plan.length(); i++) {
            JSONObject o = plan.optJSONObject(i);
            if (o == null) continue;
            long at = o.optLong("at");
            if (at <= from || at > now) continue;
            boolean call = o.optString("a").startsWith(ADHAN);
            home.note(o.optString("t"), o.optString("s") + (call ? ". Press Home to stop the adhan" : ""), call ? 15000 : 9000);
            if (call) play(o.optString("a"));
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

    void play(String url) {
        quiet();
        home.stopRadio();
        AudioManager a = (AudioManager) home.getSystemService(Context.AUDIO_SERVICE);
        AudioAttributes as = new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build();
        focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(as).build(); // the movie pauses, then goes on
        a.requestAudioFocus(focus);
        adhan = new MediaPlayer();
        adhan.setAudioAttributes(as);
        adhan.setOnPreparedListener(MediaPlayer::start);
        adhan.setOnCompletionListener(m -> quiet());
        adhan.setOnErrorListener((m, w, x) -> { quiet(); return true; });
        try { adhan.setDataSource(url); adhan.prepareAsync(); } catch (IOException | RuntimeException e) { quiet(); }
    }

    /** Stops the adhan. */
    void quiet() {
        if (adhan != null) { adhan.release(); adhan = null; }
        if (focus != null) { ((AudioManager) home.getSystemService(Context.AUDIO_SERVICE)).abandonAudioFocusRequest(focus); focus = null; }
    }

    void end() { h.removeCallbacksAndMessages(null); quiet(); }
}
