package local.pura;

import java.lang.reflect.InvocationTargetException;

// FIX: a single attempt on the existing Huawei setting. Never retain raw provider data.
final class HuaweiStatus {
    enum Result {
        UPDATED, UNCHANGED, EXTERNAL, OFFLINE, IN_CALL, UNSUPPORTED, BAD_REPLY,
        NO_VALUE, INVALID, READ_DENIED, READ_ERROR, WRITE_DENIED, WRITE_ERROR,
        VERIFY_DENIED, VERIFY_ERROR, VERIFY_NO_VALUE, VERIFY_INVALID, MISMATCH
    }
    interface Access {String request(String value) throws Exception;}
    final Result result;
    final int before,after;
    HuaweiStatus(Result result,int before,int after){
        this.result=result;
        this.before=PhonePolicy.bit(before)?before:-1;
        this.after=PhonePolicy.bit(after)?after:-1;
    }
    static HuaweiStatus failure(Result result){return new HuaweiStatus(result,-1,-1);}
    boolean success(){return result==Result.UPDATED||result==Result.UNCHANGED;}
    // FIX: only accept a verified transition as success. A malformed reply cannot change consent.
    static HuaweiStatus reply(String name,int before,int after,int desired){
        Result result;
        try{result=Result.valueOf(name);}
        catch(IllegalArgumentException|NullPointerException invalid){return failure(Result.BAD_REPLY);}
        HuaweiStatus status=new HuaweiStatus(result,before,after);
        if(status.success()&&(!PhonePolicy.bit(before)||!PhonePolicy.bit(after)||after!=desired
            ||(result==Result.UNCHANGED)!=(before==after)))return failure(Result.BAD_REPLY);
        if(result==Result.EXTERNAL&&!PhonePolicy.bit(before))return failure(Result.BAD_REPLY);
        return status;
    }
    private static boolean denied(Throwable error){
        while(error instanceof InvocationTargetException)error=error.getCause();
        return error instanceof SecurityException||error instanceof IllegalAccessException;
    }
    private static int parse(String value){
        try{return Integer.parseInt(value);}catch(NumberFormatException unexpected){return -1;}
    }
    static HuaweiStatus update(Access access,int expected,int desired){
        if(!PhonePolicy.bit(desired)||expected< -1||expected>1)return failure(Result.UNSUPPORTED);
        String value;
        try{value=access.request(null);}
        catch(Exception|LinkageError e){return failure(denied(e)?Result.READ_DENIED:Result.READ_ERROR);}
        if(value==null)return failure(Result.NO_VALUE);
        int before=parse(value);
        if(!PhonePolicy.bit(before))return failure(Result.INVALID);
        if(!PhonePolicy.updateAllowed(before,expected,desired))return new HuaweiStatus(Result.EXTERNAL,before,-1);
        if(before!=desired){
            try{access.request(Integer.toString(desired));}
            catch(Exception|LinkageError e){
                return new HuaweiStatus(denied(e)?Result.WRITE_DENIED:Result.WRITE_ERROR,before,-1);
            }
        }
        try{value=access.request(null);}
        catch(Exception|LinkageError e){
            return new HuaweiStatus(denied(e)?Result.VERIFY_DENIED:Result.VERIFY_ERROR,before,-1);
        }
        if(value==null)return new HuaweiStatus(Result.VERIFY_NO_VALUE,before,-1);
        int after=parse(value);
        if(!PhonePolicy.bit(after))return new HuaweiStatus(Result.VERIFY_INVALID,before,-1);
        Result result=after!=desired?Result.MISMATCH:before==desired?Result.UNCHANGED:Result.UPDATED;
        return new HuaweiStatus(result,before,after);
    }
}
