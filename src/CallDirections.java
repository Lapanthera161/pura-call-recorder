package local.pura;

import android.content.ContentResolver;
import android.database.Cursor;
import android.os.CancellationSignal;
import android.provider.CallLog.Calls;

// FIX: a local, opt-in read of answered calls in a narrow time range.
// No logs, writes, call audio, account identifiers or persistent history.
final class CallDirections {
    static int lookup(ContentResolver resolver,Tracks track,long duration,CancellationSignal signal){
        long time=track.startMillis();
        if(time<=0||duration<=0||Tracks.caller(track.number).isEmpty())return 0;
        String[] fields={Calls.NUMBER,Calls.DATE,Calls.DURATION,Calls.TYPE};
        String where=Calls.DATE+" >= ? AND "+Calls.DATE+" <= ? AND "+Calls.TYPE+" IN (?,?) AND "+Calls.DURATION+" > 0";
        String[] args={Long.toString(time-120000),Long.toString(time+1000),
            String.valueOf(Calls.INCOMING_TYPE),String.valueOf(Calls.OUTGOING_TYPE)};
        int match=0;
        try(Cursor c=resolver.query(Calls.CONTENT_URI,fields,where,args,null,signal)){
            if(c==null)return 0;
            while(c.moveToNext()){
                match=track.direction(match,c.getString(0),c.getLong(1),c.getLong(2),c.getInt(3),duration);
                if(match<0)return 0;
            }
        }catch(RuntimeException denied){return 0;}
        return match;
    }
}
