package local.pura;
// TEST: numeric ordering, exact GitHub version tags, downgrade protection, clock changes.
public final class ReleasePolicyTest {
    static void ok(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args){
        ok(ReleasePolicy.newer("v1.10.0","1.9.9"));
        ok(ReleasePolicy.newer("v2.0.0","1.9.9"));
        ok(!ReleasePolicy.newer("v1.5.0","1.6.0"));
        ok(!ReleasePolicy.newer("v1.6.0","1.6.0"));
        for(String bad:new String[]{"v2.0.0-rc","v1.02.0","v9.0.0/../","V4.0.0","v2.2","v99.1.1?","v9876543212345.0.0"})
            ok(!ReleasePolicy.tag(bad));
        // TEST: migration never opts someone into downloads. Auto respects metered traffic.
        ok(ReleasePolicy.mode(-1,false)==0 && ReleasePolicy.mode(-1,true)==1);
        ok(ReleasePolicy.mode(2,false)==2 && ReleasePolicy.mode(42,false)==0);
        ok(!ReleasePolicy.auto(1,false) && !ReleasePolicy.auto(2,true) && ReleasePolicy.auto(2,false));
        ok(ReleasePolicy.asset("v2.3.0","Pura-2.3.0.apk",310000000,"sha256:"+"a".repeat(64)));
        ok(!ReleasePolicy.asset("v2.3.0","Pura-2.3.0.apk",0,"sha256:"+"a".repeat(64)));
        ok(!ReleasePolicy.asset("v2.3.0","../Pura-2.3.0.apk",30,"sha256:"+"a".repeat(64)));
        ok(!ReleasePolicy.asset("v2.3.0","Pura-2.3.0.apk",30,"sha256:0"));
        ok(ReleasePolicy.redirect("https://release-assets.githubusercontent.com/github-production-release-asset/a?b=c"));
        for(String url:new String[]{"http://objects.githubusercontent.com/a","https://objects.githubusercontent.com.evil/a",
                "https://objects.githubusercontent.com@evil.example/a","https://release-assets.githubusercontent.com:888/a"})
            ok(!ReleasePolicy.redirect(url));
        long day=86400000L;
        ok(!ReleasePolicy.due(false,0,3*day));
        ok(!ReleasePolicy.due(true,day,day*2-1));
        ok(ReleasePolicy.due(true,day,day*2));
        ok(ReleasePolicy.due(true,0,day));
        ok(ReleasePolicy.due(true,day*3,day));
        System.out.println("PASS: release tags, stable ordering and optional daily interval");
    }
}
