package home.tv;

import android.content.Context;
import android.content.SharedPreferences;

// Three crashes in ten minutes: leave Amazon's home screen alone until this app is opened by hand.
final class Crashes {
    static boolean installed;

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("crashes", Context.MODE_PRIVATE); }

    static void watch(final Context c) {
        if (installed) return;
        installed = true;
        final Thread.UncaughtExceptionHandler old = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            try {
                SharedPreferences p = prefs(c);
                long now = System.currentTimeMillis();
                int n = now - p.getLong("first", 0) < 600000 ? p.getInt("n", 0) + 1 : 1;
                SharedPreferences.Editor ed = p.edit().putInt("n", n);
                if (n == 1) ed.putLong("first", now);
                ed.commit();
            } catch (RuntimeException ignored) { }
            if (old != null) old.uncaughtException(t, e);
        });
    }

    static boolean tooMany(Context c) {
        SharedPreferences p = prefs(c);
        return p.getInt("n", 0) >= 3 && System.currentTimeMillis() - p.getLong("first", 0) < 24 * 3600000L;
    }

    static void reset(Context c) { prefs(c).edit().clear().apply(); }
}
