package com.ssalab.logger.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import com.ssalab.logger.MainActivity;
import com.ssalab.logger.R;

/** Full-page entry point; mode persists only after an explicit choice. */
public class WorkspaceFragment extends Fragment {
    @Nullable @Override public View onCreateView(@NonNull LayoutInflater inflater,
            @Nullable ViewGroup parent, @Nullable Bundle state) {
        View view = inflater.inflate(R.layout.fragment_workspace, parent, false);
        view.findViewById(R.id.chooseRecognition).setOnClickListener(v -> ((MainActivity)requireActivity()).enterWorkspace(false));
        view.findViewById(R.id.chooseCollection).setOnClickListener(v -> ((MainActivity)requireActivity()).enterWorkspace(true));
        return view;
    }
}
