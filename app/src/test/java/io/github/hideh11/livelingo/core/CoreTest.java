package io.github.hideh11.livelingo.core;

import org.junit.Test;
import static org.junit.Assert.*;
import java.util.concurrent.*;

public class CoreTest {
    @Test public void nonSpeechNeverReachesRecognizer(){VoiceChunker c=new VoiceChunker(3);for(int i=0;i<500;i++)assertNull(c.accept(new float[512],false));}
    @Test public void uninterruptedSpeechHasBoundedLatency(){VoiceChunker c=new VoiceChunker(3);int count=0;long end=0;for(int i=0;i<400;i++){VoiceChunker.Segment s=c.accept(new float[512],true);if(s!=null){assertTrue(s.samples.length<=48000+511);assertEquals(end,s.start);end=s.start+s.samples.length;count++;}}assertTrue(count>=4);}
    @Test public void shortNoiseBurstIsDiscarded(){VoiceChunker c=new VoiceChunker(5);c.accept(new float[512],true);for(int i=0;i<30;i++)assertNull(c.accept(new float[512],false));}
    @Test public void pauseResetDoesNotLeakOldAudio(){VoiceChunker c=new VoiceChunker(3);for(int i=0;i<80;i++)c.accept(new float[512],true);c.reset();for(int i=0;i<40;i++)assertNull(c.accept(new float[512],false));}
    @Test public void stripsModelControlTokensOnly(){assertEquals("Hello world",CaptionText.clean("<|en|> Hello\n world <|endoftext|>"));}
    @Test public void glossaryDoesNotCascade(){assertEquals("B C",CaptionText.glossary("A B","A=B\nB=C"));}
    @Test public void glossaryHasLatinBoundaries(){assertEquals("cart cartography 차",CaptionText.glossary("cart cartography car","car=차"));}
    @Test public void glossarySupportsCjkAndLiteralDollars(){assertEquals("피카츄 $5",CaptionText.glossary("피카추 $4","피카추=피카츄\n$4=$5"));}
    @Test public void longestGlossaryRuleWins(){assertEquals("New York",CaptionText.glossary("뉴욕시","뉴욕=NY\n뉴욕시=New York"));}
    @Test public void contextRetryOnlyAcceptsVerifiedPrefix(){assertEquals("오늘 날씨가 좋네요",CaptionText.contextTail("안녕하세요 여러분", "안녕하세요 여러분 오늘 날씨가 좋네요"));assertNull(CaptionText.contextTail("원래 발화 내용", "다르게 인식된 문맥 그리고 새 문장"));}
    @Test public void shortCommonOverlapIsNotRemoved(){assertNull(CaptionText.contextTail("Good morning", "ing matters"));}
    @Test public void normalRepeatedSpeechIsPreserved(){assertFalse(CaptionText.suspicious("네 네, 맞아요",3));assertEquals("네 네",CaptionText.clean("네 네"));}
    @Test public void runawayLoopIsFlagged(){assertTrue(CaptionText.suspicious("abcdefabcdefabcdefabcdefabcdef",5));}
    @Test public void queueRetainsNewestChunks()throws Exception{LatestQueue<Integer> q=new LatestQueue<>(2);assertFalse(q.offer(1));assertFalse(q.offer(2));assertTrue(q.offer(3));assertEquals(Integer.valueOf(2),q.take());assertEquals(Integer.valueOf(3),q.take());q.close();assertNull(q.take());}
    @Test public void shutdownWakesBlockedConsumer()throws Exception{LatestQueue<Integer> q=new LatestQueue<>(2);ExecutorService pool=Executors.newSingleThreadExecutor();try{Future<Integer> f=pool.submit(q::take);q.close();assertNull(f.get(1,TimeUnit.SECONDS));assertFalse(q.offer(4));}finally{pool.shutdownNow();}}
    @Test public void sameVoiceMaintainsSessionLabel(){SpeakerTracker t=new SpeakerTracker();assertEquals("화자 1",t.label(new float[]{1,0,0},2));assertEquals("화자 1",t.label(new float[]{4,0,0},3));assertEquals("화자 2",t.label(new float[]{0,1,0},2));assertEquals("화자 1",t.label(new float[]{1,.05f,0},2));}
    @Test public void shortOrAmbiguousVoiceDoesNotCreateIdentity(){SpeakerTracker t=new SpeakerTracker();assertEquals("화자 미확정",t.label(new float[]{1,0},.4f));assertEquals(0,t.size());t.label(new float[]{1,0},2);t.label(new float[]{0,1},2);assertEquals("화자 미확정",t.label(new float[]{1,1},2));assertEquals(2,t.size());}
    @Test public void invalidSpeakerEmbeddingIsRejected(){SpeakerTracker t=new SpeakerTracker();assertEquals("화자 미확정",t.label(new float[]{Float.NaN},2));assertEquals("화자 미확정",t.label(new float[]{0,0},2));assertEquals(0,t.size());}
}
