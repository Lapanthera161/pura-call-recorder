package local.pura;
import java.io.StringReader;
// TEST: the original name selected by Huawei wins even when the same person rang twice.
public final class JournalPlaybackTest {
    static void ok(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        String a="12345_20261221123000.m4a", b="12345_20261221123200.m4a";
        String p="   18: /storage/emulated/0/Sounds/CallRecord/";
        ok(a.equals(JournalPolicy.track(new StringReader(p+a+"\n"))));
        ok(b.equals(JournalPolicy.track(new StringReader(p+b+"\n"+p+b))));
        ok(JournalPolicy.track(new StringReader(p+b+"\n"+p+a))==null);
        for(String bad:new String[]{"","/storage/emulated/10/Sounds/CallRecord/"+a,p+a+".bak",p+"../"+a,p+"sub/"+a,p+"abc_20261221123000.m4a",p+"123_20260230120000.m4a",p+a+" (deleted)",p+a+"\n"+p+"bad.m4a",p+a+"\n"+"x".repeat(9000)})
            ok(JournalPolicy.track(new StringReader(bad))==null);
        String who="ActivityRecord{c1a u0 com.huawei.soundrecorder/com.android.soundrecorder.RecordListActivity t20}";
        String dump=" topResumedActivity="+who+"\n * Hist  #0: "+who+"\n  launchedFromUid=10111 launchedFromPackage=com.huawei.contacts userId=0\n";
        ok(JournalPolicy.origin(new StringReader(dump)));
        // TEST: a silent detail page (even if Play is delayed) is not the four-dot menu.
        String next=" * Hist  #0: ActivityRecord{c22 u0 com.huawei.contacts/com.android.contacts.activities.DialtactsActivity t18}\n";
        ok(JournalPolicy.menu(new StringReader(dump+next)));
        ok(!JournalPolicy.menu(new StringReader(dump+next.replace("DialtactsActivity","ContactDetailActivity")+next)));
        ok(!JournalPolicy.menu(new StringReader(dump+next.replace("com.huawei.contacts/","other/"))));
        ok(!JournalPolicy.menu(new StringReader(dump.replace("contacts","contacts.fake")+next)));
        ok(!JournalPolicy.menu(new StringReader(dump)));
        ok(JournalPolicy.quiet(1100,true,false,false));
        // TEST: a result requested by the dialer is playback, even before sound starts.
        ok(!JournalPolicy.menu(new StringReader(dump+"  resultTo=ActivityRecord{x} resultWho=null requestCode=103\n"+next)));
        ok(!JournalPolicy.quiet(200,true,false,false));
        ok(JournalPolicy.quiet(380,true,false,false));
        ok(!JournalPolicy.quiet(380,true,true,false));
        ok(!JournalPolicy.quiet(380,true,false,true));
        ok(!JournalPolicy.quiet(1100,false,false,false));
        ok(!JournalPolicy.quiet(1100,true,true,false));
        ok(!JournalPolicy.quiet(1100,true,false,true));
        for(String bad:new String[]{dump.replace("contacts","contacts.fake"),dump.replace(" u0 "," u1 "),dump.replace("topResumedActivity","paused"),dump.replace("RecordListActivity","Home"),dump.replace("launchedFromUid","* Hist #4: ActivityRecord{other}\nlaunchedFromUid")})
            ok(!JournalPolicy.origin(new StringReader(bad)));
        ok(JournalPolicy.match(a,a,a,"hash","hash"));
        ok(!JournalPolicy.match(a,b,b,"hash","hash")&&!JournalPolicy.match(a,a,b,"hash","hash"));
        ok(!JournalPolicy.match(a,a,a,"different","hash")&&!JournalPolicy.match(null,b,b,"x","x"));
        ok(JournalPolicy.fresh(100,300,5,5,true,true,false));
        ok(!JournalPolicy.fresh(100,3400,5,5,true,true,false));
        ok(!JournalPolicy.fresh(100,300,4,5,true,true,false));
        ok(!JournalPolicy.fresh(100,300,5,5,false,true,false));
        ok(!JournalPolicy.fresh(100,300,5,5,true,false,false));
        ok(!JournalPolicy.fresh(100,300,5,5,true,true,true));
        // TEST: the old retry count expired at ~780 ms during cold teardown on the AVD.
        // TEST: a stale external MediaSession does not produce a second audio stream.
        ok(JournalPolicy.onlyRecorder(10111,1,10111));
        ok(!JournalPolicy.onlyRecorder(10111,2,10111));
        ok(!JournalPolicy.onlyRecorder(10111,1,10112));
        ok(!JournalPolicy.onlyRecorder(10111,0,10111));
        ok(!JournalPolicy.onlyRecorder(-1,1,-1));
        ok(JournalPolicy.awaitStop(100,1340));
        ok(!JournalPolicy.awaitStop(100,99));
        ok(!JournalPolicy.awaitStop(100,1800));
        ok(JournalPolicy.resume(600,15000,true,false)&&!JournalPolicy.resume(600,15000,true,true));
        ok(!JournalPolicy.resume(15000,15000,true,false)&&!JournalPolicy.resume(600,15000,false,false));
        System.out.println("PASS: exact journal target, duplicate callers, ambiguous paths, wrong origin, changed audio, stale window and silence gate");
    }
}
