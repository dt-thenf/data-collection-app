package com.ssalab.logger.data;

import java.util.List;

/** Maps a BLE burst onto a monotonic chart timeline without delaying or smoothing sensor values. */
public final class ImuTimeline {
    private long originMs;
    private long previousArrivalMs = -1;
    private double lastMappedMs = -1;
    private double lastDeviceMs = Double.NaN, deviceOffsetMs = Double.NaN;
    private double estimatedPeriodMs = 10;

    public void reset(long sessionStartMs, double restoredLastSeconds) {
        originMs = sessionStartMs;
        lastMappedMs = restoredLastSeconds < 0 ? -1 : originMs + restoredLastSeconds * 1000;
        previousArrivalMs = -1;
        lastDeviceMs = deviceOffsetMs = Double.NaN;
        estimatedPeriodMs = 10;
    }

    /** Results are session-relative seconds. Every sample is available on this call, never replayed later. */
    public float[] map(List<ImuSample> samples, long receivedAtMs) {
        int count = samples.size();
        float[] result = new float[count];
        if (count == 0) return result;
        double arrival = Math.max(originMs, receivedAtMs);
        double firstDevice = samples.get(0).deviceTimeMs;
        double endDevice = samples.get(count - 1).deviceTimeMs;
        boolean timestamped = !Double.isNaN(firstDevice);
        for (int i = 1; i < count && timestamped; i++)
            timestamped = !Double.isNaN(samples.get(i).deviceTimeMs)
                    && samples.get(i).deviceTimeMs > samples.get(i - 1).deviceTimeMs;
        // Reject an implausible burst clock span; keep its values using receive-time spacing.
        timestamped &= !Double.isNaN(endDevice) && endDevice - firstDevice <= 10000;

        if (timestamped) {
            boolean reset = Double.isNaN(deviceOffsetMs) || firstDevice <= lastDeviceMs
                    || Math.abs(endDevice + deviceOffsetMs - arrival) > 1000;
            if (reset) deviceOffsetMs = arrival - endDevice;
            // A shorter radio delay must never place a sample in the future.
            if (endDevice + deviceOffsetMs > arrival) deviceOffsetMs = arrival - endDevice;
            for (int i = 0; i < count; i++) {
                double mapped = Math.max(originMs, samples.get(i).deviceTimeMs + deviceOffsetMs);
                mapped = Math.max(lastMappedMs, Math.min(arrival, mapped));
                result[i] = (float)((mapped - originMs) / 1000.0);
                lastMappedMs = mapped;
            }
            if (count > 1) estimatedPeriodMs = clamp((endDevice - firstDevice) / (count - 1), 1, 100);
            lastDeviceMs = endDevice;
        } else {
            long gap = previousArrivalMs < 0 ? 0 : receivedAtMs - previousArrivalMs;
            if (gap > 0 && gap <= 250) {
                double observed = clamp((double)gap / count, 1, 100);
                estimatedPeriodMs += .25 * (observed - estimatedPeriodMs);
            }
            double first = Math.max(originMs, arrival - estimatedPeriodMs * (count - 1));
            first = Math.max(first, lastMappedMs);
            double step = count > 1 ? Math.max(0, arrival - first) / (count - 1) : 0;
            for (int i = 0; i < count; i++) {
                double mapped = Math.max(lastMappedMs, count == 1 ? arrival : first + step * i);
                result[i] = (float)((mapped - originMs) / 1000.0);
                lastMappedMs = mapped;
            }
            lastDeviceMs = deviceOffsetMs = Double.NaN;
        }
        previousArrivalMs = receivedAtMs;
        return result;
    }

    private static double clamp(double value, double low, double high) {
        return Math.max(low, Math.min(high, value));
    }
}
