package home.tv;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;

/** Fire TV answers the volume buttons itself, but its bar is hidden under this app's page. So on the home screen, draw one just like it. */
class VolumeBar extends View {
    static final int W = 924, H = 112, FROM = 64, TO = 784; // pixels on the TV's 1920 x 1080 screen

    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Runnable leave = () -> fade(0);
    int value;
    boolean open;
    ValueAnimator fade;

    VolumeBar(Context c, WindowManager wm) {
        super(c);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(38);
        p.setTypeface(Typeface.DEFAULT_BOLD);
        setAlpha(0);
        setVisibility(INVISIBLE);
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(W, H, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, HomeService.HIDDEN, PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        wm.addView(this, lp);
    }

    void show(int v) {
        removeCallbacks(leave);
        postDelayed(leave, 2000);
        value = v;
        invalidate();
        if (!open) fade(1);
    }

    void hide() {
        removeCallbacks(leave);
        if (fade != null) fade.cancel();
        open = false;
        setAlpha(0);
        setVisibility(INVISIBLE);
    }

    void fade(float to) {
        open = to == 1;
        if (open) setVisibility(VISIBLE);
        if (fade != null) fade.cancel();
        fade = ValueAnimator.ofFloat(getAlpha(), to);
        fade.setDuration(120);
        fade.addUpdateListener(a -> {
            setAlpha((Float) a.getAnimatedValue());
            if (!open && getAlpha() == 0) setVisibility(INVISIBLE);
        });
        fade.start();
    }

    @Override protected void onDraw(Canvas c) {
        float y = 56, x = FROM + (TO - FROM) * value / 100f;
        c.drawColor(0xF5020609);
        p.setColor(0xFF33383C);
        c.drawRect(FROM, y - 2, TO, y + 2, p);
        p.setColor(Color.WHITE);
        c.drawRect(FROM, y - 2, x, y + 2, p);
        c.drawCircle(x, y, 10, p);
        c.drawText(String.valueOf(value), 847, y + 15, p);
    }
}
