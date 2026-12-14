package io.github.hideh11.livelingo;

import android.content.Context;
import com.k2fsa.sherpa.onnx.*;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.common.model.DownloadConditions;
import com.google.mlkit.nl.languageid.*;
import com.google.mlkit.nl.translate.*;
import io.github.hideh11.livelingo.core.CaptionText;
import java.io.File;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/** Owned entirely by the inference thread, including close(). */
final class LocalEngine implements AutoCloseable {
    static final class Result {
        final String original,translation,language;final boolean corrected;
        Result(String o,String t,String l,boolean c){original=o;translation=t;language=l;corrected=c;}
    }
    private final OfflineRecognizer recognizer;
    private final LanguageIdentifier identifier=LanguageIdentification.getClient();
    private final LinkedHashMap<String,Translator> translators=new LinkedHashMap<>(4,0.75f,true);
    private final Prefs prefs;
    private float[] previousAudio;
    private String previousText="";
    LocalEngine(Context c,Prefs p){
        prefs=p;
        File d=ModelStore.dir(c,p.model());String model=p.model();
        OfflineWhisperModelConfig whisper=new OfflineWhisperModelConfig();
        whisper.setEncoder(new File(d,model+"-encoder.int8.onnx").getPath());
        whisper.setDecoder(new File(d,model+"-decoder.int8.onnx").getPath());
        whisper.setLanguage(p.language());whisper.setTask("transcribe");
        OfflineModelConfig models=new OfflineModelConfig();models.setWhisper(whisper);
        models.setTokens(new File(d,model+"-tokens.txt").getPath());
        models.setNumThreads(Math.min(4,Math.max(1,Runtime.getRuntime().availableProcessors()-1)));
        models.setProvider("cpu");models.setDebug(false);
        OfflineRecognizerConfig config=new OfflineRecognizerConfig();config.setModelConfig(models);
        recognizer=new OfflineRecognizer(null,config);
    }
    private OfflineRecognizerResult recognize(float[] samples){
        OfflineStream stream=recognizer.createStream();
        try{stream.acceptWaveform(samples,16000);recognizer.decode(stream);return recognizer.getResult(stream);}
        finally{stream.release();}
    }
    void resetContext(){previousAudio=null;previousText="";}
    Result process(float[] audio,boolean contiguous,Consumer<String> status)throws Exception{
        if(!contiguous)resetContext();
        OfflineRecognizerResult raw=recognize(audio);
        if(Thread.currentThread().isInterrupted())throw new InterruptedException();
        String text=CaptionText.clean(raw.getText());boolean corrected=false;
        // Retry a possibly cut sentence with the complete previous short speech segment.
        // Accept the retry only when its previous-text prefix can be aligned exactly.
        if(prefs.correction() && previousAudio!=null && previousAudio.length+audio.length<=16000*13 &&
                (contiguous || CaptionText.suspicious(text,audio.length/16000f))){
            status.accept("문맥을 함께 재인식하는 중…");
            float[] joined=Arrays.copyOf(previousAudio,previousAudio.length+audio.length);
            System.arraycopy(audio,0,joined,previousAudio.length,audio.length);
            OfflineRecognizerResult retry=recognize(joined);
            if(Thread.currentThread().isInterrupted())throw new InterruptedException();
            String tail=CaptionText.contextTail(previousText,retry.getText());
            if(tail!=null && !tail.trim().isEmpty() && !CaptionText.suspicious(tail,audio.length/16000f)){
                corrected=!text.equals(tail);text=tail;
            }
        }
        previousAudio=audio;previousText=text;
        if(text.trim().isEmpty() || CaptionText.suspicious(text,audio.length/16000f))return new Result("","", "",false);
        String fixed=prefs.correction()?CaptionText.glossary(text,prefs.glossary()):text;
        corrected|=!fixed.equals(text);text=fixed;
        String lang=prefs.language().isEmpty()?raw.getLang():prefs.language();
        lang=lang.replace("<|","").replace("|>","");
        if(lang.isEmpty() || TranslateLanguage.fromLanguageTag(lang)==null){
            lang=Tasks.await(identifier.identifyLanguage(text),5,TimeUnit.SECONDS);
        }
        String supported=TranslateLanguage.fromLanguageTag(lang);
        if(supported==null)return new Result(text,"번역을 지원하지 않거나 언어를 판별하지 못했습니다.",lang,corrected);
        if(supported.equals("ko"))return new Result(text,text,"ko",corrected);
        Translator translator=translators.get(supported);
        if(translator==null){
            translator=Translation.getClient(new TranslatorOptions.Builder().setSourceLanguage(supported).setTargetLanguage("ko").build());
            translators.put(supported,translator);
            if(translators.size()>3){String key=translators.keySet().iterator().next();translators.remove(key).close();}
        }
        status.accept("번역 모델 확인 · "+lang+" → 한국어 (없으면 다운로드)");
        DownloadConditions.Builder conditions=new DownloadConditions.Builder();
        if(prefs.wifiOnly())conditions.requireWifi();
        try{
            Tasks.await(translator.downloadModelIfNeeded(conditions.build()),90,TimeUnit.SECONDS);
            String translation=Tasks.await(translator.translate(text),20,TimeUnit.SECONDS);
            return new Result(text,translation,lang,corrected);
        }catch(InterruptedException e){throw e;}catch(Exception e){
            return new Result(text,"번역 모델을 준비하지 못했습니다. Wi-Fi 연결 후 모델 준비를 다시 실행해 주세요.",lang,corrected);
        }
    }
    @Override public void close(){recognizer.release();identifier.close();for(Translator t:translators.values())t.close();translators.clear();}
}
