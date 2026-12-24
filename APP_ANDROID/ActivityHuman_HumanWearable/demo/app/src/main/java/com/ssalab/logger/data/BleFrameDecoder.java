package com.ssalab.logger.data;

import java.util.ArrayList;
import java.util.List;

/** Single-worker stream decoder. Dollar framing also protects multiline downloaded file data. */
public final class BleFrameDecoder {
    public static final class Frame {
        public final String message;
        public final ImuSample sample;
        Frame(String message) { this.message=message; sample=ImuSample.parse(message); }
    }
    private final StringBuilder pending = new StringBuilder();
    private boolean discarding;
    private static final int MAX = 65536;
    public void reset() { pending.setLength(0); discarding=false; }
    public List<Frame> accept(String part) {
        List<Frame> frames=new ArrayList<>();
        // Append incrementally so even oversized notifications cannot grow the buffer unbounded.
        for (int i=0;i<part.length();i++) {
            char c=part.charAt(i);
            if (c=='$') {
                if (!discarding && pending.length()>0) {
                    String message=pending.toString().trim();
                    if (!message.isEmpty()) frames.add(new Frame(message));
                }
                pending.setLength(0); discarding=false;
            } else if (!discarding) {
                if (pending.length()==MAX) { pending.setLength(0); discarding=true; }
                else pending.append(c);
            }
        }
        return frames;
    }
}
