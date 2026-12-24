package com.ssalab.logger.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Movie;
import android.os.SystemClock;
import android.view.View;

/** Local GIF playback; redraw only while this view is attached and visible. */
@SuppressWarnings("deprecation")
public final class ActionGifView extends View {
    private final Movie movie;
    private final long origin = SystemClock.uptimeMillis();
    public ActionGifView(Context context, String path) {
        super(context);
        movie = Movie.decodeFile(path);
        setLayerType(View.LAYER_TYPE_SOFTWARE, null);
    }
    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (movie == null || movie.width() <= 0 || movie.height() <= 0) return;
        int duration = Math.max(1, movie.duration());
        movie.setTime((int)((SystemClock.uptimeMillis() - origin) % duration));
        float scale = Math.min((float)getWidth()/movie.width(), (float)getHeight()/movie.height());
        canvas.save();
        canvas.translate((getWidth()-movie.width()*scale)/2, (getHeight()-movie.height()*scale)/2);
        canvas.scale(scale,scale); movie.draw(canvas,0,0); canvas.restore();
        if (isAttachedToWindow() && isShown() && movie.duration() > 0) postInvalidateDelayed(50);
    }
    @Override protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (visibility == VISIBLE) invalidate();
    }
    @Override protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility == VISIBLE) invalidate();
    }
}
