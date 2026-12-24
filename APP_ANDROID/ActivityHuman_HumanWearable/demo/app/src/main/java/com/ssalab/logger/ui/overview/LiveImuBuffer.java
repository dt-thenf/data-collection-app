package com.ssalab.logger.ui.overview;

import com.ssalab.logger.data.ImuChartStore;
import java.util.AbstractList;
import java.util.Arrays;
import java.util.RandomAccess;

/** Main-thread ring: bounded history without shifting/copying a list for every BLE sample. */
public final class LiveImuBuffer extends AbstractList<ImuChartStore.Point> implements RandomAccess {
    // Ten seconds at 200 Hz, plus a little headroom. Time expiry still bounds low-rate streams.
    private static final int CAPACITY = 2048;
    private static final float WINDOW_SECONDS = 10f;
    private final ImuChartStore.Point[] samples = new ImuChartStore.Point[CAPACITY];
    private int head, count;
    private long revision;
    public long revision() { return revision; }

    @Override public int size() { return count; }

    @Override public ImuChartStore.Point get(int index) {
        if (index < 0 || index >= count) throw new IndexOutOfBoundsException();
        return samples[(head + index) % CAPACITY];
    }

    private static boolean finite(float value) {
        return !Float.isNaN(value) && !Float.isInfinite(value);
    }

    @Override public boolean add(ImuChartStore.Point point) {
        if (point == null || !finite(point.t) || point.t < 0 ||
                !finite(point.ax) || !finite(point.ay) || !finite(point.az) ||
                !finite(point.gx) || !finite(point.gy) || !finite(point.gz) ||
                (count > 0 && point.t < get(count - 1).t)) return false;
        while (count > 0 && (count == CAPACITY || point.t - get(0).t > WINDOW_SECONDS)) {
            samples[head] = null;
            head = (head + 1) % CAPACITY;
            count--;
        }
        samples[(head + count) % CAPACITY] = point;
        count++;
        modCount++;
        revision++;
        return true;
    }

    @Override public void clear() {
        Arrays.fill(samples, null);
        head = count = 0;
        modCount++;
        revision++;
    }
}
