package local.pura;
public final class SetupTest {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args){
        // TEST: installation, service, authorization and worker are separate stages.
        for(int mask=0;mask<16;mask++){
            boolean trusted=(mask&1)!=0,online=(mask&2)!=0,granted=(mask&4)!=0,alive=(mask&8)!=0;
            check(Setup.step(false,trusted,online,granted,alive)==Setup.MISSING);
            int want=!trusted?Setup.UNKNOWN:!online?Setup.OFFLINE:!granted?Setup.GRANT:!alive?Setup.CONNECT:Setup.READY;
            check(Setup.step(true,trusted,online,granted,alive)==want);
        }
        // TEST: offer only the pinned companion release, leave installation to Android.
        check(Setup.APK.equals("https://github.com/thedjchi/Shizuku/releases/download/v13.7.0-thedjchi/shizuku-v13.7.0-thedjchi.apk"));
        check(!Setup.trusted("unknown") && !Setup.trusted(null));
        check(Setup.trusted(Setup.FORK) && Setup.trusted(Setup.ORIGINAL));
        check(Setup.FORK.length()==64 && !Setup.FORK.equals(Setup.ORIGINAL));
        System.out.println("PASS: companion state matrix and certificate policy");
    }
}
