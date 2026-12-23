package home.tv;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;

/** The moving bars in the player. In their own tiny window, because anything moving inside the page makes the TV redraw the whole screen. */
class Equalizer extends View {
    static final int SIZE = 64, BARS = 4, WIDE = 7, GAP = 6, TALL = 38;
    static final double[] SPEED = {5.1, 6.7, 5.9, 7.6}, SPEED2 = {8.3, 4.4, 9.7, 3.8};

    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    final WindowManager wm;
    final WindowManager.LayoutParams lp;
    long since;

    Equalizer(Context c, WindowManager wm) {
        super(c);
        this.wm = wm;
        setVisibility(INVISIBLE);
        lp = new WindowManager.LayoutParams(SIZE, SIZE, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, HomeService.HIDDEN, PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.LEFT;
        wm.addView(this, lp);
    }

    /** x, y: the middle of the player's round picture. */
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
        float in = Math.min(1, ms / 250f), left = (SIZE - BARS * WIDE - (BARS - 1) * GAP) / 2f, bottom = (SIZE + TALL) / 2f;
        for (int i = 0; i < BARS; i++) {
            double wave = .5 + .32 * Math.sin(t * SPEED[i] + i * 1.9) + .18 * Math.sin(t * SPEED2[i] + i);
            float h = Math.max(WIDE, (float) (TALL * (.2 + .8 * wave * in))), x = left + i * (WIDE + GAP);
            c.drawRoundRect(x, bottom - h, x + WIDE, bottom, WIDE / 2f, WIDE / 2f, p);
        }
        if (getVisibility() == VISIBLE) postInvalidateOnAnimation();
    }
}
