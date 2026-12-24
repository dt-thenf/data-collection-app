package com.ssalab.logger.data;

/** Firmware names both legacy and numbered merged sessions. */
public final class MergedFiles {
    private MergedFiles() {}
    public static boolean isMerged(String path) {
        if (path == null) return false;
        String name = path.substring(path.lastIndexOf('/') + 1).trim();
        return name.matches("(?i)dataset all(?: \\([0-9]+\\))?\\.txt");
    }
}
