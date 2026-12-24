package com.ssalab.logger.ui;

import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.util.LruCache;
import android.widget.ImageView;
import java.io.InputStream;

/* JADX INFO: loaded from: classes11.dex */
public final class AnimatedActionIcon {
    private static final int COLUMNS = 4;
    private static final int FRAME_COUNT = 8;
    private static final int ROWS = 2;
    private static final LruCache<String, Bitmap> SHEETS = new LruCache<String, Bitmap>(16777216) { // from class: com.ssalab.logger.ui.AnimatedActionIcon.1
        /* JADX INFO: Access modifiers changed from: protected */
        @Override // android.util.LruCache
        public int sizeOf(String str, Bitmap bitmap) {
            return bitmap.getAllocationByteCount();
        }
    };

    private static final class PersonDrawable extends Drawable {
        private final int cellHeight;
        private final int cellWidth;
        private final boolean falling;
        private final int frameMillis;
        private final int icon;
        private final ImageView owner;
        private final Bitmap sheet;
        private final long started = SystemClock.uptimeMillis();
        private final Paint paint = new Paint(3);
        private final Rect source = new Rect();
        private final Rect destination = new Rect();

        PersonDrawable(Bitmap bitmap, ImageView imageView, int i, String str) {
            int i2;
            this.sheet = bitmap;
            this.owner = imageView;
            this.icon = i;
            this.cellWidth = Math.max(1, bitmap.getWidth() / 4);
            this.cellHeight = Math.max(1, bitmap.getHeight() / 2);
            if (str.endsWith("running") || str.endsWith("jogging")) {
                i2 = 85;
            } else {
                i2 = 110;
                if (!str.endsWith("walking") && !str.endsWith("upstair") && !str.endsWith("downstair") && !str.endsWith("jumping")) {
                    i2 = (str.endsWith("standing") || str.endsWith("lying") || str.endsWith("recognition")) ? 180 : 140;
                }
            }
            this.frameMillis = i2;
            this.falling = str.endsWith("falling");
        }

        @Override // android.graphics.drawable.Drawable
        public void draw(Canvas canvas) {
            if (isVisible() && this.owner != null) {
                Rect bounds = getBounds();
                if (bounds.isEmpty()) {
                    return;
                }
                int iMin = Math.min(7, (int) (((SystemClock.uptimeMillis() - this.started) % ((long) ((this.frameMillis * 8) + (this.falling ? 700 : 0)))) / ((long) this.frameMillis)));
                int i = iMin % 4;
                int i2 = iMin / 4;
                this.source.set(this.cellWidth * i, this.cellHeight * i2, (i + 1) * this.cellWidth, (i2 + 1) * this.cellHeight);
                float fMin = Math.min(bounds.width() / this.cellWidth, bounds.height() / this.cellHeight);
                int iRound = Math.round(this.cellWidth * fMin);
                int iRound2 = Math.round(this.cellHeight * fMin);
                int iWidth = bounds.left + ((bounds.width() - iRound) / 2);
                int iHeight = bounds.top + ((bounds.height() - iRound2) / 2);
                this.destination.set(iWidth, iHeight, iWidth + iRound, iHeight + iRound2);
                canvas.drawBitmap(this.sheet, this.source, this.destination, this.paint);
                if (this.owner.isShown() && this.owner.getWindowVisibility() == 0) {
                    this.owner.postInvalidateDelayed(this.frameMillis);
                }
            }
        }

        @Override // android.graphics.drawable.Drawable
        public int getIntrinsicHeight() {
            return this.cellHeight;
        }

        @Override // android.graphics.drawable.Drawable
        public int getIntrinsicWidth() {
            return this.cellWidth;
        }

        @Override // android.graphics.drawable.Drawable
        public int getOpacity() {
            return -3;
        }

        @Override // android.graphics.drawable.Drawable
        public void setAlpha(int i) {
            this.paint.setAlpha(i);
            invalidateSelf();
        }

        @Override // android.graphics.drawable.Drawable
        public void setColorFilter(ColorFilter colorFilter) {
        }

        @Override // android.graphics.drawable.Drawable
        public void setTintList(ColorStateList colorStateList) {
        }
    }

    private AnimatedActionIcon() {
    }

    private static Bitmap loadSheet(ImageView imageView, String str, int i) {
        Bitmap bitmap = SHEETS.get(str);
        if (bitmap != null) {
            return bitmap;
        }
        Bitmap bitmapLoadSheetFromAssets = loadSheetFromAssets(imageView, str);
        if (bitmapLoadSheetFromAssets == null) {
            bitmapLoadSheetFromAssets = loadSheetFromResource(imageView, i);
        }
        if (bitmapLoadSheetFromAssets != null) {
            SHEETS.put(str, bitmapLoadSheetFromAssets);
        }
        return bitmapLoadSheetFromAssets;
    }

    private static Bitmap loadSheetFromAssets(ImageView imageView, String str) {
        String str2 = "action_people/" + str + ".png";
        try {
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            InputStream inputStreamOpen = imageView.getContext().getAssets().open(str2);
            try {
                BitmapFactory.decodeStream(inputStreamOpen, null, options);
                if (inputStreamOpen != null) {
                    inputStreamOpen.close();
                }
                if (options.outWidth > 0 && options.outHeight > 0) {
                    options.inJustDecodeBounds = false;
                    options.inPreferredConfig = Bitmap.Config.ARGB_8888;
                    options.inSampleSize = 1;
                    while (true) {
                        if (options.outWidth / (options.inSampleSize * 4) <= 256 && options.outHeight / (options.inSampleSize * 2) <= 256) {
                            break;
                        }
                        options.inSampleSize *= 2;
                    }
                    InputStream inputStreamOpen2 = imageView.getContext().getAssets().open(str2);
                    try {
                        Bitmap bitmapDecodeStream = BitmapFactory.decodeStream(inputStreamOpen2, null, options);
                        if (inputStreamOpen2 != null) {
                            inputStreamOpen2.close();
                        }
                        return bitmapDecodeStream;
                    } catch (Throwable th) {
                        if (inputStreamOpen2 != null) {
                            try {
                                inputStreamOpen2.close();
                            } catch (Throwable th2) {
                                th.addSuppressed(th2);
                            }
                        }
                        throw th;
                    }
                }
                return null;
            } catch (Throwable th3) {
                if (inputStreamOpen != null) {
                    try {
                        inputStreamOpen.close();
                    } catch (Throwable th4) {
                        th3.addSuppressed(th4);
                    }
                }
                throw th3;
            }
        } catch (Throwable th5) {
            return null;
        }
    }

    private static Bitmap loadSheetFromResource(ImageView imageView, int i) {
        Bitmap bitmapDecodeResource = null;
        try {
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            BitmapFactory.decodeResource(imageView.getResources(), i, options);
            if (options.outWidth > 0 && options.outHeight > 0) {
                options.inJustDecodeBounds = false;
                options.inPreferredConfig = Bitmap.Config.ARGB_8888;
                options.inSampleSize = 1;
                while (true) {
                    if (options.outWidth / (options.inSampleSize * 4) <= 256 && options.outHeight / (options.inSampleSize * 2) <= 256) {
                        bitmapDecodeResource = BitmapFactory.decodeResource(imageView.getResources(), i, options);
                        return bitmapDecodeResource;
                    }
                    options.inSampleSize *= 2;
                }
            }
            return null;
        } catch (Throwable th) {
            return bitmapDecodeResource;
        }
    }

    public static void show(ImageView imageView, int i) {
        Drawable drawable = imageView.getDrawable();
        if ((drawable instanceof PersonDrawable) && ((PersonDrawable) drawable).icon == i) {
            imageView.setImageTintList(null);
            return;
        }
        String resourceEntryName = imageView.getResources().getResourceEntryName(i);
        Bitmap bitmapLoadSheet = loadSheet(imageView, resourceEntryName, i);
        if (bitmapLoadSheet != null) {
            imageView.setLayerType(0, null);
            imageView.setImageTintList(null);
            imageView.setImageDrawable(new PersonDrawable(bitmapLoadSheet, imageView, i, resourceEntryName));
        } else {
            imageView.setLayerType(0, null);
            imageView.setImageTintList(null);
            imageView.setImageResource(i);
        }
    }
}
