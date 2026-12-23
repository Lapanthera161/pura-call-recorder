package local.pura;
public class LogicTest {
    static void check(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args) {
        // TEST: no names, invalid paths or partial hidden numbers in the filename
        check(Logic.number("+7 (123) 456-78-90").equals("+71234567890"));
        for(String bad:new String[]{"","..","../../p","a001","1**23","12","1+23","1234567890123456789012"})
            check(Logic.number(bad).equals("unknown"));
        check(Logic.number(null).equals("unknown"));
        check(Logic.clock(59).equals("00:59"));
        check(Logic.clock(3601).equals("01:00:01"));
        check(Logic.clock(0).equals("00:00"));
        check(!Logic.allowed(1000,1)&&!Logic.allowed(1001,7)&&Logic.allowed(1001,1));
        check(!Logic.inCall(0)&&Logic.inCall(2)&&!Logic.inCall(3));
        System.out.println("PASS: number, time, caller, call mode");
    }
}
