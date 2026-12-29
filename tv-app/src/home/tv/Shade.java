package home.tv;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.PixelFormat;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.WindowManager;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Night shift: a dark, warm layer over the whole TV around Fajr, so it isn't blinding. The page sends the times. */
class Shade {
    static final int COLOR = 0xFF180800;
    static final float MOST = .85f; // never so dark that the TV looks off
    static final long IN = 5 * 60000, OUT = 10 * 60000, LOOK = 15000; // comes slowly, leaves more slowly

    final WindowManager wm;
    final SharedPreferences prefs;
    final Handler h = new Handler(Looper.getMainLooper());
    final Runnable look = this::look;
    final View view;
    final WindowManager.LayoutParams lp;
    JSONObject plan;
    boolean added;
    long tryUntil; // shown for a moment after a change in Settings

    Shade(HomeService s, WindowManager w) {
        wm = w;
        prefs = s.getSharedPreferences("shade", Context.MODE_PRIVATE);
        view = new View(s);
        view.setBackgroundColor(COLOR);
        lp = new WindowManager.LayoutParams(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, HomeService.HIDDEN, PixelFormat.TRANSLUCENT);
        plan = read(prefs.getString("plan", "{}"));
        look();
    }

    static JSONObject read(String j) { try { return new JSONObject(j); } catch (JSONException e) { return new JSONObject(); } }

    /** {"a": how dark, "l": [[from, to], ...], "try": milliseconds to show it now} */
    void plan(String j) {
        plan = read(j);
        long t = plan.optLong("try");
        plan.remove("try");
        tryUntil = t > 0 ? System.currentTimeMillis() + Math.min(t, 10000) : 0;
        prefs.edit().putString("plan", plan.toString()).apply();
        look();
    }

    /** Checks the clock. Also called when the TV turns on, because waiting stops while it sleeps. */
    void look() {
        h.removeCallbacks(look);
        long now = System.currentTimeMillis(), wait = LOOK;
        float on = 0;
        JSONArray l = plan.optJSONArray("l");
        for (int i = 0; l != null && i < l.length(); i++) {
            JSONArray w = l.optJSONArray(i);
            long from = w == null ? 0 : w.optLong(0), to = w == null ? 0 : w.optLong(1);
            if (now >= from && now < to) on = Math.max(on, Math.min(1, Math.min((now - from) / (float) IN, (to - now) / (float) OUT)));
        }
        if (now < tryUntil) { on = 1; wait = Math.min(wait, tryUntil - now + 5); }
        set(on * Math.min(MOST, Math.max(0, (float) plan.optDouble("a", 0))));
        h.postDelayed(look, wait);
    }

    void set(float a) {
        try {
            if (a <= 0) { if (added) wm.removeViewImmediate(view); added = false; return; } // nothing to draw the rest of the day
            if (added && Math.abs(lp.alpha - a) < .004f) return;
            lp.alpha = a;
            if (added) wm.updateViewLayout(view, lp); else { wm.addView(view, lp); added = true; }
        } catch (RuntimeException e) { /* the TV keeps its normal brightness */ }
    }

    void end() { h.removeCallbacksAndMessages(null); set(0); }
}
