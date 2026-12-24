package com.ssalab.logger.data;

/* JADX INFO: loaded from: classes8.dex */
public final class CollectionActionCode {
    private CollectionActionCode() {
    }

    public static boolean isNewCode(String str) {
        return str != null && str.matches("[A-Za-z][A-Za-z0-9_]{0,31}") && ActivityStateFilter.normalize(str).isEmpty();
    }
}
