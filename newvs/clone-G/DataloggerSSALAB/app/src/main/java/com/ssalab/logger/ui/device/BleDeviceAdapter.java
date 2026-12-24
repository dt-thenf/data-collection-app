package com.ssalab.logger.ui.device;

import android.bluetooth.le.ScanResult;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import androidx.recyclerview.widget.RecyclerView;
import com.ssalab.logger.ble.BleManager;
import com.ssalab.logger.databinding.ItemBleDeviceBinding;
import java.util.ArrayList;
import java.util.List;

/* JADX INFO: loaded from: classes3.dex */
public class BleDeviceAdapter extends RecyclerView.Adapter<BleDeviceAdapter.Holder> {
    private final List<ScanResult> data = new ArrayList();
    private final ClickListener listener;

    public interface ClickListener {
        void onClick(ScanResult scanResult);
    }

    final class Holder extends RecyclerView.ViewHolder {
        final ItemBleDeviceBinding b;

        Holder(ItemBleDeviceBinding itemBleDeviceBinding) {
            super(itemBleDeviceBinding.getRoot());
            this.b = itemBleDeviceBinding;
        }

        /* JADX INFO: Access modifiers changed from: private */
        public /* synthetic */ void lambda$bind$0(ScanResult scanResult, View view) {
            BleDeviceAdapter.this.listener.onClick(scanResult);
        }

        void bind(final ScanResult scanResult) {
            this.b.tvBleName.setText(BleManager.displayName(scanResult));
            this.b.tvBleAddress.setText(scanResult.getDevice().getAddress());
            this.b.tvBleRssi.setText(scanResult.getRssi() + " dBm");
            this.b.getRoot().setOnClickListener(new View.OnClickListener() { // from class: com.ssalab.logger.ui.device.BleDeviceAdapter$Holder$$ExternalSyntheticLambda0
                @Override // android.view.View.OnClickListener
                public final void onClick(View view) {
                    BleDeviceAdapter.Holder.this.lambda$bind$0(scanResult, view);
                }
            });
        }
    }

    public BleDeviceAdapter(ClickListener clickListener) {
        this.listener = clickListener;
    }

    @Override // androidx.recyclerview.widget.RecyclerView.Adapter
    public int getItemCount() {
        return this.data.size();
    }

    @Override // androidx.recyclerview.widget.RecyclerView.Adapter
    public void onBindViewHolder(Holder holder, int i) {
        holder.bind(this.data.get(i));
    }

    @Override // androidx.recyclerview.widget.RecyclerView.Adapter
    public Holder onCreateViewHolder(ViewGroup viewGroup, int i) {
        return new Holder(ItemBleDeviceBinding.inflate(LayoutInflater.from(viewGroup.getContext()), viewGroup, false));
    }

    public void submit(List<ScanResult> list) {
        this.data.clear();
        this.data.addAll(list);
        notifyDataSetChanged();
    }
}
