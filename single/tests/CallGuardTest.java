package local.pura;

// TEST: monotonic synthetic times from the two interrupted recordings, no real calls.
public final class CallGuardTest {
    static void check(boolean value,String what){if(!value)throw new AssertionError(what);}
    static CallGuard started(boolean indicated){
        CallGuard g=new CallGuard(0);
        g.sample(50,13);
        g.pulse(200,indicated);
        return g;
    }
    static void expect(CallGuard g,String reason,long duration){
        CallGuard.Event event=g.take();
        check(event!=null&&reason.equals(event.reason)&&event.gap==duration,reason);
        check(g.take()==null,"duplicate event");
    }
    public static void main(String[] args){
        for(long gap:new long[]{61879,1213315}){
            CallGuard g=started(true);
            for(long t=400;t<gap+200;t+=400){
                g.sample(t,13);
                check(g.keep(t,true,true),"lost active SIM at "+t);
            }
            g.pulse(gap+200,true);
            expect(g,"guard-kept",gap);
            check(g.keep(gap+201,true,true),"did not resume");
            g.sample(gap+400,13);
            check(!g.keep(gap+3300,true,true),"old sample reused");
            expect(g,"guard-stale",3100);
        }
        CallGuard manual=started(true);
        manual.sample(3100,13);
        check(manual.keep(3200,true,true),"independent before stop");
        manual.stop(3300);
        manual.pulse(3400,true);
        check(!manual.keep(3500,true,true),"manual stop lost");
        expect(manual,"guard-kept",3100);
        CallGuard unarmed=started(false);
        unarmed.sample(3100,13);
        check(!unarmed.keep(3200,true,true),"indicator never acknowledged");
        expect(unarmed,"guard-indicator",3000);
        CallGuard late=new CallGuard(0);
        late.pulse(200,true);
        late.sample(3100,13);
        check(!late.keep(3200,true,true),"late first SIM attached to wrong call");
        expect(late,"guard-unbound",3000);
        CallGuard dead=started(true);
        check(!dead.keep(400,false,true),"client died");
        check(dead.lostClient(410).at==400,"original death time lost");
        expect(dead,"guard-client",200);
        check(manual.lostClient(3600)==null,"normal stop mislabeled as app death");
        check(!started(true).keep(400,true,false),"dialer died");
        int[] states={CallGuard.NO_AUDIO,CallGuard.IDLE,CallGuard.MULTIPLE,CallGuard.ERROR,CallGuard.DENIED,14};
        String[] reasons={"guard-audio","guard-idle","guard-multiple","guard-error","guard-denied","guard-switch"};
        for(int i=0;i<states.length;i++){
            CallGuard g=started(true);
            for(long t=400;t<=4000;t+=400){g.sample(t,13);check(g.keep(t,true,true),"active");}
            g.sample(4400,states[i]);
            check(!g.keep(4400,true,true),"missed "+reasons[i]);
            g.pulse(4500,true);
            check(!g.keep(4600,true,true),"late pulse resurrected call");
            expect(g,reasons[i],4200);
        }
        CallGuard stalled=started(true);
        stalled.sample(3000,13);
        check(!stalled.keep(5300,true,true),"blocked probe");
        CallGuard deny=started(true);
        for(long t=400;t<20000;t+=200){
            deny.sample(t,CallGuard.DENIED);
            deny.pulse(t,true);
            check(deny.keep(t,true,true),"unavailable optional SIM broke normal recording");
        }
        System.out.println("PASS: 61879/1213315 ms, resume, indicator, death, SIM change, hangup and stale probes");
    }
}
