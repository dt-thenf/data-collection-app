package com.ssalab.logger.data;
/** Held across screens while the wearable's update Wi-Fi is active. */
public final class UpdateLock {
    private UpdateLock() {}
    public static volatile boolean deviceBusy;
}
