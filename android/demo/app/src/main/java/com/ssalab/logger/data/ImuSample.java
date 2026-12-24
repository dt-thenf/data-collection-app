package com.ssalab.logger.data;

/** One validated IMU message, shared by recognition and chart listeners without parsing twice. */
public final class ImuSample {
    public final String label, message;
    public final float ax, ay, az, gx, gy, gz;
    /** Optional first CSV field, milliseconds on the device clock. NaN for six-column frames. */
    public final double deviceTimeMs;

    private ImuSample(String label, String message, double[] values, int offset) {
        this.label = label;
        this.message = message;
        deviceTimeMs = offset == 1 ? values[0] : Double.NaN;
        ax = (float)values[offset]; ay = (float)values[offset+1]; az = (float)values[offset+2];
        gx = (float)values[offset+3]; gy = (float)values[offset+4]; gz = (float)values[offset+5];
    }

    public static ImuSample parse(String message) {
        if (message == null || message.isEmpty()) return null;
        int start = 0, colon = message.indexOf(':');
        String label = "";
        if (colon >= 0) {
            String prefix = message.substring(0, colon).trim();
            label = ActivityStateFilter.normalize(prefix);
            if (label.isEmpty() && !"IMU".equalsIgnoreCase(prefix) && !"DATA".equalsIgnoreCase(prefix)) return null;
            start = colon + 1;
        }
        double[] values = new double[7];
        int count = 0;
        try {
            while (start <= message.length()) {
                if (count == 7) return null;
                int comma = message.indexOf(',', start);
                int end = comma < 0 ? message.length() : comma;
                double value = Double.parseDouble(message.substring(start, end).trim());
                if (Double.isNaN(value) || Double.isInfinite(value)) return null;
                values[count++] = value;
                if (comma < 0) break;
                start = comma + 1;
            }
        } catch (NumberFormatException error) { return null; }
        if (count != 6 && count != 7) return null;
        int offset = count == 7 ? 1 : 0;
        if (offset == 1 && values[0] < 0) return null;
        for (int i = offset; i < count; i++) if (Math.abs(values[i]) > Float.MAX_VALUE) return null;
        return new ImuSample(label, message, values, offset);
    }
}
