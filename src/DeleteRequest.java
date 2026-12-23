package local.pura;
import java.util.*;
final class DeleteRequest {
    private DeleteRequest(){}
    // FIX: a document picker grant can never broaden a pending delete selection.
    static boolean matches(List<String> expected,List<String> picked,boolean write){
        if(!write||expected.isEmpty()||expected.size()!=picked.size())return false;
        Set<String> ids=new HashSet<>(expected);
        if(ids.size()!=expected.size())return false;
        String prefix=Tracks.DIR+"/";
        for(String id:picked)
            if(id==null||!ids.remove(id)||!id.startsWith(prefix)||Tracks.parse(id.substring(prefix.length()))==null)return false;
        return ids.isEmpty();
    }
}
