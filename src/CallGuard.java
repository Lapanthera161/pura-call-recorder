package local.pura;

// FIX: one recording only. All times are elapsedRealtime, including the START of a probe.
// The subscription is an in-memory anchor, never part of a diagnostic or a file name.
final class CallGuard {
    static final int NO_AUDIO=-1, IDLE=-2, MULTIPLE=-3, ERROR=-4, DENIED=-5;
    static final long LIMIT=3000, FRESH=1200;
    private long last, checked=-1;
    private int original=-1, state=ERROR;
    private boolean indicated, independent, ended;
    private Event event;
    static final class Event {
        final String reason;
        final long gap, at;
        Event(String reason,long gap,long at){this.reason=reason;this.gap=gap;this.at=at;}
    }
    CallGuard(long start){last=start;}
    synchronized void sample(long started,int result){
        if(ended||started<checked)return;
        if(independent&&started-checked>=FRESH){finish("guard-stale",started);return;}
        checked=started;
        state=result;
        // Never learn a new identity while the app is silent.
        if(original<0&&result>=0&&started-last<FRESH)original=result;
        if(original>=0){
            if(result==NO_AUDIO)finish("guard-audio",started);
            else if(result==IDLE)finish("guard-idle",started);
            else if(result>=0&&result!=original)finish("guard-switch",started);
        }
        if(independent&&!ended&&result<0)finish(failure(),started);
    }
    private String failure(){
        switch(state){
            case NO_AUDIO:return "guard-audio";
            case IDLE:return "guard-idle";
            case MULTIPLE:return "guard-multiple";
            case DENIED:return "guard-denied";
            case ERROR:return "guard-error";
            default:return "guard-unbound";
        }
    }
    synchronized boolean keep(long now,boolean client,boolean dialer){
        if(ended)return false;
        if(!client)return finish("guard-client",now);
        if(!dialer)return finish("guard-dialer",now);
        if(now-last<LIMIT)return true;
        if(!indicated)return finish("guard-indicator",now);
        if(checked<0||now-checked>=FRESH)return finish("guard-stale",now);
        if(original<0||state!=original)return finish(failure(),now);
        independent=true;
        return true;
    }
    synchronized void pulse(long now,boolean indicator){
        if(!keep(now,true,true))return;
        if(independent)event=new Event("guard-kept",now-last,now);
        last=now;indicated|=indicator;independent=false;
    }
    // FIX: a deliberate stop never depends on the modem or another response from the app.
    synchronized void stop(long now){
        if(!ended&&independent)event=new Event("guard-kept",now-last,now);
        ended=true;
    }
    synchronized Event lostClient(long now){
        if(!ended)finish("guard-client",now);
        return event!=null&&"guard-client".equals(event.reason)?event:null;
    }
    private boolean finish(String reason,long now){
        if(!ended)event=new Event(reason,Math.max(1,now-last),now);
        ended=true;
        return false;
    }
    synchronized Event take(){Event value=event;event=null;return value;}
}
