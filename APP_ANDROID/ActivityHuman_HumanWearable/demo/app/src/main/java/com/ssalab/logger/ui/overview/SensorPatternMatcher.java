package com.ssalab.logger.ui.overview;

import com.ssalab.logger.data.*;
import com.ssalab.logger.ui.ActivityPresentation;
import java.util.*;

/** Session-local similarity, not a second classifier or an accuracy estimate. */
public final class SensorPatternMatcher {
    public static final class Result {
        public boolean green, updated;
        public String text=com.ssalab.logger.ui.AppText.t("Chờ dữ liệu để so sánh");
    }
    private final Map<String,double[]> references=new HashMap<>();
    private final double[] sum=new double[6], square=new double[6];
    private int count;
    private long since=-1, last=-1;
    private String label="";
    private final Result result=new Result();
    public void reset() { references.clear(); label=""; since=last=-1; clearWindow(); result.green=false; }
    private void clearWindow() { Arrays.fill(sum,0); Arrays.fill(square,0); count=0; }
    public Result accept(ImuSample sample,RecognitionResult prediction,long now) {
        result.updated=false;
        boolean trusted=ActivityStateFilter.isCollectable(prediction.label)
                && prediction.confidencePercent>=80 && now>=prediction.receivedAtMs
                && now-prediction.receivedAtMs<=1500;
        if (!trusted) {
            clearWindow(); since=-1; label=""; result.green=false; result.updated=true;
            result.text=com.ssalab.logger.ui.AppText.t("Chờ nhãn mới có độ tin cậy ≥80% để so sánh cảm biến");
            return result;
        }
        if (!label.equals(prediction.label) || since<0 || (last>=0 && now-last>500)) {
            label=prediction.label; since=now; clearWindow(); result.green=false; result.updated=true;
            result.text=com.ssalab.logger.ui.AppText.t("Đang lấy mẫu cảm biến · ")+ActivityPresentation.forLabel(label).title();
        }
        last=now;
        double[] values={sample.ax,sample.ay,sample.az,sample.gx,sample.gy,sample.gz};
        for(int i=0;i<6;i++){sum[i]+=values[i];square[i]+=values[i]*values[i];} count++;
        if(now-since<1000 || count<20) return result;
        double[] features=new double[12];
        for(int i=0;i<6;i++){features[i]=sum[i]/count;features[i+6]=Math.sqrt(Math.max(0,square[i]/count-features[i]*features[i]));}
        double[] ref=references.get(label);
        result.updated=true;
        if(ref==null){
            references.put(label,features); result.green=false;
            result.text=com.ssalab.logger.ui.AppText.t("Đã lấy mẫu ")+ActivityPresentation.forLabel(label).title()+com.ssalab.logger.ui.AppText.t(" · chờ đoạn tiếp theo");
        } else {
            double error=0;
            for(int i=0;i<12;i++){
                int group=(i%6)<3?0:3;
                double scale=0;
                for(int j=group;j<group+3;j++) scale+=ref[j]*ref[j]+ref[j+6]*ref[j+6];
                double floor=Math.max(0.0001,Math.sqrt(scale)*0.15);
                error+=Math.min(1,Math.abs(features[i]-ref[i])/Math.max(floor,Math.abs(ref[i])));
            }
            int score=(int)Math.round(100*(1-error/12));
            result.green=score>=80;
            result.text=(result.green?com.ssalab.logger.ui.AppText.t("Tương đồng"):com.ssalab.logger.ui.AppText.t("Khác mẫu"))+" · "+ActivityPresentation.forLabel(label).title()+" · "+score+com.ssalab.logger.ui.AppText.t("% (mẫu trong phiên)");
        }
        clearWindow(); since=now;
        return result;
    }
}
