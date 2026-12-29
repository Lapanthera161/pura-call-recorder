package local.pura;

import android.content.ContentResolver;
import android.database.Cursor;
import android.net.Uri;
import android.os.CancellationSignal;
import android.provider.ContactsContract.PhoneLookup;

// FIX: lookup only numbers already in the local catalog. Do not copy the contact list.
final class ContactNames {
    static String lookup(ContentResolver resolver,String raw,CancellationSignal signal){
        String n=Tracks.caller(raw);
        if(n.isEmpty())return "";
        // FIX: EMUI may resolve only the spelling stored in the contact. Reject conflicting names.
        String label=null;
        for(String spelling:Tracks.spellings(n)){
            if(signal.isCanceled())return "";
            Uri uri=Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI,Uri.encode(spelling));
            try(Cursor c=resolver.query(uri,new String[]{PhoneLookup.DISPLAY_NAME,PhoneLookup.NUMBER},
                    null,null,null,signal)){
                if(c==null)return "";
                while(c.moveToNext()){
                    if(!n.equals(Tracks.caller(c.getString(1))))continue;
                    label=Tracks.contactLabel(label,c.getString(0));
                    if(label.isEmpty())return "";
                }
            }catch(RuntimeException denied){return "";}
        }
        return label==null||n.equals(Tracks.caller(label))?"":label;
    }
}
