package home.tv;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;

/** The home screen's volume slider. Inside apps Fire TV shows its own bar, which can't be replaced: it answers the volume buttons before any app. */
class VolumeBar extends View {
    static final int W = 116, H = 500, LEFT = 46, PAD = 16; // pixels on the TV's 1920 x 1080 screen

    final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), line = new Paint(Paint.ANTI_ALIAS_FLAG), text = new Paint(Paint.ANTI_ALIAS_FLAG);
    // The same glass as the page: a faint tint, a see-through level and a bright edge that fades around the corner
    final Shader glass = glass(.45f, 0x3DFFFFFF, 0x14FFFFFF, 0x26FFFFFF), full = glass(.5f, 0xC4FFFFFF, 0xB0FFFFFF, 0xA3FFFFFF), edge = glass(.5f, 0xE6FFFFFF, 0x26FFFFFF, 0xB8FFFFFF);
    final Path capsule = new Path(), speaker = new Path();
    final Runnable leave = () -> slide(0);
    float in, level; // in: 0 is away, 1 is in place. level: what's drawn, on its way to value
    int value;
    boolean open;
    ValueAnimator slide, move;

    VolumeBar(Context c, WindowManager wm) {
        super(c);
        capsule.addRoundRect(LEFT, PAD, LEFT + W, PAD + H, W / 2f, W / 2f, Path.Direction.CW);
        speaker.moveTo(4, 9.5f); speaker.lineTo(4, 14.5f); speaker.lineTo(7.5f, 14.5f); speaker.lineTo(12, 18.5f);
        speaker.lineTo(12, 5.5f); speaker.lineTo(7.5f, 9.5f); speaker.close();
        line.setStyle(Paint.Style.STROKE); line.setStrokeCap(Paint.Cap.ROUND);
        text.setTextAlign(Paint.Align.CENTER); text.setTextSize(33); text.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        setVisibility(INVISIBLE);
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(LEFT + W + PAD, H + 2 * PAD, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                HomeService.HIDDEN, PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.LEFT | Gravity.CENTER_VERTICAL;
        wm.addView(this, lp);
    }

    static Shader glass(float middle, int from, int mid, int to) {
        return new LinearGradient(LEFT, PAD, LEFT + W, PAD + H, new int[] {from, mid, to}, new float[] {0, middle, 1}, Shader.TileMode.CLAMP);
    }

    void show(int v) {
        removeCallbacks(leave);
        postDelayed(leave, 1700);
        if (!open) { if (in == 0) level = v; slide(1); }
        if (v == value && move != null && move.isRunning()) return;
        value = v;
        if (move != null) move.cancel();
        move = ValueAnimator.ofFloat(level, v);
        move.setDuration(120);
        move.addUpdateListener(a -> { level = (Float) a.getAnimatedValue(); invalidate(); });
        move.start();
    }

    void hide() {
        removeCallbacks(leave);
        if (slide != null) slide.cancel();
        if (move != null) move.cancel();
        open = false;
        in = 0;
        setVisibility(INVISIBLE);
    }

    void slide(float to) {
        open = to == 1;
        if (open) setVisibility(VISIBLE);
        if (slide != null) slide.cancel();
        slide = ValueAnimator.ofFloat(in, to);
        slide.setDuration(open ? 260 : 200);
        slide.setInterpolator(open ? new OvershootInterpolator(.9f) : new DecelerateInterpolator());
        slide.addUpdateListener(a -> {
            in = (Float) a.getAnimatedValue();
            if (!open && in == 0) setVisibility(INVISIBLE);
            invalidate();
        });
        slide.start();
    }

    @Override protected void onDraw(Canvas c) {
        c.translate((in - 1) * (LEFT + W), 0);
        fill.setColor(0xB01C2440); // keeps the number readable over a bright picture
        c.drawPath(capsule, fill);
        fill.setColor(Color.WHITE); fill.setShader(glass);
        c.drawPath(capsule, fill);
        c.save();
        c.clipRect(0, PAD + H * (1 - level / 100), getWidth(), getHeight());
        fill.setShader(full);
        c.drawPath(capsule, fill);
        c.restore();
        fill.setShader(null);
        line.setColor(Color.WHITE); line.setShader(edge); line.setStrokeWidth(2.5f);
        c.drawPath(capsule, line);
        line.setShader(null);

        float x = LEFT + W / 2f;
        text.setColor(level > 91 ? 0xFF14181E : Color.WHITE);
        c.drawText(String.valueOf(value), x, PAD + 63, text);

        int ink = level > 13 ? 0xFF14181E : Color.WHITE;
        c.translate(x - 23, PAD + H - 75);
        c.scale(46 / 24f, 46 / 24f);
        fill.setColor(ink); line.setColor(ink); line.setStrokeWidth(1.7f);
        c.drawPath(speaker, fill);
        if (value == 0) { c.drawLine(16, 9.5f, 21, 14.5f, line); c.drawLine(21, 9.5f, 16, 14.5f, line); }
        else {
            c.drawArc(10.4f, 7.3f, 16.8f, 16.7f, -45, 90, false, line);
            if (value > 45) c.drawArc(8.6f, 3.6f, 20.2f, 20.4f, -45, 90, false, line);
        }
    }
}
