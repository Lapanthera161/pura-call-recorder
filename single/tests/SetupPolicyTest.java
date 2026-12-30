package local.pura;

// TEST: trigger only once per new setting, even after a refusal or an ordinary upgrade.
public final class SetupPolicyTest {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args){
        // TEST: request both groups together, accept only the grants Android actually returned.
        int reads=SetupPolicy.NAMES|SetupPolicy.LOG;
        check(SetupPolicy.batch(reads|SetupPolicy.ACCESS|SetupPolicy.FOLDER,0)==reads);
        check(SetupPolicy.batch(reads,SetupPolicy.NAMES)==SetupPolicy.LOG);
        check(SetupPolicy.batch(SetupPolicy.LOG,0)==SetupPolicy.LOG);
        check(SetupPolicy.batch(reads,reads)==0);
        check(SetupPolicy.batch(SetupPolicy.FOLDER,0)==0);
        check(SetupPolicy.batch(SetupPolicy.NAMES,SetupPolicy.LOG)==SetupPolicy.NAMES);
        // TEST: delay only the missing folder, retaining scope and independent choices.
        int folder=SetupPolicy.FOLDER, write=SetupPolicy.WRITE;
        check(SetupPolicy.defer(folder|reads|SetupPolicy.ACCESS,0,false)==folder);
        check(SetupPolicy.defer(write|SetupPolicy.ACCESS,0,false)==write);
        check(SetupPolicy.defer(write,folder,false)==0);
        check(SetupPolicy.defer(folder,0,true)==0);
        check(SetupPolicy.defer(reads|SetupPolicy.ACCESS,0,false)==0);
        int base=SetupPolicy.LEGACY;
        int next=1<<12;
        check(SetupPolicy.offer(false,-1,base,0)==base);
        check(SetupPolicy.offer(true,-1,base,0)==0);
        check(SetupPolicy.offer(true,-1,base|next,0)==next);
        check(SetupPolicy.offer(true,base,base|next,0)==next);
        check(SetupPolicy.offer(true,base,base|next,next)==0);
        check(SetupPolicy.offer(true,base|next,base|next,0)==0);
        check(SetupPolicy.offer(false,base,base,0)==0);
        check(SetupPolicy.offer(false,-1,base,base)==0);
        check(SetupPolicy.offer(false,-1,base,SetupPolicy.NAMES)==(base&~SetupPolicy.NAMES));
        check(SetupPolicy.steps(SetupPolicy.PLAY|SetupPolicy.LIST,0)==(SetupPolicy.FOLDER|SetupPolicy.ACCESS));
        check(SetupPolicy.steps(SetupPolicy.NAMES|SetupPolicy.LOG,SetupPolicy.NAMES)==SetupPolicy.LOG);
        check(SetupPolicy.steps(SetupPolicy.LIST,SetupPolicy.FOLDER|SetupPolicy.ACCESS)==0);
        check(SetupPolicy.steps(SetupPolicy.FOLDER,0)==SetupPolicy.FOLDER);
        check(SetupPolicy.steps(0,0)==0);
        System.out.println("PASS: clean install, migration, new item only, skip, grants and shared transition steps");
    }
}
