package io.github.hideh11.livelingo;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.content.res.Configuration;
import android.media.*;
import android.media.projection.*;
import android.os.*;
import android.os.Process;
import com.k2fsa.sherpa.onnx.*;
import io.github.hideh11.livelingo.core.LatestQueue;
import io.github.hideh11.livelingo.core.VoiceChunker;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

public final class CaptionService extends Service {
    static final String START="start",STOP="stop",PAUSE="pause",STYLE="style";
    private final Handler main=new Handler(Looper.getMainLooper());
    private final LatestQueue<Chunk> queue=new LatestQueue<>(2);
    private final AtomicInteger generation=new AtomicInteger();
    private volatile boolean running,paused,inferenceAlive;
    private volatile AudioRecord record;
    private Thread inferenceThread;
    private MediaProjection projection;
    private CaptionOverlay overlay;
    private Prefs prefs;
    private static class Chunk{
        final float[] audio;final long startMs,endMs;final int epoch;
        Chunk(float[] a,long start,long end,int e){audio=a;startMs=start;endMs=end;epoch=e;}
    }
    @Override public IBinder onBind(Intent i){return null;}
    @Override public int onStartCommand(Intent intent,int flags,int id){
        if(intent==null){stopSelf();return START_NOT_STICKY;}
        String action=intent.getAction();
        if(STOP.equals(action)){SessionState.status="종료됨";stopSelf();return START_NOT_STICKY;}
        if(PAUSE.equals(action)){togglePause();return START_NOT_STICKY;}
        if(STYLE.equals(action)){if(overlay!=null)overlay.refreshStyle();return START_NOT_STICKY;}
        if(running)return START_NOT_STICKY;
        try{
            prefs=new Prefs(this);
            NotificationManager nm=getSystemService(NotificationManager.class);
            nm.createNotificationChannel(new NotificationChannel("caption","실시간 번역",NotificationManager.IMPORTANCE_LOW));
            startForeground(1,notification(),ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
            if(SessionState.stopping)throw new IllegalStateException("이전 세션을 정리하는 중입니다. 잠시 후 다시 시작해 주세요.");
            if(!ModelStore.ready(this,prefs.model()))throw new IllegalStateException("음성인식 모델을 먼저 준비해 주세요.");
            Intent consent=intent.getParcelableExtra("consent");
            if(consent==null)throw new IllegalStateException("오디오 캡처 승인이 필요합니다.");
            projection=getSystemService(MediaProjectionManager.class).getMediaProjection(Activity.RESULT_OK,consent);
            projection.registerCallback(new MediaProjection.Callback(){@Override public void onStop(){
                if(running){SessionState.status="오디오 공유가 종료되었습니다.";stopSelf();}
            }},main);
            running=true;SessionState.active=true;SessionState.paused=false;SessionState.clear();
            overlay=new CaptionOverlay(this,this::togglePause,()->{SessionState.status="종료됨";stopSelf();});
            SessionState.status="기기 내 모델 불러오는 중…";
            inferenceAlive=true;
            inferenceThread=new Thread(this::infer,"caption-inference");inferenceThread.start();
            main.post(tick);
        }catch(Exception|LinkageError e){SessionState.status="시작 실패 · "+ModelStore.friendly(e);stopSelf();}
        return START_NOT_STICKY;
    }
    private final Runnable tick=new Runnable(){@Override public void run(){if(!running)return;if(overlay!=null)overlay.render();main.postDelayed(this,500);}};
    private void togglePause(){
        if(!running)return;
        paused=!paused;SessionState.paused=paused;generation.incrementAndGet();queue.clear();
        SessionState.status=paused?"일시정지 · 새 음성 입력 제외":"음성 대기 중";
        SessionState.subtitle=paused?"번역이 일시정지되었습니다.":"음성을 기다리는 중…";SessionState.source="";
        if(overlay!=null)overlay.render();
    }
    private void update(String s,int epoch){if(running&&!paused&&generation.get()==epoch)SessionState.status=s;}
    private void capture(){
        Vad vad=null;AudioRecord audioRecord=null;
        try{
            Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO);
            SileroVadModelConfig silero=new SileroVadModelConfig();silero.setModel("silero_vad.onnx");
            silero.setThreshold(prefs.p.getBoolean("strong_filter",false)?0.72f:0.55f);
            silero.setMinSpeechDuration(0.25f);silero.setMinSilenceDuration(0.55f);silero.setMaxSpeechDuration(prefs.chunkSeconds());
            VadModelConfig vc=new VadModelConfig();vc.setSileroVadModelConfig(silero);vad=new Vad(getAssets(),vc);
            AudioPlaybackCaptureConfiguration config=new AudioPlaybackCaptureConfiguration.Builder(projection)
                .addMatchingUsage(AudioAttributes.USAGE_MEDIA).addMatchingUsage(AudioAttributes.USAGE_GAME).addMatchingUsage(AudioAttributes.USAGE_UNKNOWN).build();
            AudioFormat format=new AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(16000).setChannelMask(AudioFormat.CHANNEL_IN_MONO).build();
            int min=AudioRecord.getMinBufferSize(16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
            if(min<=0)throw new IllegalStateException("16kHz 내부 오디오 캡처를 지원하지 않는 기기입니다.");
            if(checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=android.content.pm.PackageManager.PERMISSION_GRANTED)
                throw new SecurityException("오디오 권한이 취소되었습니다. 앱에서 다시 허용해 주세요.");
            audioRecord=new AudioRecord.Builder().setAudioFormat(format).setAudioPlaybackCaptureConfig(config).setBufferSizeInBytes(Math.max(min*4,32000)).build();
            record=audioRecord;if(!running)return;
            audioRecord.startRecording();
            if(audioRecord.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING)throw new IllegalStateException("오디오 캡처를 시작하지 못했습니다.");
            VoiceChunker chunker=new VoiceChunker(prefs.chunkSeconds());
            short[] input=new short[512];int filled=0,epoch=generation.get();long base=SystemClock.elapsedRealtime(),lastSignal=base,lastSpeech=base,lastStatus=0;
            while(running){
                int n=audioRecord.read(input,filled,input.length-filled,AudioRecord.READ_BLOCKING);
                if(n<0){if(running)throw new IllegalStateException("오디오 입력 오류 "+n);break;}
                if(n==0)continue;
                filled+=n;if(filled<input.length)continue;n=filled;filled=0;
                if(epoch!=generation.get()){epoch=generation.get();vad.reset();chunker.reset();base=SystemClock.elapsedRealtime();}
                if(paused)continue;
                float[] samples=new float[n];double energy=0;
                for(int i=0;i<n;i++){samples[i]=input[i]/32768f;energy+=samples[i]*samples[i];}
                float rms=(float)Math.sqrt(energy/n);SessionState.level=Math.min(1,rms*12);
                long now=SystemClock.elapsedRealtime();if(rms>0.001f)lastSignal=now;
                boolean speech=vad.compute(samples)>=silero.getThreshold();if(speech)lastSpeech=now;
                VoiceChunker.Segment seg=chunker.accept(samples,speech);
                if(seg!=null){
                    long start=base+seg.start*1000L/16000,end=start+seg.samples.length*1000L/16000;
                    if(queue.offer(new Chunk(seg.samples,start,end,epoch)))SessionState.skipped++;
                }
                if(now-lastStatus>2500){
                    lastStatus=now;
                    if(now-lastSignal>12000)update("오디오 신호 없음 · 재생·볼륨·앱의 캡처 허용 여부를 확인하세요.",epoch);
                    else if(now-lastSpeech>2500 && rms>0.002f)update("비음성 소리 감지 · 효과음/배경음 추정, 자막 제외",epoch);
                }
            }
        }catch(Exception|LinkageError e){if(running)fail("오디오 캡처 오류 · "+ModelStore.friendly(e));}
        finally{
            record=null;
            if(audioRecord!=null){try{audioRecord.stop();}catch(Exception ignored){}audioRecord.release();}
            if(vad!=null)vad.release();
        }
    }
    private void infer(){
        try(LocalEngine engine=new LocalEngine(this,prefs);SpeakerEngine speakers=prefs.p.getBoolean("speakers",true)?new SpeakerEngine(this):null){
            if(!running)return;
            new Thread(this::capture,"caption-capture").start();
            long previousEnd=-1;int previousEpoch=-1;String previousSpeaker="";
            while(running){
                Chunk chunk=queue.take();if(chunk==null)break;
                if(paused||chunk.epoch!=generation.get())continue;
                if(SystemClock.elapsedRealtime()-chunk.endMs>20000){SessionState.skipped++;engine.resetContext();continue;}
                update("음성 인식 중…",chunk.epoch);
                List<SpeakerEngine.Turn> turns=speakers==null?Collections.singletonList(new SpeakerEngine.Turn(chunk.audio,"",0,chunk.audio.length/16000f,false)):speakers.split(chunk.audio);
                StringBuilder translated=new StringBuilder(),original=new StringBuilder();
                String language="";boolean corrected=false;
                for(SpeakerEngine.Turn turn:turns){
                    if(!running||paused||chunk.epoch!=generation.get())break;
                    long turnStart=chunk.startMs+(long)(turn.start*1000),turnEnd=chunk.startMs+(long)(turn.end*1000);
                    boolean contiguous=previousEpoch==chunk.epoch && turnStart-previousEnd>=0 && turnStart-previousEnd<350 && previousSpeaker.equals(turn.label) && !turn.overlap;
                    LocalEngine.Result result=engine.process(turn.samples,contiguous,s->update(s,chunk.epoch));
                    previousEnd=turnEnd;previousEpoch=chunk.epoch;previousSpeaker=turn.label;
                    if(result.original.isEmpty())continue;
                    String prefix=turn.label.isEmpty()?"":turn.label+" · ";
                    if(translated.length()>0){translated.append('\n');original.append('\n');}
                    translated.append(prefix).append(result.translation);original.append(prefix).append(result.original);
                    language=result.language;corrected|=result.corrected;
                }
                if(!running||paused||chunk.epoch!=generation.get())continue;
                if(translated.length()>0){
                    SessionState.subtitle=translated.toString();SessionState.source=original.toString();
                    float delay=(SystemClock.elapsedRealtime()-chunk.endMs)/1000f;
                    SessionState.detail=language+" → ko  · "+String.format(Locale.KOREA,"처리 지연 %.1f초",delay)+(corrected?" · 교정됨":"");
                    SessionState.add(SessionState.subtitle+"\n"+SessionState.source);
                    update("기기 내 처리"+(SessionState.skipped>0?" · 밀린 구간 "+SessionState.skipped+"개 건너뜀":""),chunk.epoch);
                }else update("음성이 명확하지 않아 자막을 생략했습니다.",chunk.epoch);
            }
        }catch(Exception|LinkageError e){if(running)fail("인식 오류 · "+ModelStore.friendly(e));}
        finally{synchronized(SessionState.class){inferenceAlive=false;SessionState.stopping=false;}}
    }
    private void fail(String message){main.post(()->{if(running){SessionState.status=message;stopSelf();}});}
    private Notification notification(){
        PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent stop=PendingIntent.getService(this,1,new Intent(this,CaptionService.class).setAction(STOP),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent pause=PendingIntent.getService(this,2,new Intent(this,CaptionService.class).setAction(PAUSE),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Builder(this,"caption").setSmallIcon(R.drawable.ic_launcher).setContentTitle("LiveLingo · 실시간 번역")
            .setContentText("기기 내 오디오 처리 중 · 눌러서 설정").setContentIntent(open).setOngoing(true)
            .addAction(new Notification.Action.Builder(null,"일시정지/재개",pause).build())
            .addAction(new Notification.Action.Builder(null,"종료",stop).build()).build();
    }
    @Override public void onConfigurationChanged(Configuration c){super.onConfigurationChanged(c);if(overlay!=null)overlay.refreshStyle();}
    @Override public void onDestroy(){
        running=false;paused=false;generation.incrementAndGet();queue.close();
        SessionState.active=false;SessionState.paused=false;
        synchronized(SessionState.class){SessionState.stopping=inferenceAlive;}
        main.removeCallbacksAndMessages(null);if(overlay!=null)overlay.close();
        AudioRecord r=record;if(r!=null)try{r.stop();}catch(Exception ignored){}
        if(inferenceThread!=null)inferenceThread.interrupt();
        if(projection!=null){projection.stop();projection=null;}
        stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();
    }
}
