package com.ssalab.logger.data;

/* JADX INFO: loaded from: classes8.dex */
public final class CollectionDuration {
    private CollectionDuration() {
    }

    public static int parse(String str, String str2) {
        try {
            int i = Integer.parseInt(str.trim());
            int i2 = Integer.parseInt(str2.trim());
            if (i < 0 || i > 999 || i2 < 0 || i2 > 59 || (i * 60) + i2 == 0) {
                throw new IllegalArgumentException("Invalid duration");
            }
            return (i * 60) + i2;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid duration", e);
        }
    }
}
