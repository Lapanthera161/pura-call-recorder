package local.pura;
public final class StartupTest {
  static void check(boolean b){if(!b)throw new AssertionError();}
  public static void main(String[] args){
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
