package com.ssalab.logger.ui.device;

import android.bluetooth.le.ScanResult;
import android.view.*;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.ssalab.logger.ble.BleManager;
import com.ssalab.logger.databinding.ItemBleDeviceBinding;
import java.util.*;

public class BleDeviceAdapter extends RecyclerView.Adapter<BleDeviceAdapter.Holder> {
    public interface ClickListener { void onClick(ScanResult result); }
    private final List<ScanResult> data=new ArrayList<>(); private final ClickListener listener;
    public BleDeviceAdapter(ClickListener l){listener=l;}
    public void submit(List<ScanResult> list){data.clear();data.addAll(list);notifyDataSetChanged();}
    @NonNull @Override public Holder onCreateViewHolder(@NonNull ViewGroup p,int t){return new Holder(ItemBleDeviceBinding.inflate(LayoutInflater.from(p.getContext()),p,false));}
    @Override public void onBindViewHolder(@NonNull Holder h,int p){h.bind(data.get(p));}
    @Override public int getItemCount(){return data.size();}
    final class Holder extends RecyclerView.ViewHolder{final ItemBleDeviceBinding b;Holder(ItemBleDeviceBinding b){super(b.getRoot());this.b=b;}
        void bind(ScanResult r){b.tvBleName.setText(BleManager.displayName(r));b.tvBleAddress.setText(r.getDevice().getAddress());b.tvBleRssi.setText(r.getRssi()+" dBm");b.getRoot().setOnClickListener(v->listener.onClick(r));}}
}
