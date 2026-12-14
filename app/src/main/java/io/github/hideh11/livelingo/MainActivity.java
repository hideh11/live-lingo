package io.github.hideh11.livelingo;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.projection.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;

public final class MainActivity extends Activity {
    private Prefs prefs;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private TextView modelStatus,sessionStatus,liveText,liveSource,liveDetail,history;
    private Button start,stop,prepare;
    private ProgressBar meter;
    private boolean preparing;
    private final ArrayList<View> engineControls=new ArrayList<>();
    private static final int AUDIO=40,CAPTURE=41,OVERLAY=42;
    private final String[] languageCodes={"","en","ja","zh","ko","de","fr","es","ru","pt","it"};
    @Override public void onCreate(Bundle state){super.onCreate(state);prefs=new Prefs(this);build();}
    private int dp(int n){return Math.round(getResources().getDisplayMetrics().density*n);}
    private GradientDrawable bg(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    private TextView text(String value,int size,int color){TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(color);t.setLineSpacing(dp(3),1);return t;}
    private TextView title(String s){TextView t=text(s,18,0xFF16223A);t.setTypeface(null,Typeface.BOLD);return t;}
    private void space(LinearLayout l,int n){Space s=new Space(this);l.addView(s,new LinearLayout.LayoutParams(1,dp(n)));}
    private LinearLayout card(LinearLayout body){LinearLayout c=new LinearLayout(this);c.setOrientation(LinearLayout.VERTICAL);c.setPadding(dp(18),dp(18),dp(18),dp(18));c.setBackground(bg(Color.WHITE,20));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.setMargins(0,0,0,dp(14));body.addView(c,p);return c;}
    private Button button(String s,boolean primary){Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextSize(15);b.setTextColor(primary?Color.WHITE:0xFF326DFF);b.setBackground(bg(primary?0xFF326DFF:0xFFEDF2FF,12));b.setPadding(dp(12),dp(10),dp(12),dp(10));return b;}
    private void rowButtons(LinearLayout parent,Button a,Button b){LinearLayout row=new LinearLayout(this);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(50),1);p.setMargins(0,0,dp(8),0);row.addView(a,p);row.addView(b,new LinearLayout.LayoutParams(0,dp(50),1));parent.addView(row);}
    private void build(){
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(0xFFF5F7FB);
        scroll.setOnApplyWindowInsetsListener((v,insets)->{v.setPadding(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());return insets;});
        FrameLayout frame=new FrameLayout(this);scroll.addView(frame,new ScrollView.LayoutParams(-1,-2));
        LinearLayout body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);body.setPadding(dp(18),dp(24),dp(18),dp(24));
        frame.addView(body,new FrameLayout.LayoutParams(Math.min(getResources().getDisplayMetrics().widthPixels,dp(860)),-2,Gravity.TOP|Gravity.CENTER_HORIZONTAL));
        TextView tag=text("ON DEVICE  /  LIVE CAPTIONS",11,0xFF326DFF);tag.setTypeface(null,Typeface.BOLD);body.addView(tag);space(body,8);
        TextView logo=text("LiveLingo",36,0xFF16223A);logo.setTypeface(null,Typeface.BOLD);body.addView(logo);space(body,6);
        body.addView(text("지금 듣는 방송을, 한국어 자막으로.",17,0xFF52627C));space(body,8);
        body.addView(text("무료 · API 키 없음 · 음성/자막은 기기에서 처리",12,0xFF52627C));space(body,22);

        LinearLayout preview=card(body);preview.setBackground(bg(0xFF111D35,20));
        sessionStatus=text("준비됨",12,0xFF8EAEFF);preview.addView(sessionStatus);space(preview,12);
        liveText=text(SessionState.subtitle,23,Color.WHITE);liveText.setTypeface(null,Typeface.BOLD);preview.addView(liveText);space(preview,8);
        liveSource=text("원어 자동 감지 → 한국어",13,0xFFB9C7DF);preview.addView(liveSource);
        liveDetail=text("다른 앱 위에 자막창을 표시합니다.",11,0xFF8F9EB8);preview.addView(liveDetail);space(preview,14);
        preview.addView(Attribution.view(this,true));
        meter=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);meter.setMax(100);meter.setProgressTintList(android.content.res.ColorStateList.valueOf(0xFF70C8BA));preview.addView(meter,new LinearLayout.LayoutParams(-1,dp(4)));
        space(preview,16);start=button("자막 시작",true);stop=button("종료",false);rowButtons(preview,start,stop);
        start.setOnClickListener(v->{if(SessionState.active)command(CaptionService.PAUSE);else startFlow();});
        stop.setOnClickListener(v->command(CaptionService.STOP));

        LinearLayout models=card(body);models.addView(title("1. 음성·번역 모델 준비"));space(models,8);
        models.addView(text("처음에는 인터넷이 필요합니다. 기본 번역 모델: 한국어·영어·일본어. 다른 언어는 처음 감지할 때 추가로 내려받습니다.",13,0xFF64728A));
        spinner(models,"음성인식 모델",new String[]{"Tiny · 속도 우선 / 약 104MB","Base · 정확도 우선 / 약 161MB"},prefs.model().equals("base")?1:0,index->prefs.put("model",index==0?"tiny":"base"));
        int selected=Arrays.asList(languageCodes).indexOf(prefs.language());
        spinner(models,"원어",new String[]{"자동 감지","영어","일본어","중국어","한국어","독일어","프랑스어","스페인어","러시아어","포르투갈어","이탈리아어"},Math.max(0,selected),index->prefs.put("language",languageCodes[index]));
        check(models,"Wi-Fi에서만 모델 다운로드","wifi",true,true);
        modelStatus=text(ModelStore.status,12,0xFF64728A);models.addView(modelStatus);space(models,10);
        prepare=button("모델 다운로드 / 준비",false);models.addView(prepare,new LinearLayout.LayoutParams(-1,dp(48)));
        prepare.setOnClickListener(v->{if(ModelStore.busy){ModelStore.cancel=true;ModelStore.status="다운로드 취소 요청 중…";}else ModelStore.download(this,prefs.model());});

        LinearLayout listening=card(body);listening.addView(title("2. 인식과 화자 구분"));space(listening,8);
        check(listening,"여러 화자 구분 · 화자 1, 화자 2…","speakers",true,true);
        listening.addView(text("짧은 발화는 ‘화자 미확정’, 감지된 동시 발화는 ‘겹침’으로 표시합니다. 게임 캐릭터의 말도 음성으로 처리하며, 효과음 출처나 인물 이름을 알아내지는 않습니다.",12,0xFF64728A));
        check(listening,"효과음 필터 강화","strong_filter",false,true);
        listening.addView(text("배경음은 음성 검출기로 걸러냅니다. 강화하면 작은 목소리가 빠질 수 있습니다.",12,0xFF64728A));
        check(listening,"문맥 재인식 및 용어집 자동 교정","correction",true,true);
        listening.addView(text("이어지는 구간을 앞 음성과 함께 재인식합니다. 앞부분이 확인되는 결과만 반영하며, 처리 시간이 늘어날 수 있습니다.",12,0xFF64728A));
        spinner(listening,"최대 음성 구간",new String[]{"3초 · 빠르게","5초 · 기본","7초 · 문맥 우선"},prefs.chunkSeconds()==3?0:prefs.chunkSeconds()==7?2:1,index->prefs.put("chunk",new int[]{3,5,7}[index]));
        listening.addView(text("기기 처리 속도에 따라 지연이 발생합니다. 지연이 커지면 Tiny 모델, 5초 구간을 사용하고 문맥 재인식을 꺼 보세요. 이 설정은 다음 시작부터 적용됩니다.",12,0xFF64728A));

        LinearLayout style=card(body);style.addView(title("3. 자막창 모양"));space(style,8);
        check(style,"원문 함께 표시","source",true,false);
        slider(style,"글자 크기","font",14,40,prefs.fontSize(),"sp");
        slider(style,"배경 불투명도","opacity",15,95,prefs.opacity(),"%");
        slider(style,"자막창 너비","width",60,96,prefs.width(),"%");
        style.addView(text("자막창의 ‘⠿ LiveLingo’를 드래그해 위치를 옮길 수 있습니다.",12,0xFF64728A));

        LinearLayout glossary=card(body);glossary.addView(title("4. 나만의 교정 용어집"));space(glossary,8);
        glossary.addView(text("한 줄에 ‘잘못 인식되는 말=올바른 말’을 적으세요. 원어 인식 결과를 먼저 교정한 뒤 번역합니다.",12,0xFF64728A));
        EditText rules=new EditText(this);rules.setText(prefs.glossary());rules.setHint("오인식 단어=올바른 단어");rules.setTextSize(14);rules.setMinLines(3);rules.setGravity(Gravity.TOP);rules.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);rules.setFilters(new InputFilter[]{new InputFilter.LengthFilter(5000)});glossary.addView(rules);engineControls.add(rules);
        rules.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int b,int c){prefs.put("glossary",s.toString());}public void afterTextChanged(Editable e){}});

        LinearLayout recent=card(body);recent.addView(title("최근 자막"));space(recent,8);history=text("세션 중 최근 40개 자막을 표시합니다.",13,0xFF52627C);history.setTextIsSelectable(true);recent.addView(history);
        recent.addView(Attribution.view(this,false));
        LinearLayout help=card(body);help.addView(title("사용 순서"));space(help,8);
        help.addView(text("① 모델 준비 → ② 자막 시작 → ③ 다른 앱 위 표시·오디오 캡처 허용 → ④ 유튜브 등에서 방송 재생\n\nAndroid 10 이상, 64비트 기기를 지원합니다. 앱이 내부 오디오 캡처를 차단하면 자막을 만들 수 없습니다. 영상·마이크 소리는 녹화하지 않습니다.\n\n음성/자막은 외부 번역 서버로 전송하지 않습니다. 모델 다운로드에는 인터넷을 사용하며, ML Kit가 진단·성능 메타데이터를 수집할 수 있습니다.\n\nML Kit 번역 제공: Google Translate. 자동 번역·화자 구분은 오류가 있을 수 있습니다.",12,0xFF64728A));
        TextView footer=text("LiveLingo 1.0.0 · 한국어 실시간 자막",11,0xFF8C98AA);footer.setGravity(Gravity.CENTER);body.addView(footer);
        Button notices=button("오픈소스 라이선스",false);body.addView(notices);notices.setOnClickListener(v->showLicenses());
        setContentView(scroll);
    }
    private interface Selection{void selected(int value);}
    private void spinner(LinearLayout c,String label,String[] items,int selected,Selection action){
        space(c,12);c.addView(text(label,12,0xFF52627C));Spinner s=new Spinner(this);
        ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,items);adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);s.setAdapter(adapter);s.setSelection(selected);c.addView(s,new LinearLayout.LayoutParams(-1,dp(46)));engineControls.add(s);
        s.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?> p,View v,int pos,long id){action.selected(pos);}public void onNothingSelected(AdapterView<?> p){}});
    }
    private void check(LinearLayout c,String label,String key,boolean defaultValue,boolean engine){
        Switch s=new Switch(this);s.setText(label);s.setTextSize(14);s.setTextColor(0xFF27354D);s.setPadding(0,dp(12),0,dp(12));s.setChecked(prefs.p.getBoolean(key,defaultValue));c.addView(s);
        if(engine)engineControls.add(s);
        s.setOnCheckedChangeListener((b,checked)->{prefs.put(key,checked);if(!engine&&SessionState.active)command(CaptionService.STYLE);});
    }
    private void slider(LinearLayout c,String name,String key,int min,int max,int value,String unit){
        TextView label=text(name+" · "+value+unit,13,0xFF52627C);c.addView(label);SeekBar seek=new SeekBar(this);seek.setMax(max-min);seek.setProgress(value-min);c.addView(seek,new LinearLayout.LayoutParams(-1,dp(40)));
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar s){}public void onStopTrackingTouch(SeekBar s){}public void onProgressChanged(SeekBar s,int n,boolean user){if(user){prefs.put(key,min+n);label.setText(name+" · "+(min+n)+unit);if(SessionState.active)command(CaptionService.STYLE);}}});
    }
    private void command(String command){if(SessionState.active)startService(new Intent(this,CaptionService.class).setAction(command));}
    private void startFlow(){
        if(preparing||SessionState.active)return;
        if(SessionState.stopping){toast("이전 세션을 정리하는 중입니다.");return;}
        if(!ModelStore.ready(this,prefs.model())){toast("모델 다운로드 / 준비를 먼저 실행해 주세요.");return;}
        if(!Settings.canDrawOverlays(this)){startActivityForResult(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName())),OVERLAY);return;}
        if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){
            requestPermissions(Build.VERSION.SDK_INT>=33?new String[]{Manifest.permission.RECORD_AUDIO,Manifest.permission.POST_NOTIFICATIONS}:new String[]{Manifest.permission.RECORD_AUDIO},AUDIO);return;
        }
        MediaProjectionManager manager=getSystemService(MediaProjectionManager.class);preparing=true;
        Intent consent=Build.VERSION.SDK_INT>=34?manager.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay()):manager.createScreenCaptureIntent();
        startActivityForResult(consent,CAPTURE);
    }
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);
        if(request==OVERLAY){if(Settings.canDrawOverlays(this))startFlow();else toast("자막창을 위해 다른 앱 위 표시를 허용해 주세요.");}
        if(request==CAPTURE){preparing=false;if(result==RESULT_OK&&data!=null)startForegroundService(new Intent(this,CaptionService.class).setAction(CaptionService.START).putExtra("consent",data));else toast("오디오 캡처가 취소되었습니다.");}
    }
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] results){super.onRequestPermissionsResult(request,permissions,results);if(request==AUDIO){if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED)startFlow();else toast("내부 오디오 캡처에 오디오 권한이 필요합니다.");}}
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    private void showLicenses(){
        StringBuilder text=new StringBuilder();
        for(String name:new String[]{"THIRD_PARTY_NOTICES.txt","sherpa-onnx-Apache-2.0.txt","whisper-MIT.txt","silero-MIT.txt","pyannote-MIT.txt","nemo-Apache-2.0.txt","onnxruntime-MIT.txt","kotlin-Apache-2.0.txt"}){
            try(java.io.InputStream in=getAssets().open(name);java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream()){
                byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1)out.write(b,0,n);
                text.append(name).append("\n\n").append(out.toString("UTF-8")).append("\n\n");
            }catch(java.io.IOException ignored){}
        }
        TextView t=text(text.toString(),12,0xFF27354D);t.setPadding(dp(18),dp(12),dp(18),dp(12));t.setTextIsSelectable(true);
        ScrollView view=new ScrollView(this);view.addView(t);new AlertDialog.Builder(this).setTitle("오픈소스 라이선스").setView(view).setPositiveButton("닫기",null).show();
    }
    private final Runnable refresh=new Runnable(){@Override public void run(){
        boolean active=SessionState.active;
        sessionStatus.setText(SessionState.status);liveText.setText(SessionState.subtitle);liveSource.setText(SessionState.source);liveSource.setVisibility(prefs.showSource()?View.VISIBLE:View.GONE);liveDetail.setText(SessionState.detail);meter.setProgress(Math.round(SessionState.level*100));
        start.setText(active?(SessionState.paused?"번역 재개":"일시정지"):"자막 시작");start.setEnabled(!SessionState.stopping&&!preparing&&!ModelStore.busy);stop.setEnabled(active);
        String ready=ModelStore.ready(MainActivity.this,prefs.model())?"음성인식 모델 준비됨 · ":"";
        modelStatus.setText(ready+ModelStore.status);prepare.setText(ModelStore.busy?"다운로드 취소":"모델 다운로드 / 준비");prepare.setEnabled(!active&&!SessionState.stopping);
        for(View v:engineControls)v.setEnabled(!active&&!ModelStore.busy&&!SessionState.stopping);
        String h=SessionState.history();history.setText(h.isEmpty()?"세션 중 최근 40개 자막을 표시합니다.":h);
        handler.postDelayed(this,650);
    }};
    @Override protected void onResume(){super.onResume();handler.post(refresh);}
    @Override protected void onPause(){handler.removeCallbacks(refresh);super.onPause();}
}
