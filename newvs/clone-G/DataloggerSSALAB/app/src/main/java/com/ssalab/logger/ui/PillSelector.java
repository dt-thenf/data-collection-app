package com.ssalab.logger.ui;

import android.content.Context;
import android.util.AttributeSet;
import android.widget.RadioGroup;

/* JADX INFO: loaded from: classes11.dex */
public final class PillSelector extends RadioGroup {

    public interface Listener {
        void onChecked(PillSelector pillSelector, int i, boolean z);
    }

    public PillSelector(Context context, AttributeSet attributeSet) {
        super(context, attributeSet);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$addOnButtonCheckedListener$0(Listener listener, RadioGroup radioGroup, int i) {
        if (i != -1) {
            listener.onChecked(this, i, true);
        }
    }

    public void addOnButtonCheckedListener(final Listener listener) {
        setOnCheckedChangeListener(new RadioGroup.OnCheckedChangeListener() { // from class: com.ssalab.logger.ui.PillSelector$$ExternalSyntheticLambda0
            @Override // android.widget.RadioGroup.OnCheckedChangeListener
            public final void onCheckedChanged(RadioGroup radioGroup, int i) {
                PillSelector.this.lambda$addOnButtonCheckedListener$0(listener, radioGroup, i);
            }
        });
    }

    public int getCheckedButtonId() {
        return getCheckedRadioButtonId();
    }

    @Override // android.view.View
    public void setEnabled(boolean z) {
        super.setEnabled(z);
        for (int i = 0; i < getChildCount(); i++) {
            getChildAt(i).setEnabled(z);
        }
        setAlpha(z ? 1.0f : 0.65f);
    }
}
