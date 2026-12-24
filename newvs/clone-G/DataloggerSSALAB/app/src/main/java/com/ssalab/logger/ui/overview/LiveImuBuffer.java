package com.ssalab.logger.ui.overview;

import com.ssalab.logger.data.ImuChartStore;
import java.util.AbstractList;
import java.util.Arrays;
import java.util.RandomAccess;

/* JADX INFO: loaded from: classes12.dex */
public final class LiveImuBuffer extends AbstractList<ImuChartStore.Point> implements RandomAccess {
    private static final int CAPACITY = 2048;
    private static final float WINDOW_SECONDS = 10.0f;
    private int count;
    private int head;
    private long revision;
    private final ImuChartStore.Point[] samples = new ImuChartStore.Point[2048];

    private static boolean finite(float f) {
        return (Float.isNaN(f) || Float.isInfinite(f)) ? false : true;
    }

    @Override // java.util.AbstractList, java.util.AbstractCollection, java.util.Collection, java.util.List
    public boolean add(ImuChartStore.Point point) {
        if (point == null || !finite(point.t) || point.t < 0.0f || !finite(point.ax) || !finite(point.ay) || !finite(point.az) || !finite(point.gx) || !finite(point.gy) || !finite(point.gz) || (this.count > 0 && point.t < get(this.count - 1).t)) {
            return false;
        }
        while (this.count > 0 && (this.count == 2048 || point.t - get(0).t > WINDOW_SECONDS)) {
            this.samples[this.head] = null;
            this.head = (this.head + 1) % 2048;
            this.count--;
        }
        this.samples[(this.head + this.count) % 2048] = point;
        this.count++;
        this.modCount++;
        this.revision++;
        return true;
    }

    @Override // java.util.AbstractList, java.util.AbstractCollection, java.util.Collection, java.util.List
    public void clear() {
        Arrays.fill(this.samples, (Object) null);
        this.count = 0;
        this.head = 0;
        this.modCount++;
        this.revision++;
    }

    @Override // java.util.AbstractList, java.util.List
    public ImuChartStore.Point get(int i) {
        if (i < 0 || i >= this.count) {
            throw new IndexOutOfBoundsException();
        }
        return this.samples[(this.head + i) % 2048];
    }

    public long revision() {
        return this.revision;
    }

    @Override // java.util.AbstractCollection, java.util.Collection, java.util.List
    public int size() {
        return this.count;
    }
}
