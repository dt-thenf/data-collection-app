package com.ssalab.logger.ui.overview;

import android.app.Dialog;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.DialogFragment;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.ssalab.logger.databinding.ItemActionCatalogueBinding;
import com.ssalab.logger.databinding.ViewActionCatalogueBinding;
import com.ssalab.logger.ui.ActivityPresentation;
import com.ssalab.logger.ui.AnimatedActionIcon;
import com.ssalab.logger.ui.AppText;

/* JADX INFO: loaded from: classes12.dex */
public final class ActionCatalogueDialogFragment extends DialogFragment {
    public static final String TAG = "action_catalogue";
    private ViewActionCatalogueBinding binding;

    private static final class CatalogueAdapter extends RecyclerView.Adapter<CatalogueHolder> {
        CatalogueAdapter() {
            setHasStableIds(true);
        }

        @Override // androidx.recyclerview.widget.RecyclerView.Adapter
        public int getItemCount() {
            return ActivityPresentation.activities().size();
        }

        @Override // androidx.recyclerview.widget.RecyclerView.Adapter
        public long getItemId(int i) {
            return i;
        }

        @Override // androidx.recyclerview.widget.RecyclerView.Adapter
        public void onBindViewHolder(CatalogueHolder catalogueHolder, int i) {
            ActivityPresentation.Item item = ActivityPresentation.activities().get(i);
            AnimatedActionIcon.show(catalogueHolder.binding.actionIcon, item.icon);
            catalogueHolder.binding.actionIcon.setBackgroundResource(item.background);
            catalogueHolder.binding.actionTitle.setText(item.title());
            catalogueHolder.binding.actionTitle.setTextColor(ContextCompat.getColor(catalogueHolder.itemView.getContext(), item.color));
            catalogueHolder.binding.actionEnglish.setText(item.label);
            catalogueHolder.itemView.setContentDescription(item.title() + ", " + item.label);
        }

        @Override // androidx.recyclerview.widget.RecyclerView.Adapter
        public CatalogueHolder onCreateViewHolder(ViewGroup viewGroup, int i) {
            return new CatalogueHolder(ItemActionCatalogueBinding.inflate(LayoutInflater.from(viewGroup.getContext()), viewGroup, false));
        }
    }

    private static final class CatalogueHolder extends RecyclerView.ViewHolder {
        final ItemActionCatalogueBinding binding;

        CatalogueHolder(ItemActionCatalogueBinding itemActionCatalogueBinding) {
            super(itemActionCatalogueBinding.getRoot());
            this.binding = itemActionCatalogueBinding;
        }
    }

    private int dp(int i) {
        return Math.round(i * getResources().getDisplayMetrics().density);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreateDialog$0(View view) {
        dismiss();
    }

    @Override // androidx.fragment.app.DialogFragment
    public Dialog onCreateDialog(Bundle bundle) {
        this.binding = ViewActionCatalogueBinding.inflate(LayoutInflater.from(requireContext()));
        this.binding.btnCloseCatalogue.setOnClickListener(new View.OnClickListener() { // from class: com.ssalab.logger.ui.overview.ActionCatalogueDialogFragment$$ExternalSyntheticLambda0
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                ActionCatalogueDialogFragment.this.lambda$onCreateDialog$0(view);
            }
        });
        this.binding.actionCatalogue.setLayoutManager(new GridLayoutManager(requireContext(), 2));
        this.binding.actionCatalogue.setAdapter(new CatalogueAdapter());
        this.binding.actionCatalogue.setItemAnimator(null);
        Dialog dialog = new Dialog(requireContext());
        dialog.requestWindowFeature(1);
        dialog.setTitle(AppText.t("Các hành động hỗ trợ"));
        dialog.setContentView(this.binding.getRoot());
        dialog.setCanceledOnTouchOutside(true);
        return dialog;
    }

    @Override // androidx.fragment.app.DialogFragment, androidx.fragment.app.Fragment
    public void onDestroyView() {
        if (this.binding != null) {
            this.binding.actionCatalogue.setAdapter(null);
        }
        this.binding = null;
        super.onDestroyView();
    }

    @Override // androidx.fragment.app.DialogFragment, androidx.fragment.app.Fragment
    public void onStart() {
        Window window;
        super.onStart();
        if (this.binding == null || getDialog() == null || (window = getDialog().getWindow()) == null) {
            return;
        }
        View decorView = requireActivity().getWindow().getDecorView();
        int width = decorView.getWidth() > 0 ? decorView.getWidth() : getResources().getDisplayMetrics().widthPixels;
        int height = decorView.getHeight() > 0 ? decorView.getHeight() : getResources().getDisplayMetrics().heightPixels;
        int iMax = Math.max(1, Math.min(dp(600), width - dp(32)));
        int iMax2 = Math.max(1, height - dp(80));
        ((GridLayoutManager) this.binding.actionCatalogue.getLayoutManager()).setSpanCount(CatalogueLayout.columns(iMax, getResources().getDisplayMetrics().density, getResources().getConfiguration().fontScale));
        window.setBackgroundDrawable(new ColorDrawable(0));
        window.setGravity(17);
        window.addFlags(2);
        window.setDimAmount(0.48f);
        window.setLayout(iMax, iMax2);
    }
}
