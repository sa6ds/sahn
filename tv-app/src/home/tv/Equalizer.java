package home.tv;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;

/** Moving bars, in the player and on the reciter that's playing. In their own tiny window, because anything moving inside the page makes the TV redraw the whole screen. */
class Equalizer extends View {
    final int SIZE, BARS, WIDE, GAP, TALL;
    static final double[] SPEED = {5.1, 6.7, 5.9, 7.6, 6.2}, SPEED2 = {8.3, 4.4, 9.7, 3.8, 7.1};

    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    final WindowManager wm;
    final WindowManager.LayoutParams lp;
    long since;

    Equalizer(Context c, WindowManager wm, int size, int bars, int wide, int gap, int tall) {
        super(c);
        SIZE = size; BARS = bars; WIDE = wide; GAP = gap; TALL = tall;
        this.wm = wm;
        setVisibility(INVISIBLE);
        lp = new WindowManager.LayoutParams(SIZE, SIZE, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, HomeService.HIDDEN, PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.LEFT;
        wm.addView(this, lp);
    }

    /** x, y: the middle of the bars. */
    void show(int x, int y, boolean light) {
        p.setColor(light ? 0xFF14181E : 0xFFFFFFFF);
        if (lp.x != x - SIZE / 2 || lp.y != y - SIZE / 2) {
            lp.x = x - SIZE / 2;
            lp.y = y - SIZE / 2;
            wm.updateViewLayout(this, lp);
        }
        if (getVisibility() != VISIBLE) { since = SystemClock.uptimeMillis(); setVisibility(VISIBLE); }
        invalidate();
    }

    void hide() { if (getVisibility() == VISIBLE) setVisibility(INVISIBLE); }

    @Override protected void onDraw(Canvas c) {
        long ms = SystemClock.uptimeMillis() - since;
        double t = ms / 1000.0;
        float in = Math.min(1, ms / 250f), middle = SIZE / 2f;
        int left = (SIZE - BARS * WIDE - (BARS - 1) * GAP) / 2;
        for (int i = 0; i < BARS; i++) {
            double wave = .5 + .32 * Math.sin(t * SPEED[i] + i * 1.9) + .18 * Math.sin(t * SPEED2[i] + i);
            double most = 1 - .2 * Math.abs(i - (BARS - 1) / 2.0); // tallest in the middle, like a voice
            float h = Math.max(WIDE, (float) (TALL * most * (.22 + .78 * wave * in)));
            int x = left + i * (WIDE + GAP); // whole pixels keep the sides sharp
            c.drawRoundRect(x, middle - h / 2, x + WIDE, middle + h / 2, WIDE / 2f, WIDE / 2f, p);
        }
        if (getVisibility() == VISIBLE) postInvalidateOnAnimation();
    }
}
