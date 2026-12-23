package local.pura;
import java.util.*;
public final class DeleteRequestTest {
    private static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args){
        // TEST: only exact, non-empty sets of completed recordings approved by both selectors.
        String a=Tracks.DIR+"/unknown_20260228133000.m4a", b=Tracks.DIR+"/111_20260101000000.m4a";
        check(DeleteRequest.matches(List.of(a,b),List.of(b,a),true));
        check(!DeleteRequest.matches(List.of(a),List.of(a),false));
        check(!DeleteRequest.matches(List.of(a),List.of(b),true));
        check(!DeleteRequest.matches(List.of(a),List.of(a,b),true));
        check(!DeleteRequest.matches(List.of(a,b),List.of(a,a),true));
        check(!DeleteRequest.matches(List.of(),List.of(),true));
        for(String bad:List.of(a+".part",a.replace("/unknown","/../unknown"),a.replace("CallRecord","other"),a.replace("0228","0230")))
            check(!DeleteRequest.matches(List.of(bad),List.of(bad),true));
        // TEST: a returned folder can grant deletion only for the precise local CallRecord tree.
        check(DeleteRequest.folderGrant(Tracks.AUTH,Tracks.DIR,true,true));
        check(!DeleteRequest.folderGrant(Tracks.AUTH,Tracks.DIR,true,false));
        check(!DeleteRequest.folderGrant(Tracks.AUTH,Tracks.DIR,false,true));
        check(!DeleteRequest.folderGrant(Tracks.AUTH,"primary:Sounds",true,true));
        check(!DeleteRequest.folderGrant("other",Tracks.DIR,true,true));
        System.out.println("PASS: explicit delete set, permission, scope, duplicates, partial selections");
    }
}
