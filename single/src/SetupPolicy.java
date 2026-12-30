package local.pura;

// FIX: feature identities survive version changes. Never reuse a retired bit.
final class SetupPolicy {
    static final int SERVICE=1,NAMES=2,LOG=4,FOLDER=8,PLAY=16,LIST=32,ACCESS=64,WRITE=128;
    static final int LEGACY=SERVICE|NAMES|LOG|FOLDER|PLAY|LIST|ACCESS|WRITE;
    static final int CURRENT=LEGACY;
    static int offer(boolean upgrade,int seen,int available,int ready){
        int known=seen>=0?seen:(upgrade?LEGACY:0);
        return available&~known&~ready;
    }
    // FIX: batch only opted-in dangerous permissions. SAF and accessibility are separate.
    static int batch(int pending,int granted){return pending&~granted&(NAMES|LOG);}
    // FIX: an existing read grant permits an immediate, explicit upgrade to write access.
    static int defer(int pending,int granted,boolean connected){
        if(connected||(granted&FOLDER)!=0)return 0;
        return pending&(FOLDER|WRITE);
    }
    static int steps(int selected,int granted){
        int required=selected&(NAMES|LOG|FOLDER|WRITE);
        if((selected&(PLAY|LIST))!=0)required|=FOLDER|ACCESS;
        if((required&WRITE)!=0)required&=~FOLDER;
        return required&~granted;
    }
}
