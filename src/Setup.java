package local.pura;
final class Setup {
    static final String APK="https://github.com/thedjchi/Shizuku/releases/download/v13.7.0-thedjchi/shizuku-v13.7.0-thedjchi.apk";
    static final String MANAGER="moe.shizuku.privileged.api";
    static final String FORK="947e81ed49d6cde4006bd64b94ab69e63f50074ce01451d1bf30acb14e591f37";
    static final String ORIGINAL="268b5590e868fb08bae7e0ac413564cd1ff88f5ccff74af9dbd0dc918e30db30";
    static final int MISSING=0, UNKNOWN=1, OFFLINE=2, GRANT=3, CONNECT=4, READY=5;
    static boolean trusted(String digest){return FORK.equals(digest)||ORIGINAL.equals(digest);}
    // FIX: presence of the manager alone never proves that recording is ready.
    static int step(boolean installed,boolean trusted,boolean online,boolean granted,boolean alive){
        return !installed?MISSING:!trusted?UNKNOWN:!online?OFFLINE:!granted?GRANT:!alive?CONNECT:READY;
    }
}
