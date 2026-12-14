package io.github.hideh11.livelingo.core;

import java.util.*;

/** Neural VAD decides speech; this class bounds latency independently of native VAD endpoints. */
public final class VoiceChunker {
    public static final class Segment {
        public final long start;
        public final float[] samples;
        Segment(long start,float[] samples){this.start=start;this.samples=samples;}
    }
    private final int maxSamples;
    private float[] buffer;
    private int length,voiced,silence,preSize;
    private long total,start;
    private boolean active;
    private final ArrayDeque<float[]> preroll=new ArrayDeque<>();
    public VoiceChunker(int seconds){maxSamples=seconds*16000;buffer=new float[maxSamples+4096];}
    public Segment accept(float[] frame,boolean speech){
        long before=total;total+=frame.length;
        if(!active){
            if(!speech){preroll.addLast(frame.clone());preSize+=frame.length;while(preSize>3072){preSize-=preroll.removeFirst().length;}return null;}
            active=true;start=before-preSize;length=0;voiced=0;silence=0;
            for(float[] f:preroll){System.arraycopy(f,0,buffer,length,f.length);length+=f.length;}preroll.clear();preSize=0;
        }
        if(length+frame.length>buffer.length)buffer=Arrays.copyOf(buffer,length+frame.length);
        System.arraycopy(frame,0,buffer,length,frame.length);length+=frame.length;
        if(speech){voiced+=frame.length;silence=0;}else silence+=frame.length;
        if(silence>=8800 || length>=maxSamples){
            Segment result=voiced>=4000?new Segment(start,Arrays.copyOf(buffer,length)):null;
            boolean continuing=silence<8800 && speech;
            active=continuing;length=voiced=silence=0;start=total;
            return result;
        }
        return null;
    }
    public void reset(){length=voiced=silence=preSize=0;total=start=0;active=false;preroll.clear();}
}
