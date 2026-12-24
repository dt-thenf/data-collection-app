package com.ssalab.logger.data;

/* JADX INFO: loaded from: classes8.dex */
public final class FallAlertController {
    private final Motor motor;
    private boolean ringing;

    public interface Motor {
        void cancel();

        void startRepeating();
    }

    public FallAlertController(Motor motor) {
        this.motor = motor;
    }

    public boolean isRinging() {
        return this.ringing;
    }

    public void stop() {
        if (this.ringing) {
            this.ringing = false;
            this.motor.cancel();
        }
    }

    public void update(boolean z, boolean z2, String str) {
        boolean z3 = z && z2 && ActivityStateFilter.FALLING.equals(ActivityStateFilter.normalize(str));
        if (z3 == this.ringing) {
            return;
        }
        this.ringing = z3;
        Motor motor = this.motor;
        if (z3) {
            motor.startRepeating();
        } else {
            motor.cancel();
        }
    }
}
