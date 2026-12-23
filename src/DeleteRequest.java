package local.pura;
import java.util.*;
final class DeleteRequest {
    private DeleteRequest(){}
    // FIX: both flags must be granted by the system for the same specific folder.
    static boolean folderGrant(String auth,String id,boolean read,boolean write){
        return read && write && Tracks.validFolder(auth,id);
    }
    // FIX: a document picker grant can never broaden a pending delete selection.
    static boolean matches(List<String> expected,List<String> picked,boolean write){
        return matches(expected,picked,write,Collections.emptySet());
    }
    // FIX: renamed M4A must also belong to a checked catalog row.
    static boolean matches(List<String> expected,List<String> picked,boolean write,Set<String> recovered){
        if(!write||expected.isEmpty()||expected.size()!=picked.size())return false;
        Set<String> ids=new HashSet<>(expected);
        if(ids.size()!=expected.size())return false;
        String prefix=Tracks.DIR+"/";
        for(String id:picked)
            if(id==null||!ids.remove(id)||!id.startsWith(prefix)||
                (Tracks.parse(id.substring(prefix.length()))==null &&
                    (!recovered.contains(id)||!Catalog.safe(id.substring(prefix.length())))))return false;
        return ids.isEmpty();
    }
}
