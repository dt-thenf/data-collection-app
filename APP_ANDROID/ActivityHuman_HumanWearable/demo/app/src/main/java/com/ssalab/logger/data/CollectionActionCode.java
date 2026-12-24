package com.ssalab.logger.data;

/** Codes must be safe for CSV BLE commands and filenames, and cannot alias model classes. */
public final class CollectionActionCode {
    private CollectionActionCode() {}
    public static boolean isNewCode(String code) {
        return code != null && code.matches("[A-Za-z][A-Za-z0-9_]{0,31}")
                && ActivityStateFilter.normalize(code).isEmpty();
    }
}
