package com.ssalab.logger.ui;
import android.content.Context;
import android.util.AttributeSet;
import android.widget.RadioGroup;
/** Exclusive segmented selection, with a rounded selected pill inside its own track. */
public final class PillSelector extends RadioGroup {
    public interface Listener { void onChecked(PillSelector group, int id, boolean checked); }
    public PillSelector(Context context, AttributeSet attrs) { super(context, attrs); }
    public int getCheckedButtonId() { return getCheckedRadioButtonId(); }
    public void addOnButtonCheckedListener(Listener listener) {
        setOnCheckedChangeListener((group, id) -> { if (id != -1) listener.onChecked(this, id, true); });
    }
    @Override public void setEnabled(boolean enabled) {
        super.setEnabled(enabled);
        for (int i=0;i<getChildCount();i++) getChildAt(i).setEnabled(enabled);
        setAlpha(enabled ? 1f : 0.65f);
    }
}
