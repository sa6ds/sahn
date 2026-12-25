package home.tv;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.PixelFormat;
import android.view.View;
import android.view.WindowManager;
import android.widget.ImageView;

/**
 * The animation for leaving an app: a picture of its full-screen tile shrinks back into place.
 * Fire TV is overloaded for half a second after Home is pressed, so nothing this app draws itself
 * stays smooth. Closing a window with an exit animation is done by the system from a finished picture.
 */
class Leaving {
    // One row for each design of Home (Photo, Widgets, Lock Screen, Shelf, Tower): six tiles, the middle, the slide, the middle
    static final int[][] STYLES = {
        {R.style.Leave_tile0, R.style.Leave_tile1, R.style.Leave_tile2, R.style.Leave_tile3, R.style.Leave_tile4, R.style.Leave_tile5, R.style.Leave_center, R.style.Leave_hero, R.style.Leave_center},
        {R.style.Leave_widgets0, R.style.Leave_widgets1, R.style.Leave_widgets2, R.style.Leave_widgets3, R.style.Leave_widgets4, R.style.Leave_widgets5, R.style.Leave_center, R.style.Leave_widgets_hero, R.style.Leave_center},
        {R.style.Leave_lock0, R.style.Leave_lock1, R.style.Leave_lock2, R.style.Leave_lock3, R.style.Leave_lock4, R.style.Leave_lock5, R.style.Leave_center, R.style.Leave_lock_hero, R.style.Leave_center},
        {R.style.Leave_shelf0, R.style.Leave_shelf1, R.style.Leave_shelf2, R.style.Leave_shelf3, R.style.Leave_shelf4, R.style.Leave_shelf5, R.style.Leave_center, R.style.Leave_shelf_hero, R.style.Leave_center},
        {R.style.Leave_tower0, R.style.Leave_tower1, R.style.Leave_tower2, R.style.Leave_tower3, R.style.Leave_tower4, R.style.Leave_tower5, R.style.Leave_center, R.style.Leave_tower_hero, R.style.Leave_center}};

    final WindowManager wm;
    final ImageView view;
    final WindowManager.LayoutParams lp;
    Bitmap picture;
    boolean added;

    Leaving(Context c, WindowManager wm) {
        this.wm = wm;
        view = new ImageView(c);
        view.setScaleType(ImageView.ScaleType.FIT_XY);
        lp = new WindowManager.LayoutParams(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, HomeService.HIDDEN, PixelFormat.TRANSLUCENT);
    }

    /** An app has covered the page: keep a picture of the tile it opened from, see-through until it's needed. */
    void prepare(View page, int place) {
        drop();
        if (place < 0 || place / 10 >= STYLES.length || place % 10 > 8 || page.getWidth() == 0) return;
        try {
            if (picture == null) picture = Bitmap.createBitmap(page.getWidth() / 2, page.getHeight() / 2, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(picture);
            c.scale(.5f, .5f);
            page.draw(c);
            view.setImageBitmap(picture);
            lp.windowAnimations = STYLES[place / 10][place % 10];
            lp.alpha = 0;
            wm.addView(view, lp);
            added = true;
        } catch (RuntimeException | OutOfMemoryError e) { added = false; }
    }

    /** Home was pressed: show the picture, then close it so the system plays the animation. */
    void play() {
        if (!added) return;
        lp.alpha = 1;
        wm.updateViewLayout(view, lp);
        view.postDelayed(this::close, 50);
    }

    void close() {
        if (!added) return;
        added = false;
        wm.removeView(view);
    }

    void drop() {
        if (!added) return;
        added = false;
        lp.windowAnimations = 0;
        wm.removeViewImmediate(view);
    }
}
