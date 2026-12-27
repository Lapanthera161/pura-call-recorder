package local.pura;
// TEST: the same number on two successive calls has independent SIM labels.
// No fallback to the preferred SIM, caller, contact, or previous recording.
public class PhonePolicyTest {
    private static void ok(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args){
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
        System.out.println("PASS: dual SIM, summary flag, empty call screen and scoped back");
    }
}
