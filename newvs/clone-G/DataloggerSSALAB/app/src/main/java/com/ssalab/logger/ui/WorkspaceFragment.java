package com.ssalab.logger.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import androidx.fragment.app.Fragment;
import com.ssalab.logger.MainActivity;
import com.ssalab.logger.R;

/* JADX INFO: loaded from: classes11.dex */
public class WorkspaceFragment extends Fragment {
    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreateView$0(View view) {
        ((MainActivity) requireActivity()).enterWorkspace(false);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreateView$1(View view) {
        ((MainActivity) requireActivity()).enterWorkspace(true);
    }

    @Override // androidx.fragment.app.Fragment
    public View onCreateView(LayoutInflater layoutInflater, ViewGroup viewGroup, Bundle bundle) {
        View viewInflate = layoutInflater.inflate(R.layout.fragment_workspace, viewGroup, false);
        viewInflate.findViewById(R.id.chooseRecognition).setOnClickListener(new View.OnClickListener() { // from class: com.ssalab.logger.ui.WorkspaceFragment$$ExternalSyntheticLambda0
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                WorkspaceFragment.this.lambda$onCreateView$0(view);
            }
        });
        viewInflate.findViewById(R.id.chooseCollection).setOnClickListener(new View.OnClickListener() { // from class: com.ssalab.logger.ui.WorkspaceFragment$$ExternalSyntheticLambda1
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                WorkspaceFragment.this.lambda$onCreateView$1(view);
            }
        });
        return viewInflate;
    }
}
