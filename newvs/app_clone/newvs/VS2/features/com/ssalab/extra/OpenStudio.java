package com.ssalab.extra;

import android.content.*;
import android.util.AttributeSet;
import android.widget.*;
import android.app.AlertDialog;
import java.lang.reflect.*;

public final class OpenStudio extends Button {
    public OpenStudio(Context c,AttributeSet attrs){
        super(c,attrs);
        setOnClickListener(v->{
            try {
                Class<?> state=Class.forName("com.ssalab.logger.data.AppState");
                Object app=state.getMethod("get").invoke(null);
                for(String field:new String[]{"recording","recognizing"}){
                    Object data=state.getMethod(field).invoke(app);
                    if(Boolean.TRUE.equals(data.getClass().getMethod("getValue").invoke(data))){
                        Toast.makeText(c,"Dừng phiên đang chạy trước khi mở kịch bản",Toast.LENGTH_LONG).show();return;
                    }
                }
                Class<?> ble=Class.forName("com.ssalab.logger.ble.BleManager");
                Object client=ble.getMethod("get",Context.class).invoke(null,c);
                Runnable enter=()->{
                    try{
                        ble.getMethod("stopScan").invoke(client);
                        ble.getMethod("disconnect").invoke(client);
                        Intent intent = new Intent(c,Studio.class);
                        intent.putExtra("choosePlans", "choose".equals(getTag()));
                        c.startActivity(intent);
                    }catch(Exception e){Toast.makeText(c,"Không chuyển được chế độ BLE",1).show();}
                };
                if(Boolean.TRUE.equals(ble.getMethod("isConnected").invoke(client)))
                    new AlertDialog.Builder(c).setMessage("Chuyển sang thu nhóm sẽ ngắt kết nối đơn. Chọn lại thiết bị ở màn hình tiếp theo.").setPositiveButton("Chuyển",(d,w)->enter.run()).setNegativeButton("Hủy",null).show();
                else enter.run();
            }catch(Exception e){Toast.makeText(c,"Không đọc được trạng thái phiên thu",1).show();}
        });
    }
}
