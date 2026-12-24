package com.ssalab.logger.data;

/** Validates the editable minutes/seconds before starting timed collection. */
public final class CollectionDuration {
    private CollectionDuration() {}
    public static int parse(String minutes, String seconds) {
        try {
            int m = Integer.parseInt(minutes.trim());
            int s = Integer.parseInt(seconds.trim());
            if (m < 0 || m > 999 || s < 0 || s > 59 || m * 60 + s == 0)
                throw new IllegalArgumentException("Invalid duration");
            return m * 60 + s;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid duration", e);
        }
    }
}
