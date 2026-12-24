package com.ssalab.logger.data;

/* JADX INFO: loaded from: classes8.dex */
public final class MergedFiles {
    private MergedFiles() {
    }

    public static boolean isMerged(String str) {
        if (str == null) {
            return false;
        }
        return str.substring(str.lastIndexOf(47) + 1).trim().matches("(?i)dataset all(?: \\([0-9]+\\))?\\.txt");
    }
}
