package local.pura;
import android.app.Activity;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.provider.ContactsContract.*;
import android.provider.ContactsContract.CommonDataKinds.Phone;
import java.io.*;
import java.util.*;

// TEST: disposable AVD only. This class is never compiled into Pura.
public final class LookupTest extends Activity {
    private volatile String result="RUNNING";
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        if(!"local.pura.lookup.test".equals(getPackageName())||!Build.HARDWARE.startsWith("ranchu"))
            throw new IllegalStateException("Test emulator only");
        new Thread(this::test).start();
    }
    // TEST: an attempted opt-in must remain diagnosable across app restarts, even on failure.
    private static void sync(App app){
        HuaweiSync sync=app.summary;
        UiText.language("ru");
        if(sync.change(true)||!sync.report().contains("[OFFLINE]"))throw new AssertionError("offline");
        app.testCall=true;
        if(sync.change(true)||!sync.report().contains("[IN_CALL]"))throw new AssertionError("busy");
        app.testCall=false;
        class Fake extends Binder {
            int calls,expected,desired;
            String result="WRITE_DENIED";
            int before=1,after=-1;
            @Override protected boolean onTransact(int what,Parcel in,Parcel out,int flags){
                if(what!=4)throw new AssertionError("unexpected command");
                in.enforceInterface("local.pura.v3");
                expected=in.readInt();desired=in.readInt();calls++;
                out.writeNoException();out.writeString(result);out.writeInt(before);out.writeInt(after);
                return true;
            }
        }
        Fake worker=new Fake();app.engine=worker;
        if(sync.change(true)||sync.opted())throw new AssertionError("failed opt-in");
        sync=new HuaweiSync(app);
        String ru=sync.report();
        if(!ru.contains("[WRITE_DENIED]")||!ru.contains("Ожидалось 0")||!ru.contains("До попытки 1")
            ||!ru.contains("Синхронизация выключена"))throw new AssertionError("snapshot "+ru);
        UiText.language("en");
        if(!sync.report().contains("Write access denied")||worker.calls!=1)throw new AssertionError("read-only");
        worker.result="UPDATED";worker.after=0;
        if(!sync.change(true)||!sync.opted()||worker.expected!=-1||worker.desired!=0)throw new AssertionError("enable");
        sync.clearReport();
        if(!sync.opted()||!sync.report().contains("No attempts yet"))throw new AssertionError("clear");
        worker.before=0;worker.after=1;
        if(!sync.change(false)||sync.opted()||worker.expected!=0||worker.desired!=1
            ||!sync.report().contains("Restore original value"))throw new AssertionError("restore");
        worker.before=1;worker.after=0;
        if(!sync.change(true))throw new AssertionError("re-enable");
        worker.result="EXTERNAL";worker.after=-1;
        if(sync.change(false)||sync.opted()||!sync.report().contains("[EXTERNAL]"))throw new AssertionError("external");
        // TEST: a second tap is mandatory. Refresh and cancellation must never create a row.
        worker.result="MISSING";worker.before=-2;worker.after=-1;
        if(!sync.requestEnable()||sync.opted()||worker.expected!=-1)throw new AssertionError("offer");
        int calls=worker.calls;
        sync.cancelCreate();sync.create();sync.refresh();
        if(worker.calls!=calls||!sync.report().contains("[MISSING]"))throw new AssertionError("cancel");
        if(!sync.requestEnable())throw new AssertionError("retry after cancel");
        calls=worker.calls;
        app.testCall=true;sync.create();app.testCall=false;
        if(worker.calls!=calls||sync.opted())throw new AssertionError("busy create");
        if(!sync.requestEnable())throw new AssertionError("retry offer");
        worker.result="VERIFY_NO_VALUE";sync.create();
        if(sync.opted()||!sync.report().contains("[VERIFY_NO_VALUE]"))throw new AssertionError("unverified");
        worker.result="MISSING";
        if(!sync.requestEnable())throw new AssertionError("second offer");
        worker.result="CREATED";worker.after=0;sync.create();
        if(!sync.opted()||worker.expected!=-2||worker.desired!=0||!sync.report().contains("[CREATED]"))
            throw new AssertionError("create");
        sync=new HuaweiSync(app);sync.clearReport();
        worker.before=0;worker.result="UNCHANGED";sync.refresh();
        if(!sync.opted()||worker.expected!=0||worker.desired!=0)throw new AssertionError("refresh");
        worker.result="WRITE_DENIED";worker.after=-1;
        if(sync.change(false)||!sync.opted()||worker.desired!=-2)throw new AssertionError("restore denied");
        worker.result="REMOVED";worker.after=-2;
        if(!sync.change(false)||sync.opted()||worker.desired!=-2||worker.expected!=0||
            !sync.report().contains("[REMOVED]"))throw new AssertionError("restore missing");
        sync.clearReport();UiText.language("ru");
    }
    void test(){
        ContentResolver cr=getContentResolver();
        Uri row=null;
        try{
            App app=App.self;
            app.allow(true);
            sync(app);
            app.engine=new Binder();
            if(!app.save(RecordingRules.Mode.OUTSIDE,Collections.emptyMap()))throw new AssertionError("mode");
            app.attached=true;
            ContentValues contact=new ContentValues();
            contact.putNull(RawContacts.ACCOUNT_TYPE);contact.putNull(RawContacts.ACCOUNT_NAME);
            row=cr.insert(RawContacts.CONTENT_URI,contact);
            ContentValues phone=new ContentValues();
            phone.put(Data.RAW_CONTACT_ID,ContentUris.parseId(row));
            phone.put(Data.MIMETYPE,Phone.CONTENT_ITEM_TYPE);
            phone.put(Phone.TYPE,Phone.TYPE_MOBILE);
            phone.put(Phone.NUMBER,"+7 999 000-12-34");
            Uri phoneRow=cr.insert(Data.CONTENT_URI,phone);
            if(phoneRow==null)throw new AssertionError("insert");
            // TEST: live local lookup, rename, no accidental label for a hidden or unknown caller.
            ContentValues name=new ContentValues();
            name.put(Data.RAW_CONTACT_ID,ContentUris.parseId(row));
            name.put(Data.MIMETYPE,CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE);
            name.put(CommonDataKinds.StructuredName.GIVEN_NAME,"Sample");
            Uri nameRow=cr.insert(Data.CONTENT_URI,name);
            SystemClock.sleep(650);
            if(!"Sample".equals(ContactNames.lookup(cr,"89990001234",new CancellationSignal())))throw new AssertionError("name");
            if(!"".equals(ContactNames.lookup(cr,"unknown",new CancellationSignal())))throw new AssertionError("anonymous");
            if(!"".equals(ContactNames.lookup(cr,"+79990005678",new CancellationSignal())))throw new AssertionError("missing");
            ContentValues edit=new ContentValues();
            edit.put(CommonDataKinds.StructuredName.GIVEN_NAME,"Renamed");
            cr.update(nameRow,edit,null,null);
            SystemClock.sleep(350);
            if(!"Renamed".equals(ContactNames.lookup(cr,"+79990001234",new CancellationSignal())))throw new AssertionError("rename");
            // TEST: reverse the stored format and keep the original +7 recording identifiable.
            ContentValues local=new ContentValues();
            local.put(Phone.NUMBER,"8 (999) 000-12-34");
            if(cr.update(phoneRow,local,null,null)!=1)throw new AssertionError("format");
            SystemClock.sleep(350);
            if(!"Renamed".equals(ContactNames.lookup(cr,"+79990001234",new CancellationSignal())))throw new AssertionError("local");
            if(app.autoRecord(true,false,"89990001234"))throw new AssertionError("saved");
            if(app.autoRecord(true,false,"+79990001234"))throw new AssertionError("international");
            if(!app.autoRecord(true,false,"+79990005678"))throw new AssertionError("absent");
            if(app.autoRecord(true,false,"unknown"))throw new AssertionError("hidden");
            if(app.autoRecord(true,false,""))throw new AssertionError("empty");
            com.android.phone.recorder.DialerTest.verify(app);
            result="PASS";
        }catch(Exception|AssertionError e){result="FAIL "+e;}
        finally{if(row!=null)cr.delete(row,null,null);}
    }
    @Override public void dump(String prefix,FileDescriptor fd,PrintWriter pw,String[] args){
        pw.println("PuraLookupTest "+result);
    }
}
