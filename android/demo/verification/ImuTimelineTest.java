package com.ssalab.logger.data;

import java.util.ArrayList;
import java.util.List;

public final class ImuTimelineTest {
    static int checks;
    static void ok(boolean value, String why) { checks++; if (!value) throw new AssertionError(why); }
    static void near(float actual, float expected, String why) { ok(Math.abs(actual-expected) < .00001f, why); }
    static List<ImuSample> burst(long first, int count, int period, boolean timestamp) {
        List<ImuSample> result = new ArrayList<>();
        for (int i=0; i<count; i++) result.add(ImuSample.parse("IMU:" + (timestamp ? (first+i*period)+"," : "") + i + ",-2,3,4,5,6"));
        return result;
    }
    public static void main(String[] args) {
        ImuTimeline time = new ImuTimeline();
        time.reset(1000, -1);
        List<ImuSample> samples = burst(1700000000000L, 4, 10, true);
        ok(samples.get(1).deviceTimeMs-samples.get(0).deviceTimeMs == 10, "Epoch timestamps retain millisecond precision");
        float[] t = time.map(samples, 1100);
        for (int i=0;i<4;i++) near(t[i], .07f+i*.01f, "Four bundled samples retain their own capture times");
        near(t[3], .1f, "Last point available immediately at first receipt, with no playback delay");
        t = time.map(burst(1700000000040L,4,10,true), 1160);
        near(t[0], .11f, "Later radio arrival does not stretch the device sampling interval");
        near(t[3], .14f, "Device cadence is independent of packet jitter");
        t = time.map(burst(0,4,10,true), 1200);
        near(t[3], .2f, "Device reset anchors to the current receipt instead of stalling");
        near(t[1]-t[0], .01f, "Timestamp reset retains the new burst's intervals");
        t = time.map(burst(1000000,4,10,true), 1250);
        near(t[3], .25f, "Huge device clock jump cannot put samples in the future");
        time.reset(1000, -1);
        t = time.map(burst(0,4,10,false), 1100);
        for(int i=1;i<4;i++) ok(t[i]>t[i-1], "Legacy batch does not collapse to one x coordinate");
        near(t[3], .1f, "Legacy burst has no extra visual waiting period");
        float previous = t[3];
        for(int n=1;n<=500;n++) {
            long receipt = 1100+n*40;
            t = time.map(burst(0,4,10,false), receipt);
            for(float value:t) {
                ok(value>=previous && value<=(receipt-1000)/1000f+.00001f, "Estimated legacy times stay ordered and never future-dated");
                previous=value;
            }
        }
        t = time.map(burst(0,4,10,false), 25000);
        ok(t[0] > previous+1, "Radio gap remains a visible gap, not a fabricated trace");
        time.reset(1000, .5);
        t = time.map(burst(0,4,10,false), 1510);
        ok(t[0]>=.5f && t[3]<=.51001f, "Rotation preserves monotonic order against restored samples");
        time.reset(1000, -1);
        t = time.map(burst(0,20,10,true), 1005);
        ok(t[0]==0 && t[19]<=.00501f, "Initial burst cannot predate the recognition session");
        time.reset(1000, -1);
        List<ImuSample> mixed=burst(0,2,10,true);
        mixed.add(ImuSample.parse("IMU:1,2,3,4,5,6"));
        t=time.map(mixed,1200);
        ok(t[0]<t[1]&&t[1]<t[2], "Mixed old/new firmware fields use bounded receive-time spacing");
        ok(ImuSample.parse("IMU:0,1e100,2,3,4,5,6")==null, "Reject axis values that overflow float");
        System.out.println("PASS: "+checks+" IMU timing checks (timestamps, BLE bursts, jitter, reset, legacy frames, restoration)");
    }
}
