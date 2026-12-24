package com.ssalab.logger.ui.overview;

/** Choose columns from actual dialog width so large text and split-screen remain readable. */
public final class CatalogueLayout {
    private CatalogueLayout() { }
    public static int columns(int widthPx, float density, float fontScale) {
        float widthDp = widthPx / Math.max(.5f, density) - 24;
        float minimumCell = 104 * Math.max(1, fontScale);
        return Math.max(1, Math.min(3, (int)(widthDp / minimumCell)));
    }
}
