package home.tv;

import android.app.Activity;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.KeyEvent;

// Sits behind the overlay so Amazon's home screen isn't running underneath it.
// If the Home button service is off, it shows the page itself.
public class MainActivity extends Activity {
    Page page;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Crashes.reset(this); // opened by hand or by the service: worth another try
    }

    @Override protected void onNewIntent(android.content.Intent i) { super.onNewIntent(i); setIntent(i); }

    @Override protected void onResume() {
        super.onResume();
        if (SystemClock.elapsedRealtime() < HomeService.pausedUntil) {
            // Opened by the service just before a pause, and only arriving now: stay out of the way.
            if (getIntent().getBooleanExtra("auto", false)) { moveTaskToBack(true); return; }
            HomeService.pausedUntil = 0; // opened by hand
        }
        if (HomeService.running != null) {
            if (page != null) { setContentView(new android.view.View(this)); page.destroy(); page = null; }
            HomeService.running.show();
        } else if (page == null) {
            page = new Page(this);
            setContentView(page);
            page.shown(true);
        } else page.shown(false);
    }

    @Override public void onWindowFocusChanged(boolean has) {
        super.onWindowFocusChanged(has);
        if (has && HomeService.running != null && SystemClock.elapsedRealtime() >= HomeService.pausedUntil) HomeService.running.show();
    }

    @Override protected void onStop() {
        super.onStop();
        if (page != null) page.hidden();
    }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        return page != null ? page.dispatchKeyEvent(e) : super.dispatchKeyEvent(e);
    }
}
