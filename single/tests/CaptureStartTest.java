package local.pura;
public class CaptureStartTest {
    static void expect(boolean v){if(!v)throw new AssertionError();}
    public static void main(String[] args){
        // TEST: UI follows the first encoded samples, even if speech begins 12 seconds later.
        byte[] pcm=new byte[2048];
        CaptureStart single=new CaptureStart(true),legacy=new CaptureStart(false);
        expect(!single.timer() && !single.hasSignal());
        for(int i=0;i<190;i++){
            single.accept(pcm,pcm.length);legacy.accept(pcm,pcm.length);
            expect(single.timer() && !legacy.timer());
            expect(!single.expired(i*64L) && !single.hasSignal());
        }
        expect(legacy.expired(12000));
        pcm[0]=(byte)0x80;pcm[1]=(byte)0xff;
        single.accept(pcm,2);legacy.accept(pcm,2);
        expect(single.hasSignal() && legacy.hasSignal() && legacy.timer());
        expect(!single.expired(20000) && !legacy.expired(20000));
        System.out.println("PASS: 12s leading silence, timer, late speech, silent discard, legacy cutoff");
    }
}
