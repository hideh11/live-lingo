package io.github.hideh11.livelingo;

import android.content.Context;
import android.net.ConnectivityManager;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.common.model.DownloadConditions;
import com.google.mlkit.common.model.RemoteModelManager;
import com.google.mlkit.nl.translate.TranslateRemoteModel;
import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.concurrent.*;

final class ModelStore {
    static volatile boolean busy, cancel;
    static volatile String status="모델을 준비해 주세요.";
    private static final ExecutorService executor=Executors.newSingleThreadExecutor();
    static final String TOKENS_HASH="b34b360dbb493e781e479794586d661700670d65564001f23024971d1f2fa126";
    static class Part {
        final String name,hash; final long size;
        Part(String n,long s,String h){name=n;size=s;hash=h;}
    }
    static Part[] parts(String model) {
        if(model.equals("base")) return new Part[]{
            new Part("base-encoder.int8.onnx",29120534,"0b8fb1304b6109976038efff5ace81720e00386f3ff6b54ee8c75291ca0a1e11"),
            new Part("base-decoder.int8.onnx",130672026,"9759d217388a01b3a4c7c15533201067b48ae819c4daafc8624e64b9409dc02d"),
            new Part("base-tokens.txt",816730,TOKENS_HASH)};
        return new Part[]{
            new Part("tiny-encoder.int8.onnx",12937772,"d24fb083ae3b1041fc24e97971d60e280c9342201fbb67b0ab428a8b4a51a434"),
            new Part("tiny-decoder.int8.onnx",89855401,"d2fece8dd42771f1df975c6c0445770d0c292bf7547c2cae04a6c0cc57540925"),
            new Part("tiny-tokens.txt",816730,TOKENS_HASH)};
    }
    static File dir(Context c,String model) { return new File(c.getFilesDir(),"models/"+model); }
    static boolean ready(Context c,String model) {
        File d=dir(c,model);
        if(!new File(d,"verified-v1").isFile())return false;
        for(Part p:parts(model))if(new File(d,p.name).length()!=p.size)return false;
        return true;
    }
    static synchronized void download(Context context,String model) {
        if(busy)return;
        busy=true;cancel=false;status="모델 다운로드 준비 중…";
        Context c=context.getApplicationContext();
        executor.execute(()->{
            try {
                Prefs prefs=new Prefs(c);
                if(prefs.wifiOnly() && ((ConnectivityManager)c.getSystemService(Context.CONNECTIVITY_SERVICE)).isActiveNetworkMetered())
                    throw new IOException("Wi-Fi에 연결하거나 ‘Wi-Fi에서만 다운로드’를 꺼 주세요.");
                File d=dir(c,model);if(!d.isDirectory()&&!d.mkdirs())throw new IOException("저장 공간에 접근할 수 없습니다.");
                long required=0;for(Part p:parts(model))required+=p.size;
                if(!ready(c,model) && d.getUsableSpace()<required+40_000_000)throw new IOException("저장 공간이 부족합니다.");
                String revision=model.equals("base")?"bb53ee204431c90d314c1cc08d28d23e5b7927cc":"65176e2deb88badc814a94058666cadccc29b61c";
                for(Part p:parts(model)){
                    if(cancel)throw new InterruptedException();
                    File out=new File(d,p.name);
                    if(out.length()==p.size && hash(out).equals(p.hash))continue;
                    String url="https://huggingface.co/csukuangfj/sherpa-onnx-whisper-"+model+"/resolve/"+revision+"/"+p.name;
                    downloadPart(url,out,p);
                }
                Files.write(new File(d,"verified-v1").toPath(),new byte[]{1});
                String[] languages=prefs.language().isEmpty()?new String[]{"ko","en","ja"}:new String[]{"ko","en",prefs.language()};
                for(String lang:languages){
                    if(cancel)throw new InterruptedException();
                    status="번역 모델 준비 중 · "+lang+" (최초 1회)";
                    DownloadConditions.Builder conditions=new DownloadConditions.Builder();
                    if(prefs.wifiOnly())conditions.requireWifi();
                    Tasks.await(RemoteModelManager.getInstance().download(new TranslateRemoteModel.Builder(lang).build(),conditions.build()),180,TimeUnit.SECONDS);
                }
                status="모델 준비 완료 · 번역을 시작할 수 있습니다.";
            } catch(InterruptedException e){status="다운로드를 취소했습니다. 완료된 파일은 유지됩니다.";}
            catch(Exception e){status="모델 준비 실패 · "+friendly(e);}
            finally{busy=false;}
        });
    }
    private static void downloadPart(String url,File out,Part part)throws Exception {
        File tmp=new File(out.getPath()+".part");
        HttpURLConnection conn=(HttpURLConnection)new URL(url).openConnection();
        conn.setConnectTimeout(20_000);conn.setReadTimeout(30_000);
        conn.setRequestProperty("User-Agent","LiveLingo/1.0");
        try {
            if(conn.getResponseCode()!=200)throw new IOException("모델 서버 HTTP "+conn.getResponseCode());
            try(InputStream in=conn.getInputStream();OutputStream output=new FileOutputStream(tmp)){
                byte[] b=new byte[65536];long n=0,last=0;int count;
                while((count=in.read(b))!=-1){
                    if(cancel)throw new InterruptedException();
                    n+=count;if(n>part.size)throw new IOException("모델 파일 크기가 예상과 다릅니다.");
                    output.write(b,0,count);
                    if(n-last>500_000){status=part.name+" · "+(n*100/part.size)+"%";last=n;}
                }
            }
            if(tmp.length()!=part.size || !hash(tmp).equals(part.hash))throw new IOException("다운로드 검증 실패. 다시 준비해 주세요.");
            Files.move(tmp.toPath(),out.toPath(),StandardCopyOption.REPLACE_EXISTING);
        }finally{conn.disconnect();Files.deleteIfExists(tmp.toPath());}
    }
    private static String hash(File f)throws Exception{
        MessageDigest md=MessageDigest.getInstance("SHA-256");
        try(InputStream in=new FileInputStream(f)){byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)md.update(b,0,n);}
        StringBuilder s=new StringBuilder();for(byte b:md.digest())s.append(String.format("%02x",b&255));return s.toString();
    }
    static String friendly(Throwable e){
        while(e.getCause()!=null)e=e.getCause();
        if(e instanceof TimeoutException)return "시간 초과. 인터넷 연결을 확인하고 다시 시도해 주세요.";
        return e.getMessage()==null?e.getClass().getSimpleName():e.getMessage();
    }
}
