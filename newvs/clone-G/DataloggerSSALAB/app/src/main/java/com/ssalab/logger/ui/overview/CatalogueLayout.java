package com.ssalab.logger.ui.overview;

/* JADX INFO: loaded from: classes12.dex */
public final class CatalogueLayout {
    private CatalogueLayout() {
    }

    public static int columns(int i, float f, float f2) {
        return Math.max(1, Math.min(3, (int) (((i / Math.max(0.5f, f)) - 24.0f) / (Math.max(1.0f, f2) * 104.0f))));
    }
}
