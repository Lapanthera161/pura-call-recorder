package local.pura;

import java.util.*;

// FIX: milliseconds in the original track, independent of speed and skipped pauses.
final class ClipPolicy {
    static final int STEP=40;
    static String clock(int ms){
        int h=ms/3600000;
        return (h>0?h+":":"")+String.format(Locale.ROOT,"%02d:%02d,%02d",ms/60000%60,ms/1000%60,ms/10%100);
    }
    static boolean trim(int a,int b,int length){
        return a>=0&&b<=length&&b-a>=500&&(a>0||b<length);
    }
    static int[] skips(int[] peaks){
        int max=0;
        for(int p:peaks)max=Math.max(max,p);
        if(max<64)return new int[0];
        int floor=Math.min(120,Math.max(4,max/200)),i=0,n=0;
        int[] out=new int[peaks.length];
        while(i<peaks.length){
            if(peaks[i]>floor){i++;continue;}
            int a=i;while(i<peaks.length&&peaks[i]<=floor)i++;
            if((i-a)*STEP>=760){out[n++]=a*STEP+160;out[n++]=i*STEP-160;}
        }
        return Arrays.copyOf(out,n);
    }
    static int next(int[] skips,int ms){
        int lo=0,hi=skips.length/2;
        while(lo<hi){
            int m=(lo+hi)>>>1;
            if(skips[m*2+1]<=ms)lo=m+1;else hi=m;
        }
        return lo*2<skips.length&&skips[lo*2]<=ms&&skips[lo*2+1]-ms>120?skips[lo*2+1]:ms;
    }
}
