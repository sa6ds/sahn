package home.tv;

import android.accessibilityservice.AccessibilityService;
import android.animation.ValueAnimator;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.PixelFormat;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import android.widget.Toast;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

// Shows the page over Amazon's home screen whenever that opens, and steps aside for every other app.
// The method, and parts of this file, come from FireFrame by dyascj (MIT, see LICENSE-FireFrame.txt).
public class HomeService extends AccessibilityService {
    static final String AMAZON_HOME = "com.amazon.tv.launcher", APPSTORE = "com.amazon.venezia";
    // Other TVs' home screens: Google TV and Android TV.
    static final Set<String> HOMES = new HashSet<>(Arrays.asList(AMAZON_HOME, "com.google.android.apps.tv.launcherx", "com.google.android.tvlauncher"));
    static final int SHOWN = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_FULLSCREEN
            | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON;
    static final int HIDDEN = SHOWN & ~WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
            | WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
    // Things that pop up over what's in front without replacing it.
    static final Set<String> IGNORED = new HashSet<>(Arrays.asList("android", "com.android.systemui", "com.amazon.tv.ime"));

    static final String HOME = "com.amazon.tv.launcher.HOME_PRESSED";
    static final String VOLUME = "android.media.VOLUME_CHANGED_ACTION", MUTE = "android.media.STREAM_MUTE_CHANGED_ACTION";

    static HomeService running;
    static long pausedUntil, ignoreHomeUntil;
    static boolean forSettings, settingsShown;

    WindowManager wm;
    WindowManager.LayoutParams lp;
    Page page;
    Leaving leaving;
    VolumeBar bar;
    Equalizer bars, tile;
    Notice notice;
    Reminders reminders;
    Shade shade;
    boolean added, showing;
    long homeAt;
    float drawn = -1;
    ValueAnimator fade;
    final Runnable hideNow = this::hide;

    final BroadcastReceiver homePressed = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (Intent.ACTION_SCREEN_OFF.equals(i.getAction())) { if (page != null) page.js("window.tvHidden&&tvHidden()"); if (reminders != null) reminders.quiet(); return; }
            if (Intent.ACTION_SCREEN_ON.equals(i.getAction())) { if (shade != null) shade.look(); if (showing && page != null) page.shown(false); return; }
            if (VOLUME.equals(i.getAction()) || MUTE.equals(i.getAction())) { volume(i); return; }
            if (Intent.ACTION_CLOSE_SYSTEM_DIALOGS.equals(i.getAction()) && !"homekey".equals(i.getStringExtra("reason"))) return;
            long now = SystemClock.elapsedRealtime();
            if (now < ignoreHomeUntil) return;
            if (reminders != null) reminders.quiet();
            pausedUntil = 0;
            cover(true);
        }
    };

    // Amazon's settings and Appstore are partly drawn by its home screen: don't cover them until Home is pressed.
    static void pause(boolean settings) {
        long now = SystemClock.elapsedRealtime();
        pausedUntil = now + 10 * 60000;
        ignoreHomeUntil = now + 2000;
        forSettings = settings;
        settingsShown = false;
        if (running != null) running.hide();
    }

    static boolean keepsPause(String p) {
        return p.startsWith("com.amazon.tv.settings") || p.equals("com.android.settings") || p.equals("com.android.tv.settings") || p.endsWith(".packageinstaller") || p.equals(APPSTORE) || p.equals("com.android.vending");
    }

    // Newer Android wants to know whether other apps may send these.
    static void listen(Context c, BroadcastReceiver r, IntentFilter f, boolean others) {
        c.registerReceiver(r, f, Build.VERSION.SDK_INT < 33 ? 0 : others ? Context.RECEIVER_EXPORTED : Context.RECEIVER_NOT_EXPORTED);
    }

    boolean justPressedHome() { return SystemClock.elapsedRealtime() - homeAt < 5000; }

    @Override protected void onServiceConnected() {
        running = this;
        Crashes.watch(getApplicationContext());
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        page = new Page(this);
        page.resting = true;
        leaving = new Leaving(this, wm);
        lp = new WindowManager.LayoutParams(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, HIDDEN, PixelFormat.OPAQUE);
        lp.alpha = 0; // hidden means see-through, not gone: the last picture is kept, so Home shows at once
        attach();
        try { bars = new Equalizer(this, wm, 64, 5, 4, 4, 38); tile = new Equalizer(this, wm, 40, 4, 3, 3, 22); } catch (RuntimeException e) { }
        try { bar = new VolumeBar(this, wm); } catch (RuntimeException e) { bar = null; }
        try { notice = new Notice(this, wm); } catch (RuntimeException e) { notice = null; }
        try { shade = new Shade(this, wm); } catch (RuntimeException e) { shade = null; } // last, so it lies over the others
        reminders = new Reminders(this);
        IntentFilter f = new IntentFilter(HOME);
        f.addAction(Intent.ACTION_SCREEN_OFF);
        f.addAction(Intent.ACTION_SCREEN_ON);
        f.addAction(VOLUME);
        f.addAction(MUTE);
        if (!Apps.fire(this)) f.addAction(Intent.ACTION_CLOSE_SYSTEM_DIALOGS); // how other TVs say Home was pressed
        listen(this, homePressed, f, true); // the Home press comes from Amazon's home screen
        AccessibilityNodeInfo r = getRootInActiveWindow(); // after a restart: only cover the home screen, not a movie
        if (r != null && r.getPackageName() != null && HOMES.contains(r.getPackageName().toString())) cover(true);
    }

    /** Android 14 ignores the usual way to turn the screen on. Showing an unseen window that asks for it works. */
    void screenOn() {
        final View v = new View(this);
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(1, 1, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                HIDDEN | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON, PixelFormat.TRANSLUCENT);
        try { wm.addView(v, p); } catch (RuntimeException e) { return; }
        new Handler(Looper.getMainLooper()).postDelayed(() -> { try { wm.removeViewImmediate(v); } catch (RuntimeException e) { /* already gone */ } }, 5000);
    }

    @Override public boolean onUnbind(Intent intent) {
        if (running != this) return super.onUnbind(intent); // switched off before it had started: nothing to clear up
        unregisterReceiver(homePressed);
        leaving.drop();
        reminders.end();
        if (shade != null) shade.end();
        shade = null;
        if (notice != null) wm.removeViewImmediate(notice);
        notice = null;
        if (bar != null) wm.removeViewImmediate(bar);
        bar = null;
        if (bars != null) wm.removeViewImmediate(bars);
        bars = null;
        if (tile != null) wm.removeViewImmediate(tile);
        tile = null;
        if (added) wm.removeViewImmediate(page);
        page.destroy();
        added = showing = false;
        running = null;
        return super.onUnbind(intent);
    }

    boolean attach() {
        if (added) return true;
        try { wm.addView(page, lp); added = true; } catch (RuntimeException e) { added = false; }
        return added;
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent e) {
        if (e.getPackageName() == null) return;
        String p = e.getPackageName().toString(), cls = String.valueOf(e.getClassName());
        if (HOMES.contains(p)) {
            if (cls.contains("Settings")) { if (forSettings) settingsShown = true; return; }
            if (settingsShown && cls.contains("HomeActivity")) pausedUntil = 0; // Back out of settings
            cover(false);
        } else if (!IGNORED.contains(p) && !p.equals(getPackageName())) {
            if (!keepsPause(p)) pausedUntil = 0;
            if (showing) { // let it have the remote now, but stay up until it has drawn
                setFocusable(false);
                page.removeCallbacks(hideNow);
                page.postDelayed(hideNow, 600);
            }
        }
    }

    // Only on the home screen: everywhere else Fire TV's own bar can be seen.
    void volume(Intent i) {
        if (!showing || i != null && i.getIntExtra("android.media.EXTRA_VOLUME_STREAM_TYPE", AudioManager.STREAM_MUSIC) != AudioManager.STREAM_MUSIC) return;
        showVolume();
    }

    void bars(boolean on, int x, int y, boolean light) {
        if (bars == null) return;
        if (on && showing) bars.show(x, y, light); else bars.hide();
    }

    void tile(boolean on, int x, int y) {
        if (tile == null) return;
        if (on && showing) tile.show(x, y, false); else tile.hide();
    }

    void note(String title, String sub, int ms) { if (notice != null) notice.show(title, sub, ms); }

    void stopRadio() { if (page != null) page.js("window.stop&&want&&stop()"); }

    // Amazon's home screen, from Settings, until Home is pressed.
    void amazonHome() {
        pause(false);
        pausedUntil = SystemClock.elapsedRealtime() + 12 * 3600000L;
        Toast.makeText(this, Apps.fire(this) ? "Press Home to go back to your home screen" : "To come back, press Home or open Sahn from your apps", Toast.LENGTH_LONG).show();
        Apps.start(this, new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME));
    }

    // If the page can't start, don't leave the TV on a blank screen.
    final Runnable checkAlive = () -> { if (showing && page != null && !page.alive) amazonHome(); };

    void showVolume() {
        AudioManager a = (AudioManager) getSystemService(AUDIO_SERVICE);
        int max = Math.max(1, a.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
        if (bar != null) bar.show(a.isStreamMute(AudioManager.STREAM_MUSIC) ? 0 : a.getStreamVolume(AudioManager.STREAM_MUSIC) * 100 / max);
    }

    // home: the Home button was pressed, so go back to the page's first view.
    void cover(boolean home) {
        if (Crashes.tooMany(this) || SystemClock.elapsedRealtime() < pausedUntil) return;
        homeAt = SystemClock.elapsedRealtime();
        show(home);
        // Amazon's home screen is busy opening right now. Give it a moment before moving it out of the way.
        page.removeCallbacks(settle);
        page.postDelayed(settle, 900);
        page.removeCallbacks(checkAlive);
        if (!page.alive) page.postDelayed(checkAlive, 25000);
    }

    final Runnable settle = () -> {
        if (showing && !switching()) Apps.start(this, new Intent(this, MainActivity.class).putExtra("auto", true).addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION));
    };

    void show() { show(false); }

    void show(boolean home) {
        if (page == null || !attach()) return;
        page.removeCallbacks(hideNow);
        boolean appearing = !showing;
        showing = true;
        if (fade != null) { fade.cancel(); fade = null; }
        if (appearing) leaving.play(); // before the page shows, so Home doesn't flash first
        lp.alpha = 1;
        setFocusable(true);
        if (appearing || home) page.shown(home);
    }

    void hide() {
        if (page == null || !showing || !added) return;
        page.removeCallbacks(hideNow);
        page.removeCallbacks(settle);
        showing = false;
        if (bar != null) bar.hide();
        if (bars != null) bars.hide();
        if (tile != null) tile.hide();
        lp.flags = HIDDEN;
        fade = ValueAnimator.ofFloat(1, 0);
        fade.setDuration(180);
        fade.addUpdateListener(a -> {
            if (showing || !added) return;
            lp.alpha = (Float) a.getAnimatedValue();
            wm.updateViewLayout(page, lp);
            if (lp.alpha == 0) { leaving.prepare(page, page.plate); page.hidden(); }
        });
        fade.start();
    }

    void setFocusable(boolean on) {
        int flags = !on ? HIDDEN : awake ? SHOWN : SHOWN & ~WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON;
        if (lp.flags == flags && lp.alpha == drawn) return;
        drawn = lp.alpha;
        lp.flags = flags;
        wm.updateViewLayout(page, lp);
    }

    // After hours without the remote, let the TV's own screen saver and sleep timer work again.
    boolean awake = true;

    void awake(boolean on) {
        if (awake == on) return;
        awake = on;
        if (showing && added) setFocusable(true);
    }

    // Only Amazon's apps may change the TV's input. So open Amazon's home screen behind the page, and
    // press Inputs and then the port there.
    long switchUntil, pressedInputs;

    boolean switching() { return SystemClock.elapsedRealtime() < switchUntil; }

    void openInput(String port) {
        long now = SystemClock.elapsedRealtime();
        switchUntil = now + 7000;
        ignoreHomeUntil = now + 2000;
        pressedInputs = 0;
        page.removeCallbacks(settle);
        performGlobalAction(GLOBAL_ACTION_HOME);
        page.postDelayed(() -> pressInput(port.toLowerCase()), 250);
    }

    void pressInput(String port) {
        long now = SystemClock.elapsedRealtime();
        if (!showing) { switchUntil = 0; return; }
        if (!switching()) { amazonHome(); return; } // couldn't find it: leave Amazon's home screen open
        for (AccessibilityWindowInfo w : getWindows()) {
            AccessibilityNodeInfo root = w.getRoot();
            if (root == null || !AMAZON_HOME.contentEquals(root.getPackageName())) continue;
            AccessibilityNodeInfo tile = find(root, port);
            if (tile != null && tile.performAction(AccessibilityNodeInfo.ACTION_CLICK)) { switchUntil = now + 4000; page.postDelayed(() -> switchUntil = 0, 4000); return; }
            if (now - pressedInputs > 1200) {
                AccessibilityNodeInfo tab = find(root, "inputs");
                if (tab != null) { tab.performAction(AccessibilityNodeInfo.ACTION_FOCUS); tab.performAction(AccessibilityNodeInfo.ACTION_CLICK); pressedInputs = now; }
            }
        }
        page.postDelayed(() -> pressInput(port), 120);
    }

    // For 5 seconds after Home, Fire TV holds back apps opened by anyone but Amazon. So press the
    // app's own tile on Amazon's home screen, which is still there behind the page.
    void launchThroughAmazon(final String label, final Runnable otherwise, final int attempt) {
        for (AccessibilityWindowInfo w : getWindows()) {
            AccessibilityNodeInfo root = w.getRoot();
            if (root == null || !AMAZON_HOME.contentEquals(root.getPackageName())) continue;
            AccessibilityNodeInfo tile = find(root, label.toLowerCase());
            if (tile != null && tile.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return;
        }
        if (showing && attempt < 4) page.postDelayed(() -> launchThroughAmazon(label, otherwise, attempt + 1), 150);
        else otherwise.run();
    }

    static AccessibilityNodeInfo find(AccessibilityNodeInfo n, String label) {
        CharSequence d = n.getContentDescription();
        if (n.isClickable() && d != null && d.toString().toLowerCase().startsWith(label)) return n;
        for (int i = 0; i < n.getChildCount(); i++) {
            AccessibilityNodeInfo c = n.getChild(i), hit = c == null ? null : find(c, label);
            if (hit != null) return hit;
        }
        return null;
    }

    @Override public void onInterrupt() {}
}
