package local.pura;
import java.time.*;
import java.util.*;
import java.io.*;

// TEST: real EMUI event shapes, synthetic times and call identifiers. No participant data.
public final class PlayerFeaturesTest {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        String raw="Call00000000-0000-0000-0000-000000000001 [12 дек. 2026\u202fг. 13:15:12](MT - incoming)(User=UserHandle{0})\n"
            +"Target PhoneAccount: ComponentInfo{com.android.phone/com.android.services.telephony.TelephonyConnectionService}\n"
            +"13:15:12.011 - SET_ACTIVE (new conference call):CSW.aCC\n"
            +"13:15:12.020 - ADD_CHILD (RecordEntry TC@65):CSW\n"
            +"13:15:12.025 - ADD_CHILD (RecordEntry TC@64):CSW\n"
            +"13:15:25.676 - REMOVE_CHILD (RecordEntry TC@65):CSW\n";
        long t=LocalDateTime.of(2026,12,12,13,15,13).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        long[] calls=Conference.parse(raw);
        check(Conference.matches(calls,t,9200));
        check(!Conference.matches(calls,t+14000,9200));
        check(!Conference.matches(calls,t-17000,2000));
        check(!Conference.matches(calls,t,0));
        check(!Conference.matches(Conference.parse(raw+raw),t,9200));
        for(String bad:new String[]{"",raw.replace("TC@64","TC@65"),raw.replace("ADD_CHILD","SET_HOLD"),
                raw.replace("new conference call","active set explicitly"),raw.replace("REMOVE_CHILD","UNRELATED"),
                raw.replace("TelephonyConnectionService","Other"),raw.replace("UserHandle{0}","UserHandle{1}")})
            check(!Conference.matches(Conference.parse(bad),t,9200));
        check(ClipPolicy.clock(61621).equals("01:01,62"));
        check(ClipPolicy.clock(3600200).equals("1:00:00,20"));
        check(!ClipPolicy.trim(0,2000,2000)&&!ClipPolicy.trim(1990,2000,2000));
        check(ClipPolicy.trim(750,2000,2000)&&!ClipPolicy.trim(-10,3000,3500));
        int[] a=new int[150];Arrays.fill(a,1000);Arrays.fill(a,20,60,0);
        int[] silences=ClipPolicy.skips(a);
        check(ClipPolicy.next(silences,1100)>2000&&ClipPolicy.next(silences,1100)<2400);
        check(ClipPolicy.next(silences,600)==600);
        check(ClipPolicy.next(ClipPolicy.skips(new int[200]),400)==400);
        Arrays.fill(a,500);Arrays.fill(a,20,25,0);
        check(ClipPolicy.skips(a).length==0);
        System.out.println("PASS: conference identity, duplicate/held/hidden calls, range, silence and playback clock");
    }
}
