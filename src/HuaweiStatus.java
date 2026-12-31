package local.pura;

import java.lang.reflect.InvocationTargetException;

// FIX: -1 is unknown. ABSENT requires a separate row lookup and explicit consent.
final class HuaweiStatus {
    static final int ABSENT=-2;
    enum Result {
        UPDATED, UNCHANGED, EXTERNAL, OFFLINE, IN_CALL, UNSUPPORTED, BAD_REPLY,
        NO_VALUE, INVALID, READ_DENIED, READ_ERROR, WRITE_DENIED, WRITE_ERROR,
        VERIFY_DENIED, VERIFY_ERROR, VERIFY_NO_VALUE, VERIFY_INVALID, MISMATCH,
        MISSING, CREATED, REMOVED, ALREADY_ABSENT
    }
    interface Access {
        String request(String value) throws Exception;
        default boolean absent() throws Exception {return false;}
        default void remove() throws Exception {throw new UnsupportedOperationException();}
    }
    final Result result;
    final int before,after;
    HuaweiStatus(Result result,int before,int after){
        this.result=result;
        this.before=PhonePolicy.bit(before)||before==ABSENT?before:-1;
        this.after=PhonePolicy.bit(after)||after==ABSENT?after:-1;
    }
    static HuaweiStatus failure(Result result){return new HuaweiStatus(result,-1,-1);}
    boolean success(){return result==Result.UPDATED||result==Result.UNCHANGED||
        result==Result.CREATED||result==Result.REMOVED||result==Result.ALREADY_ABSENT;}
    static boolean allowed(int expected,int desired){
        return PhonePolicy.bit(desired)?(expected==ABSENT||expected==-1||PhonePolicy.bit(expected)):
            desired==ABSENT&&PhonePolicy.bit(expected);
    }
    // FIX: only accept a verified transition as success. A malformed reply cannot change consent.
    static HuaweiStatus reply(String name,int before,int after,int desired){
        return reply(name,before,after,-1,desired);
    }
    static HuaweiStatus reply(String name,int before,int after,int expected,int desired){
        if(!allowed(expected,desired))return failure(Result.BAD_REPLY);
        Result result;
        try{result=Result.valueOf(name);}
        catch(IllegalArgumentException|NullPointerException invalid){return failure(Result.BAD_REPLY);}
        HuaweiStatus status=new HuaweiStatus(result,before,after);
        if(result==Result.MISSING)return expected==-1&&before==ABSENT&&after==-1?status:failure(Result.BAD_REPLY);
        if(result==Result.CREATED)return expected==ABSENT&&before==ABSENT&&after==desired?status:failure(Result.BAD_REPLY);
        if(result==Result.REMOVED||result==Result.ALREADY_ABSENT)
            return desired==ABSENT&&after==ABSENT&&before==(result==Result.REMOVED?expected:ABSENT)?status:failure(Result.BAD_REPLY);
        if(status.success()&&(expected==ABSENT||(expected!=-1&&expected!=before)
            ||!PhonePolicy.bit(before)||!PhonePolicy.bit(after)||after!=desired
            ||(result==Result.UNCHANGED)!=(before==after)))return failure(Result.BAD_REPLY);
        if(result==Result.EXTERNAL&&!PhonePolicy.bit(before))return failure(Result.BAD_REPLY);
        return status;
    }
    private static boolean denied(Throwable error){
        while(error instanceof InvocationTargetException)error=error.getCause();
        return error instanceof SecurityException||error instanceof IllegalAccessException;
    }
    private static int parse(String value){
        return "0".equals(value)?0:"1".equals(value)?1:-1;
    }
    static HuaweiStatus update(Access access,int expected,int desired){
        if(!allowed(expected,desired))return failure(Result.UNSUPPORTED);
        String value;
        int before;
        try{
            value=access.request(null);
            if(value==null){
                if((PhonePolicy.bit(expected)&&desired!=ABSENT)||!access.absent())return failure(Result.NO_VALUE);
                if(desired==ABSENT)return new HuaweiStatus(Result.ALREADY_ABSENT,ABSENT,ABSENT);
                if(expected!=ABSENT)return new HuaweiStatus(Result.MISSING,ABSENT,-1);
                before=ABSENT;
            }else{
                before=parse(value);
                if(!PhonePolicy.bit(before))return failure(Result.INVALID);
                if(expected!= -1&&expected!=before)return new HuaweiStatus(Result.EXTERNAL,before,-1);
            }
        }
        catch(Exception|LinkageError e){return failure(denied(e)?Result.READ_DENIED:Result.READ_ERROR);}
        if(before!=desired){
            try{
                if(desired==ABSENT)access.remove();
                else access.request(Integer.toString(desired));
            }
            catch(Exception|LinkageError e){
                return new HuaweiStatus(denied(e)?Result.WRITE_DENIED:Result.WRITE_ERROR,before,-1);
            }
        }
        try{
            value=access.request(null);
            if(desired==ABSENT&&value==null&&access.absent())
                return new HuaweiStatus(Result.REMOVED,before,ABSENT);
        }
        catch(Exception|LinkageError e){
            return new HuaweiStatus(denied(e)?Result.VERIFY_DENIED:Result.VERIFY_ERROR,before,-1);
        }
        if(value==null)return new HuaweiStatus(Result.VERIFY_NO_VALUE,before,-1);
        int after=parse(value);
        if(!PhonePolicy.bit(after))return new HuaweiStatus(Result.VERIFY_INVALID,before,-1);
        Result result=after!=desired?Result.MISMATCH:before==ABSENT?Result.CREATED:
            before==desired?Result.UNCHANGED:Result.UPDATED;
        return new HuaweiStatus(result,before,after);
    }
}
