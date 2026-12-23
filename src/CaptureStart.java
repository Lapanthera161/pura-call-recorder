package local.pura;

// FIX: a live stream can begin with silence. Signal gates retention, not the standalone timer.
final class CaptureStart {
    private final boolean allowQuietStart;
    private boolean signal, received;
    CaptureStart(boolean allowQuietStart){this.allowQuietStart=allowQuietStart;}
    void accept(byte[] pcm,int size){
        if(size<2)return;
        received=true;
        if(signal)return;
        for(int i=1;i<size;i+=2){
            int sample=(pcm[i]<<8)|(pcm[i-1]&255);
            if(Math.abs(sample)>12){signal=true;return;}
        }
    }
    boolean timer(){return signal || (allowQuietStart && received);}
    boolean hasSignal(){return signal;}
    boolean expired(long elapsedMs){return !allowQuietStart && !signal && elapsedMs>8000;}
}
