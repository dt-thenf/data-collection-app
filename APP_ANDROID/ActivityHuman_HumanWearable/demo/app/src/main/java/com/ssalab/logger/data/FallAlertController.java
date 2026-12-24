package com.ssalab.logger.data;

/** One continuous alert belongs to the displayed fall state, not to individual predictions. */
public final class FallAlertController {
    public interface Motor { void startRepeating(); void cancel(); }
    private final Motor motor;
    private boolean ringing;
    public FallAlertController(Motor motor) { this.motor = motor; }
    public boolean isRinging() { return ringing; }
    public void update(boolean connected, boolean recognizing, String label) {
        boolean next = connected && recognizing && ActivityStateFilter.FALLING.equals(ActivityStateFilter.normalize(label));
        if (next == ringing) return;
        ringing = next;
        if (next) motor.startRepeating(); else motor.cancel();
    }
    public void stop() {
        if (ringing) { ringing = false; motor.cancel(); }
    }
}
