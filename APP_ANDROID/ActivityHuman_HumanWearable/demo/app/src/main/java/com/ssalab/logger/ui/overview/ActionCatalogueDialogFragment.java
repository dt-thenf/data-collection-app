package com.ssalab.logger.ui.overview;

import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.DialogFragment;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.ssalab.logger.databinding.ItemActionCatalogueBinding;
import com.ssalab.logger.databinding.ViewActionCatalogueBinding;
import com.ssalab.logger.ui.ActivityPresentation;

/** Restorable centred window with one bounded RecyclerView, without reparenting live views. */
public final class ActionCatalogueDialogFragment extends DialogFragment {
    public static final String TAG = "action_catalogue";
    private ViewActionCatalogueBinding binding;

    @NonNull @Override public Dialog onCreateDialog(@Nullable Bundle savedState) {
        binding = ViewActionCatalogueBinding.inflate(LayoutInflater.from(requireContext()));
        binding.btnCloseCatalogue.setOnClickListener(v -> dismiss());
        binding.actionCatalogue.setLayoutManager(new GridLayoutManager(requireContext(), 2));
        binding.actionCatalogue.setAdapter(new CatalogueAdapter());
        binding.actionCatalogue.setItemAnimator(null);
        Dialog dialog = new Dialog(requireContext());
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setTitle(com.ssalab.logger.ui.AppText.t("Các hành động hỗ trợ"));
        dialog.setContentView(binding.getRoot());
        dialog.setCanceledOnTouchOutside(true);
        return dialog;
    }

    @Override public void onStart() {
        super.onStart();
        if (binding == null || getDialog() == null) return;
        Window window = getDialog().getWindow();
        if (window == null) return;
        View screen = requireActivity().getWindow().getDecorView();
        int availableWidth = screen.getWidth() > 0 ? screen.getWidth() : getResources().getDisplayMetrics().widthPixels;
        int availableHeight = screen.getHeight() > 0 ? screen.getHeight() : getResources().getDisplayMetrics().heightPixels;
        int width = Math.max(1, Math.min(dp(600), availableWidth - dp(32)));
        int height = Math.max(1, availableHeight - dp(80));
        float fontScale = getResources().getConfiguration().fontScale;
        int columns = CatalogueLayout.columns(width, getResources().getDisplayMetrics().density, fontScale);
        ((GridLayoutManager) binding.actionCatalogue.getLayoutManager()).setSpanCount(columns);
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.setGravity(Gravity.CENTER);
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        window.setDimAmount(.48f);
        window.setLayout(width, height);
    }

    @Override public void onDestroyView() {
        if (binding != null) binding.actionCatalogue.setAdapter(null);
        binding = null;
        super.onDestroyView();
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }

    private static final class CatalogueAdapter extends RecyclerView.Adapter<CatalogueHolder> {
        CatalogueAdapter() { setHasStableIds(true); }
        @Override public long getItemId(int position) { return position; }
        @Override public int getItemCount() { return ActivityPresentation.activities().size(); }
        @NonNull @Override public CatalogueHolder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
            return new CatalogueHolder(ItemActionCatalogueBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
        }
        @Override public void onBindViewHolder(@NonNull CatalogueHolder holder, int position) {
            ActivityPresentation.Item item = ActivityPresentation.activities().get(position);
            com.ssalab.logger.ui.AnimatedActionIcon.show(holder.binding.actionIcon, item.icon);
            holder.binding.actionIcon.setBackgroundResource(item.background);
            holder.binding.actionTitle.setText(item.title());
            holder.binding.actionTitle.setTextColor(ContextCompat.getColor(holder.itemView.getContext(), item.color));
            holder.binding.actionEnglish.setText(item.label);
            holder.itemView.setContentDescription(item.title() + ", " + item.label);
        }
    }
    private static final class CatalogueHolder extends RecyclerView.ViewHolder {
        final ItemActionCatalogueBinding binding;
        CatalogueHolder(ItemActionCatalogueBinding binding) { super(binding.getRoot()); this.binding=binding; }
    }
}
