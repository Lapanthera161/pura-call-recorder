package local.pura;
// TEST: the same number on two successive calls has independent SIM labels.
// No fallback to the preferred SIM, caller, contact, or previous recording.
public class PhonePolicyTest {
    private static void ok(boolean b){if(!b)throw new AssertionError();}
    // TEST: provider replies are simulated. No Android settings or personal data are needed.
    private static void sync(){
        int[] writes={0};
        HuaweiStatus.Access absent=v->{if(v!=null)writes[0]++;return null;};
        ok(HuaweiStatus.update(absent,-1,1).result==HuaweiStatus.Result.NO_VALUE);
        ok(HuaweiStatus.update(v->"2",-1,1).result==HuaweiStatus.Result.INVALID);
        ok(HuaweiStatus.update(v->{throw new java.io.IOException();},-1,1).result==HuaweiStatus.Result.READ_ERROR);
        ok(HuaweiStatus.update(v->{throw new java.lang.reflect.InvocationTargetException(
            new SecurityException("private"));},-1,1).result==HuaweiStatus.Result.READ_DENIED);
        HuaweiStatus.Access zero=v->{if(v!=null)writes[0]++;return "0";};
        ok(HuaweiStatus.update(zero,1,1).result==HuaweiStatus.Result.EXTERNAL);
        ok(HuaweiStatus.update(zero,0,0).result==HuaweiStatus.Result.UNCHANGED);
        ok(writes[0]==0);
        HuaweiStatus stuck=HuaweiStatus.update(zero,-1,1);
        ok(writes[0]==1&&stuck.result==HuaweiStatus.Result.MISMATCH&&stuck.before==0&&stuck.after==0);
        ok(HuaweiStatus.update(v->{if(v!=null)throw new SecurityException();return "0";},-1,1).result==HuaweiStatus.Result.WRITE_DENIED);
        ok(HuaweiStatus.update(v->{if(v!=null)throw new java.io.IOException();return "0";},-1,1).result==HuaweiStatus.Result.WRITE_ERROR);
        int[] reads={0};
        ok(HuaweiStatus.update(v->{if(v==null&&++reads[0]>1)throw new SecurityException();return "0";},-1,1).result==HuaweiStatus.Result.VERIFY_DENIED);
        reads[0]=0;
        ok(HuaweiStatus.update(v->v==null&&++reads[0]>1?null:"0",-1,1).result==HuaweiStatus.Result.VERIFY_NO_VALUE);
        reads[0]=0;
        ok(HuaweiStatus.update(v->v==null&&++reads[0]>1?"unexpected":"0",-1,1).result==HuaweiStatus.Result.VERIFY_INVALID);
        reads[0]=0;
        ok(HuaweiStatus.update(v->{if(v==null&&++reads[0]>1)throw new java.io.IOException();return "0";},-1,1).result==HuaweiStatus.Result.VERIFY_ERROR);
        ok(HuaweiStatus.reply("UNKNOWN",0,1,1).result==HuaweiStatus.Result.BAD_REPLY);
        ok(HuaweiStatus.reply("UPDATED",0,0,1).result==HuaweiStatus.Result.BAD_REPLY);
        ok(HuaweiStatus.reply("UNCHANGED",1,1,1).success());
        ok(!HuaweiStatus.reply("UPDATED",0,2,1).success());
        ok(HuaweiStatus.reply(null,0,1,1).result==HuaweiStatus.Result.BAD_REPLY);
        ok(HuaweiStatus.update(zero,-1,2).result==HuaweiStatus.Result.UNSUPPORTED);
        ok(HuaweiStatus.update(zero,2,1).result==HuaweiStatus.Result.UNSUPPORTED);
        ok(writes[0]==1);
        String[] store={"0"};
        HuaweiStatus.Access good=v->{if(v!=null)store[0]=v;return store[0];};
        HuaweiStatus changed=HuaweiStatus.update(good,-1,1);
        ok(changed.success()&&changed.before==0&&changed.after==1);
        ok(HuaweiStatus.update(good,1,changed.before).success()&&"0".equals(store[0]));
    }
    // TEST: null is not consent. Only an explicit second action may create an absent row.
    private static void missingSetting(){
        class Fake implements HuaweiStatus.Access {
            String value;
            boolean row,deny,ignoreDelete;
            int puts,deletes,checks;
            public boolean absent(){checks++;if(deny)throw new SecurityException();return !row;}
            public String request(String v){
                if(v!=null){puts++;row=true;value=v;}
                return value;
            }
            public void remove(){deletes++;if(!ignoreDelete){row=false;value=null;}}
        }
        Fake a=new Fake();
        int missing=-2;
        ok(HuaweiStatus.update(a,-1,1).result.name().equals("MISSING")&&a.puts==0);
        ok(HuaweiStatus.update(a,1,1).result==HuaweiStatus.Result.NO_VALUE&&a.puts==0);
        a.row=true;
        ok(HuaweiStatus.update(a,missing,1).result==HuaweiStatus.Result.NO_VALUE&&a.puts==0);
        a.row=false;a.deny=true;
        ok(HuaweiStatus.update(a,missing,1).result==HuaweiStatus.Result.READ_DENIED&&a.puts==0);
        a.deny=false;a.value="0";a.row=true;
        ok(HuaweiStatus.update(a,missing,1).result==HuaweiStatus.Result.EXTERNAL&&a.puts==0);
        a.value="";ok(!HuaweiStatus.update(a,missing,1).success()&&a.puts==0);
        a.value=null;a.row=false;
        HuaweiStatus made=HuaweiStatus.update(a,missing,1);
        ok(made.success()&&made.before==missing&&made.after==1&&a.puts==1&&"1".equals(a.value));
        ok(HuaweiStatus.update(a,1,0).success()&&a.puts==2);
        ok(HuaweiStatus.update(a,1,missing).result==HuaweiStatus.Result.EXTERNAL&&a.deletes==0);
        ok(!HuaweiStatus.update(a,-1,missing).success()&&!HuaweiStatus.update(a,missing,missing).success());
        a.ignoreDelete=true;
        ok(!HuaweiStatus.update(a,0,missing).success()&&a.deletes==1);
        a.ignoreDelete=false;
        HuaweiStatus gone=HuaweiStatus.update(a,0,missing);
        ok(gone.success()&&gone.after==missing&&!a.row&&a.deletes==2);
        ok(HuaweiStatus.update(a,0,missing).success()&&a.deletes==2);
        ok(HuaweiStatus.update(a,missing,0).success()&&"0".equals(a.value));
        ok(HuaweiStatus.reply("CREATED",missing,1,missing,1).success());
        ok(!HuaweiStatus.reply("CREATED",missing,1,-1,1).success());
        ok(!HuaweiStatus.reply("UPDATED",0,1,missing,1).success());
        ok(!HuaweiStatus.reply("CREATED",-1,1,missing,1).success());
        ok(!HuaweiStatus.reply("REMOVED",0,missing,1,missing).success());
        ok(HuaweiStatus.reply("REMOVED",1,missing,1,missing).success());
        ok(!HuaweiStatus.reply("REMOVED",1,missing,1,0).success());
        ok(!HuaweiStatus.reply("MISSING",missing,-1,1,1).result.name().equals("MISSING"));
        ok(!HuaweiStatus.reply("ALREADY_ABSENT",missing,missing,-1,0).success());
        Fake dropped=new Fake(){public String request(String v){return null;}};
        ok(HuaweiStatus.update(dropped,missing,1).result==HuaweiStatus.Result.VERIFY_NO_VALUE);
        Fake locked=new Fake(){public String request(String v){if(v!=null)throw new SecurityException();return null;}};
        ok(HuaweiStatus.update(locked,missing,1).result==HuaweiStatus.Result.WRITE_DENIED);
        Fake wrong=new Fake(){public String request(String v){return v!=null||puts++==0?null:"0";}};
        ok(HuaweiStatus.update(wrong,missing,1).result==HuaweiStatus.Result.MISMATCH);
        System.out.println("PASS: missing vs null, explicit create, external change, verified restore");
    }
    public static void main(String[] args){
        sync();
        missingSetting();
        ok(PhonePolicy.line(new int[]{0,1},new int[]{2,0})==1);
        ok(PhonePolicy.line(new int[]{0,1},new int[]{0,2})==2);
        ok(PhonePolicy.line(new int[]{1},new int[]{2})==2);
        for(int[] states:new int[][]{{2,2},{1,2},{0,0},{0,1},{2,-1},{}})ok(PhonePolicy.line(new int[]{0,1},states)==0);
        ok(PhonePolicy.line(new int[]{1,1},new int[]{2,0})==0);
        ok(PhonePolicy.line(new int[]{-1},new int[]{2})==0);
        ok(PhonePolicy.label(2).equals("SIM 2")&&PhonePolicy.label(0).isEmpty());
        // TEST: opt-in and restore, refuse unexpected system flags and external edits.
        ok(PhonePolicy.desired(false,false,true)==-1);
        ok(PhonePolicy.desired(true,false,true)==1);
        ok(PhonePolicy.desired(true,true,true)==0);
        ok(PhonePolicy.desired(true,false,false)==0);
        ok(PhonePolicy.updateAllowed(0,-1,1));
        ok(PhonePolicy.updateAllowed(1,1,0));
        ok(!PhonePolicy.updateAllowed(0,1,1));
        ok(!PhonePolicy.updateAllowed(-1,-1,1));
        ok(!PhonePolicy.updateAllowed(1,-1,2));
        // TEST: only an empty call-list screen, never a regular folder or populated list.
        // TEST: a zero-height cloud card in a Huawei list is not a recording.
        ok(PhonePolicy.empty(false,1,1,0));
        ok(PhonePolicy.empty(false,0,1,0));
        ok(!PhonePolicy.empty(false,1,1,1));
        ok(!PhonePolicy.empty(true,0,0,0));
        ok(!PhonePolicy.empty(false,2,2,0));
        ok(PhonePolicy.offer(true,true,true,true,false));
        for(int bit=0;bit<5;bit++)ok(!PhonePolicy.offer(bit!=0,bit!=1,bit!=2,bit!=3,bit==4));
        // TEST: close only the exact empty recorder window the user tapped once.
        ok(PhonePolicy.close(true,false,false,47,47,1));
        ok(!PhonePolicy.close(false,false,false,47,47,1));
        ok(!PhonePolicy.close(true,true,false,47,47,1));
        ok(!PhonePolicy.close(true,false,true,47,47,1));
        ok(!PhonePolicy.close(true,false,false,47,48,1));
        ok(!PhonePolicy.close(true,false,false,-1,-1,1));
        ok(!PhonePolicy.close(true,false,false,47,47,0));
        ok(!PhonePolicy.close(true,false,false,47,47,2));
        System.out.println("PASS: dual SIM, Huawei read/write/verify failures, restore, empty call screen and scoped back");
    }
}
