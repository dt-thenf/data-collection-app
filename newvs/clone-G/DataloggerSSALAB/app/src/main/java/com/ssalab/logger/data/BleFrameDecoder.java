package com.ssalab.logger.data;

import java.util.ArrayList;
import java.util.List;

/* JADX INFO: loaded from: classes8.dex */
public final class BleFrameDecoder {
    private static final int MAX = 65536;
    private boolean discarding;
    private final StringBuilder pending = new StringBuilder();

    public static final class Frame {
        public final String message;
        public final ImuSample sample;

        Frame(String str) {
            this.message = str;
            this.sample = ImuSample.parse(str);
        }
    }

    public List<Frame> accept(String str) {
        ArrayList arrayList = new ArrayList();
        for (int i = 0; i < str.length(); i++) {
            char cCharAt = str.charAt(i);
            if (cCharAt == '$') {
                if (!this.discarding && this.pending.length() > 0) {
                    String strTrim = this.pending.toString().trim();
                    if (!strTrim.isEmpty()) {
                        arrayList.add(new Frame(strTrim));
                    }
                }
                this.pending.setLength(0);
                this.discarding = false;
            } else if (!this.discarding) {
                if (this.pending.length() == 65536) {
                    this.pending.setLength(0);
                    this.discarding = true;
                } else {
                    this.pending.append(cCharAt);
                }
            }
        }
        return arrayList;
    }

    public void reset() {
        this.pending.setLength(0);
        this.discarding = false;
    }
}
