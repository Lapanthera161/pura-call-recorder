package local.pura;
import java.io.*;
import java.util.*;

public final class CatalogTest {
    static void check(boolean yes){if(!yes)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        // TEST: names are transient, no changes to the caller, alias, or filename.
        Tracks saved=Tracks.parse("89990001234_20261222133000.m4a");
        // TEST: a direction belongs to one uniquely matched, answered SIM call.
        long start=saved.startMillis();
        check(start>0);
        check(saved.direction(0,"+7 999 000-12-34",start-8000,82,2,82324)==2);
        check(saved.direction(0,"89990001234",start-19000,18,1,18900)==1);
        check(saved.direction(0,"+79990001235",start,18,1,18900)==0);
        check(saved.direction(0,"+79990001234",start+3000,18,1,18900)==0);
        check(saved.direction(0,"+79990001234",start-125000,18,1,18900)==0);
        check(saved.direction(0,"+79990001234",start-3000,0,1,1500)==0);
        check(saved.direction(0,"+79990001234",start-3000,18,3,18900)==0);
        check(saved.direction(0,"+79990001234",start-3000,82,2,6200)==0);
        check(saved.direction(2,"+79990001234",start-3000,18,1,18900)==-1);
        check(saved.direction(-1,"+79990001234",start-3000,18,1,18900)==-1);
        check(Tracks.parse("unknown_20261222133000.m4a").direction(0,"unknown",start,18,1,18900)==0);
        check(saved.matches("ОЛЬГА","Смета","Ольга С."));
        check(saved.matches("смета","Смета","Ольга С."));
        check(saved.matches("999 000","Смета","Ольга С."));
        check(!saved.matches("ольга","Смета",""));
        check(saved.number.equals("89990001234"));
        check(Tracks.contactLabel(" Ольга ", "Ольга").equals("Ольга"));
        check(Tracks.contactLabel("Ольга","Другое имя").isEmpty());
        // TEST: keep the original caller, time and title key after an external rename.
        String first="111_20261222133000.m4a",second="222_20261223143000.m4a",renamed="Разговор.m4a";
        String a=Catalog.digest(new ByteArrayInputStream(new byte[]{1,2,3}),3);
        String b=Catalog.digest(new ByteArrayInputStream(new byte[]{1,3,2}),3);
        check(!a.equals(b));
        check(Tracks.parse(renamed)==null);
        Catalog.Match m=Catalog.match(Map.of(first,a),Map.of(renamed,a));
        check(first.equals(m.byFile.get(renamed))&&m.missing==0&&m.restored==1);
        check(Tracks.parse(m.byFile.get(renamed)).number.equals("111"));
        // TEST: duplicates or equal sizes alone are insufficient evidence.
        check(Catalog.match(Map.of(first,a),Map.of(renamed,b)).byFile.isEmpty());
        check(Catalog.match(Map.of(first,a),Map.of(renamed,a,"copy.m4a",a)).byFile.isEmpty());
        check(Catalog.match(Map.of(first,a,second,a),Map.of(renamed,a)).byFile.isEmpty());
        m=Catalog.match(Map.of(first,a),Map.of(first,a,renamed,a));
        check(m.byFile.size()==1&&first.equals(m.byFile.get(first)));
        // TEST: retain missing associations, reject unrelated replacements and conflicting numbers.
        check(Catalog.match(Map.of(first,a),Map.of()).missing==1);
        check(Catalog.match(Map.of(first,a),Map.of(first,b)).byFile.isEmpty());
        check(Catalog.match(Map.of(first,a),Map.of(second,a)).byFile.isEmpty());
        check(Catalog.match(Map.of(),Map.of(first,a)).byFile.get(first).equals(first));
        for(String bad:List.of("../evil.m4a","x/voice.m4a","a\\b.m4a",".pura-1.part","x.ogg",".hidden.m4a","x\ny.m4a")){
            check(!Catalog.safe(bad));
            check(Catalog.match(Map.of(first,a),Map.of(bad,a)).byFile.isEmpty());
        }
        try{Catalog.digest(new ByteArrayInputStream(new byte[]{1}),2);throw new AssertionError();}
        catch(IOException expected){}
        check(DeleteRequest.matches(List.of(Tracks.DIR+"/"+renamed),List.of(Tracks.DIR+"/"+renamed),true,Set.of(Tracks.DIR+"/"+renamed)));
        check(!DeleteRequest.matches(List.of(Tracks.DIR+"/"+renamed),List.of(Tracks.DIR+"/"+renamed),true));
        System.out.println("PASS: restore, copies, conflicts, truncation, missing originals and deletion scope");
    }
}
