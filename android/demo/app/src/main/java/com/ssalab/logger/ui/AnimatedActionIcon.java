package com.ssalab.logger.ui;

import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Movie;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.util.LruCache;
import android.view.View;
import android.widget.ImageView;
import androidx.core.content.ContextCompat;
import java.io.IOException;
import java.io.InputStream;

/** Full-color wearable-person animation, shared by live results, catalogue and history. */
@SuppressWarnings("deprecation") // Retain the old GIF fallback for minSdk 23.
public final class AnimatedActionIcon {
    private AnimatedActionIcon() {}
    private static final int COLUMNS = 4, ROWS = 2, FRAME_COUNT = 8;
    // Decode each sheet once, with bounded resolution and memory. Evicted images are
    // not recycled: a visible row can still hold a reference to its current sheet.
    private static final LruCache<String, Bitmap> SHEETS = new LruCache<String, Bitmap>(24 * 1024 * 1024) {
        @Override protected int sizeOf(String key, Bitmap bitmap) { return bitmap.getAllocationByteCount(); }
    };

    public static void show(ImageView view, int icon) {
        Drawable current = view.getDrawable();
        if (current instanceof PersonDrawable && ((PersonDrawable) current).icon == icon) {
            view.setImageTintList(null);
            return; // Rebinding the same label must not reset its animation.
        }
        String name = view.getResources().getResourceEntryName(icon);
        Bitmap sheet = loadSheet(view, name);
        if (sheet != null) {
            view.setLayerType(View.LAYER_TYPE_NONE, null);
            view.setImageTintList(null);
            view.setImageDrawable(new PersonDrawable(sheet, view, icon, name));
            return;
        }
        int color = ContextCompat.getColor(view.getContext(), com.ssalab.logger.R.color.text_primary);
        for (ActivityPresentation.Item item : ActivityPresentation.activities()) {
            if (item.icon == icon) { color = ContextCompat.getColor(view.getContext(), item.color); break; }
        }
        if (current instanceof GifDrawable && ((GifDrawable) current).icon == icon) {
            current.setTintList(ColorStateList.valueOf(color));
            return;
        }
        try (InputStream stream = view.getContext().getAssets().open("action_gifs/" + name + ".gif")) {
            Movie movie = Movie.decodeStream(stream);
            if (movie != null) {
                view.setLayerType(View.LAYER_TYPE_SOFTWARE, null);
                view.setImageTintList(null);
                view.setImageDrawable(new GifDrawable(movie, view, icon, color));
                return;
            }
        } catch (IOException ignored) { /* Waiting/transition resources have no animation. */ }
        view.setLayerType(View.LAYER_TYPE_NONE, null);
        view.setImageTintList(null);
        view.setImageResource(icon);
    }

    private static Bitmap loadSheet(ImageView view, String name) {
        Bitmap cached = SHEETS.get(name);
        if (cached != null) return cached;
        String path = "action_people/" + name + ".png";
        try {
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            try (InputStream stream = view.getContext().getAssets().open(path)) {
                BitmapFactory.decodeStream(stream, null, options);
            }
            if (options.outWidth <= 0 || options.outHeight <= 0
                    || options.outWidth % COLUMNS != 0 || options.outHeight % ROWS != 0) return null;
            options.inJustDecodeBounds = false;
            options.inPreferredConfig = Bitmap.Config.ARGB_8888;
            options.inSampleSize = 1;
            while (options.outWidth / (options.inSampleSize * COLUMNS) > 256
                    || options.outHeight / (options.inSampleSize * ROWS) > 256) options.inSampleSize *= 2;
            Bitmap bitmap;
            try (InputStream stream = view.getContext().getAssets().open(path)) {
                bitmap = BitmapFactory.decodeStream(stream, null, options);
            }
            if (bitmap != null) SHEETS.put(name, bitmap);
            return bitmap;
        } catch (IOException ignored) { return null; }
    }

    /** One independent clock per view; no handler or runnable survives an off-screen view. */
    private static final class PersonDrawable extends Drawable {
        private final Bitmap sheet;
        private final ImageView owner;
        private final int icon, cellWidth, cellHeight, frameMillis;
        private final boolean falling;
        private final long started = SystemClock.uptimeMillis();
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Rect source = new Rect();
        private final Rect destination = new Rect();

        PersonDrawable(Bitmap sheet, ImageView owner, int icon, String name) {
            this.sheet = sheet; this.owner = owner; this.icon = icon;
            cellWidth = sheet.getWidth() / COLUMNS; cellHeight = sheet.getHeight() / ROWS;
            frameMillis = name.endsWith("running") ? 85 : name.endsWith("walking") ? 110
                    : name.endsWith("jumping") ? 110 : name.endsWith("standing") || name.endsWith("lying") || name.endsWith("recognition") ? 180 : 140;
            falling = name.endsWith("falling");
        }
        @Override public void draw(Canvas canvas) {
            if (!isVisible() || !owner.isShown() || owner.getWindowVisibility() != View.VISIBLE) return;
            Rect bounds = getBounds();
            if (bounds.isEmpty()) return;
            int duration = FRAME_COUNT * frameMillis + (falling ? 700 : 0);
            long elapsed = (SystemClock.uptimeMillis() - started) % duration;
            int frame = Math.min(FRAME_COUNT - 1, (int) (elapsed / frameMillis));
            int column = frame % COLUMNS, row = frame / COLUMNS;
            source.set(column * cellWidth, row * cellHeight, (column + 1) * cellWidth, (row + 1) * cellHeight);
            float scale = Math.min((float) bounds.width() / cellWidth, (float) bounds.height() / cellHeight);
            int width = Math.round(cellWidth * scale), height = Math.round(cellHeight * scale);
            int left = bounds.left + (bounds.width() - width) / 2;
            int top = bounds.top + (bounds.height() - height) / 2;
            destination.set(left, top, left + width, top + height);
            canvas.drawBitmap(sheet, source, destination, paint);
            owner.postInvalidateDelayed(40);
        }
        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); invalidateSelf(); }
        // Theme tints intentionally never recolor skin, clothes or the red wearable.
        @Override public void setColorFilter(ColorFilter ignored) { }
        @Override public void setTintList(ColorStateList ignored) { }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        @Override public int getIntrinsicWidth() { return cellWidth; }
        @Override public int getIntrinsicHeight() { return cellHeight; }
    }

    private static final class GifDrawable extends Drawable {
        private final Movie movie;
        private final ImageView owner;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final long started = SystemClock.uptimeMillis();
        private final int icon;
        private ColorStateList tint;
        GifDrawable(Movie movie, ImageView owner, int icon, int color) {
            this.movie = movie; this.owner = owner; this.icon = icon;
            setTintList(ColorStateList.valueOf(color));
        }
        @Override public void draw(Canvas canvas) {
            if (!isVisible() || !owner.isShown() || owner.getWindowVisibility() != View.VISIBLE) return;
            Rect bounds = getBounds(); if (bounds.isEmpty()) return;
            int saved = canvas.save();
            float scale = Math.min((float) bounds.width() / movie.width(), (float) bounds.height() / movie.height());
            canvas.translate(bounds.left + (bounds.width() - movie.width() * scale) / 2f,
                    bounds.top + (bounds.height() - movie.height() * scale) / 2f);
            canvas.scale(scale, scale);
            int duration = movie.duration() > 0 ? movie.duration() : 1000;
            movie.setTime((int) ((SystemClock.uptimeMillis() - started) % duration));
            movie.draw(canvas, 0, 0, paint); canvas.restoreToCount(saved);
            owner.postInvalidateDelayed(30);
        }
        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); invalidateSelf(); }
        @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); invalidateSelf(); }
        @Override public void setTintList(ColorStateList colors) { if (colors != null) tint = colors; applyTint(); }
        private void applyTint() {
            if (tint != null) setColorFilter(new PorterDuffColorFilter(
                    tint.getColorForState(getState(), tint.getDefaultColor()), PorterDuff.Mode.SRC_IN));
        }
        @Override protected boolean onStateChange(int[] state) { applyTint(); return true; }
        @Override public boolean isStateful() { return tint != null && tint.isStateful(); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        @Override public int getIntrinsicWidth() { return movie.width(); }
        @Override public int getIntrinsicHeight() { return movie.height(); }
    }
}
