package home.tv;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;

/** A small note in the top right corner, over whatever is on: prayer times and goals. It never takes the remote. */
class Notice extends View {
    static final int W = 860, H = 170, RIGHT = 60, TOP = 44, BOX = 108; // pixels on the TV's 1920 x 1080 screen

    final Paint box = new Paint(Paint.ANTI_ALIAS_FLAG), big = new Paint(Paint.ANTI_ALIAS_FLAG), small = new Paint(Paint.ANTI_ALIAS_FLAG), dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Runnable leave = () -> slide(0);
    String title = "", sub = "";
    float in;
    ValueAnimator slide;

    Notice(Context c, WindowManager wm) {
        super(c);
        box.setColor(0xF21C2129);
        dot.setColor(0xFF30D158);
        big.setColor(0xFFF5F6F7); big.setTextSize(33); big.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        small.setColor(0xBFF5F6F7); small.setTextSize(27);
        setVisibility(INVISIBLE);
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(W, H, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, HomeService.HIDDEN, PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.RIGHT | Gravity.TOP;
        wm.addView(this, lp);
    }

    void show(String t, String s, int ms) {
        title = t; sub = s;
        removeCallbacks(leave);
        postDelayed(leave, ms);
        slide(1);
    }

    void slide(float to) {
        if (to == 1) setVisibility(VISIBLE);
        if (slide != null) slide.cancel();
        slide = ValueAnimator.ofFloat(in, to);
        slide.setDuration(to == 1 ? 320 : 220);
        slide.setInterpolator(new DecelerateInterpolator());
        slide.addUpdateListener(a -> {
            in = (Float) a.getAnimatedValue();
            if (to == 0 && in == 0) setVisibility(INVISIBLE);
            invalidate();
        });
        slide.start();
    }

    @Override protected void onDraw(Canvas c) {
        float w = Math.min(W - RIGHT, Math.max(big.measureText(title), small.measureText(sub)) + 104), x = W - RIGHT - w + (1 - in) * 60;
        int a = Math.round(255 * in);
        box.setAlpha(Math.round(242 * in)); big.setAlpha(a); small.setAlpha(Math.round(190 * in)); dot.setAlpha(a);
        c.drawRoundRect(x, TOP, x + w, TOP + BOX, 30, 30, box);
        c.drawCircle(x + 36, TOP + BOX / 2f, 8, dot);
        c.drawText(title, x + 66, TOP + 47, big);
        c.drawText(sub, x + 66, TOP + 85, small);
    }
}
