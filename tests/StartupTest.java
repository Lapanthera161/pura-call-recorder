package local.pura;
public final class StartupTest {
  static void check(boolean b){if(!b)throw new AssertionError();}
  public static void main(String[] args){
    // TEST: a request is allowed only after explicit setup, on this boot, while offline.
    String example="aB4".repeat(8);
    check(Startup.valid(example)&&!Startup.valid(example+"x")&&!Startup.valid(null));
    check(!Startup.valid(example.substring(1))&&!Startup.valid("!"+example.substring(1)));
    check(Startup.request(Setup.OFFLINE,1,0,true,true));
    check(!Startup.request(Setup.OFFLINE,1,1,true,true));
    check(!Startup.request(Setup.OFFLINE,1,0,false,true));
    check(!Startup.request(Setup.OFFLINE,1,0,true,false));
    check(!Startup.request(Setup.OFFLINE,2,1,true,true));
    check(Startup.request(Setup.OFFLINE,3,1,true,true));
    check(!Startup.request(Setup.OFFLINE,3,3,true,true));
    check(!Startup.request(Setup.OFFLINE,4,0,true,true));
    for(int step:new int[]{Setup.READY,Setup.MISSING,Setup.UNKNOWN,Setup.CONNECT,Setup.GRANT})
        check(!Startup.request(step,1,0,true,true));
    check(Startup.more(Setup.OFFLINE,3,true)&&!Startup.more(Setup.OFFLINE,4,true));
    check(!Startup.more(Setup.OFFLINE,2,false)&&!Startup.more(Setup.READY,1,true));
    // TEST: a request at round 3 is not a successful start at round 4.
    check(Startup.report(Setup.OFFLINE,4,3,true).contains("не ответил"));
    check(!Startup.report(Setup.OFFLINE,3,3,true).contains("не ответил"));
    check(!Startup.report(Setup.READY,4,3,true).contains("не ответил"));
    check(Startup.report(Setup.OFFLINE,4,3,false).contains("не удалось"));
    check(Startup.report(-1,4,3,true).isEmpty());
    // TEST: never reuse an old successful boot diagnostic.
    check(!Startup.same(45,46)&&!Startup.same(-1,-1)&&Startup.same(46,46));
    check(Startup.retry(Setup.OFFLINE,0)&&Startup.retry(Setup.CONNECT,1));
    check(!Startup.retry(Setup.OFFLINE,2)&&!Startup.retry(Setup.READY,0));
    check(!Startup.retry(Setup.UNKNOWN,0)&&!Startup.retry(Setup.MISSING,0));
    check(Startup.label(Setup.OFFLINE).contains("Shizuku"));
    check(!Startup.label(Setup.GRANT).equals(Startup.label(Setup.READY)));
    check(Startup.label(-1).length()>0);
    System.out.println("PASS: new boot, stale result, offline, retry limit, untrusted companion, ready");
  }
}
