package io.github.hideh11.livelingo;

import android.content.Context;
import com.k2fsa.sherpa.onnx.*;
import io.github.hideh11.livelingo.core.SpeakerTracker;
import java.util.*;

final class SpeakerEngine implements AutoCloseable {
    static class Turn{
        final float[] samples;final String label;final float start,end;final boolean overlap;
        Turn(float[] s,String l,float a,float b,boolean o){samples=s;label=l;start=a;end=b;overlap=o;}
    }
    private final OfflineSpeakerDiarization diarization;
    private final SpeakerEmbeddingExtractor extractor;
    private final SpeakerTracker tracker=new SpeakerTracker();
    SpeakerEngine(Context c){
        SpeakerEmbeddingExtractorConfig embedding=new SpeakerEmbeddingExtractorConfig("nemo_en_titanet_small.onnx",2,false,"cpu");
        OfflineSpeakerSegmentationPyannoteModelConfig pyannote=new OfflineSpeakerSegmentationPyannoteModelConfig();pyannote.setModel("speaker-segmentation.onnx");
        OfflineSpeakerSegmentationModelConfig segmentation=new OfflineSpeakerSegmentationModelConfig();segmentation.setPyannote(pyannote);segmentation.setNumThreads(2);
        FastClusteringConfig clustering=new FastClusteringConfig();clustering.setThreshold(0.65f);
        OfflineSpeakerDiarizationConfig config=new OfflineSpeakerDiarizationConfig();config.setSegmentation(segmentation);config.setEmbedding(embedding);config.setClustering(clustering);
        config.setMinDurationOn(0.25f);config.setMinDurationOff(0.25f);
        diarization=new OfflineSpeakerDiarization(c.getAssets(),config);
        extractor=new SpeakerEmbeddingExtractor(c.getAssets(),embedding);
    }
    List<Turn> split(float[] audio){
        OfflineSpeakerDiarizationSegment[] segments=diarization.process(audio);
        Arrays.sort(segments,Comparator.comparingDouble(OfflineSpeakerDiarizationSegment::getStart));
        List<Turn> turns=new ArrayList<>();
        for(int i=0;i<segments.length;i++){
            float start=segments[i].getStart(),end=segments[i].getEnd();int speaker=segments[i].getSpeaker();boolean overlap=false;
            while(i+1<segments.length){
                OfflineSpeakerDiarizationSegment next=segments[i+1];
                if(next.getStart()<end-0.04f){overlap|=speaker!=next.getSpeaker();end=Math.max(end,next.getEnd());i++;}
                else if(next.getSpeaker()==speaker && next.getStart()-end<0.25f){end=next.getEnd();i++;}
                else break;
            }
            int a=Math.max(0,(int)((start-0.08f)*16000)),b=Math.min(audio.length,(int)((end+0.08f)*16000));
            if(b-a<4000)continue;
            float[] samples=Arrays.copyOfRange(audio,a,b);
            String label="겹침 · 화자 구분 불확실";
            if(!overlap){
                OnlineStream stream=extractor.createStream();
                try{
                    stream.acceptWaveform(samples,16000);stream.inputFinished();
                    label=extractor.isReady(stream)?tracker.label(extractor.compute(stream),samples.length/16000f):"화자 미확정";
                }finally{stream.release();}
            }
            turns.add(new Turn(samples,label,a/16000f,b/16000f,overlap));
        }
        // An empty segmentation is non-speech. Do not feed it to ASR as a fallback.
        return turns;
    }
    @Override public void close(){extractor.release();diarization.release();}
}
