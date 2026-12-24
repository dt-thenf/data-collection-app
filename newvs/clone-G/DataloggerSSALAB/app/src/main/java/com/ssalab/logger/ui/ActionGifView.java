package com.ssalab.logger.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Movie;
import android.os.SystemClock;
import android.view.View;

/* JADX INFO: loaded from: classes11.dex */
public final class ActionGifView extends View {
    private final Movie movie;
    private final long origin;

    public ActionGifView(Context context, String str) {
        super(context);
        this.origin = SystemClock.uptimeMillis();
        this.movie = Movie.decodeFile(str);
        setLayerType(1, null);
    }

    @Override // android.view.View
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (this.movie == null || this.movie.width() <= 0 || this.movie.height() <= 0) {
            return;
        }
        this.movie.setTime((int) ((SystemClock.uptimeMillis() - this.origin) % ((long) Math.max(1, this.movie.duration()))));
        float fMin = Math.min(getWidth() / this.movie.width(), getHeight() / this.movie.height());
        canvas.save();
        canvas.translate((getWidth() - (this.movie.width() * fMin)) / 2.0f, (getHeight() - (this.movie.height() * fMin)) / 2.0f);
        canvas.scale(fMin, fMin);
        this.movie.draw(canvas, 0.0f, 0.0f);
        canvas.restore();
        if (isAttachedToWindow() && isShown() && this.movie.duration() > 0) {
            postInvalidateDelayed(50L);
        }
    }

    @Override // android.view.View
    protected void onVisibilityChanged(View view, int i) {
        super.onVisibilityChanged(view, i);
        if (i == 0) {
            invalidate();
        }
    }

    @Override // android.view.View
    protected void onWindowVisibilityChanged(int i) {
        super.onWindowVisibilityChanged(i);
        if (i == 0) {
            invalidate();
        }
    }
}
