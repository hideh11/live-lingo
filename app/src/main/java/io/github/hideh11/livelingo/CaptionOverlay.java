package io.github.hideh11.livelingo;

import android.content.*;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;

final class CaptionOverlay {
    private final Context context;
    private final Prefs prefs;
    private final WindowManager wm;
    private final LinearLayout root;
    private final TextView caption,source,status;
    private final Button pause;
    private final WindowManager.LayoutParams params;
    private boolean attached;
    private int downX,downY;private float touchX,touchY;
    CaptionOverlay(Context c,Runnable onPause,Runnable onStop){
        context=c;prefs=new Prefs(c);wm=(WindowManager)c.getSystemService(Context.WINDOW_SERVICE);
        root=new LinearLayout(c);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(14),dp(4),dp(14),dp(12));
        LinearLayout bar=new LinearLayout(c);bar.setGravity(Gravity.CENTER_VERTICAL);
        TextView handle=new TextView(c);handle.setText("⠿  LiveLingo");handle.setTextColor(0xFFB5C7FF);handle.setTextSize(12);handle.setPadding(0,dp(10),0,dp(10));
        bar.addView(handle,new LinearLayout.LayoutParams(0,-2,1));
        Button smaller=button("A−"),bigger=button("A+"),settings=button("설정");pause=button("Ⅱ");Button stop=button("×");
        smaller.setOnClickListener(v->{prefs.put("font",Math.max(14,prefs.fontSize()-2));refreshStyle();});
        bigger.setOnClickListener(v->{prefs.put("font",Math.min(40,prefs.fontSize()+2));refreshStyle();});
        settings.setOnClickListener(v->c.startActivity(new Intent(c,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP)));
        pause.setOnClickListener(v->onPause.run());stop.setOnClickListener(v->onStop.run());
        for(Button b:new Button[]{smaller,bigger,settings,pause,stop})bar.addView(b,new LinearLayout.LayoutParams(dp(b==settings?45:36),dp(36)));
        root.addView(bar);
        caption=new TextView(c);caption.setTextColor(Color.WHITE);caption.setLineSpacing(dp(3),1);caption.setMaxLines(5);
        caption.setShadowLayer(dp(2),0,dp(1),Color.BLACK);root.addView(caption);
        source=new TextView(c);source.setTextColor(0xFFD2D9E7);source.setTextSize(13);source.setMaxLines(3);source.setPadding(0,dp(5),0,0);root.addView(source);
        status=new TextView(c);status.setTextColor(0xFF9EADC4);status.setTextSize(10);status.setMaxLines(2);status.setPadding(0,dp(6),0,0);root.addView(status);
        root.addView(Attribution.view(c,true));
        params=new WindowManager.LayoutParams(-2,-2,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,PixelFormat.TRANSLUCENT);
        params.gravity=Gravity.TOP|Gravity.LEFT;
        params.x=prefs.p.getInt("overlay_x",dp(14));params.y=prefs.p.getInt("overlay_y",c.getResources().getDisplayMetrics().heightPixels*2/3);
        handle.setOnTouchListener((v,event)->{
            if(event.getAction()==MotionEvent.ACTION_DOWN){downX=params.x;downY=params.y;touchX=event.getRawX();touchY=event.getRawY();return true;}
            if(event.getAction()==MotionEvent.ACTION_MOVE){params.x=downX+(int)(event.getRawX()-touchX);params.y=downY+(int)(event.getRawY()-touchY);clamp();if(attached)wm.updateViewLayout(root,params);return true;}
            if(event.getAction()==MotionEvent.ACTION_UP){prefs.put("overlay_x",params.x);prefs.put("overlay_y",params.y);v.performClick();return true;}
            return false;
        });
        refreshStyle();wm.addView(root,params);attached=true;render();
    }
    private Button button(String s){Button b=new Button(context);b.setText(s);b.setAllCaps(false);b.setTextSize(11);b.setTextColor(Color.WHITE);b.setPadding(0,0,0,0);b.setMinWidth(0);b.setMinimumWidth(0);b.setBackgroundColor(Color.TRANSPARENT);b.setContentDescription(s.equals("×")?"번역 종료":s.equals("Ⅱ")?"일시정지 또는 재개":s);return b;}
    private int dp(int v){return Math.round(v*context.getResources().getDisplayMetrics().density);}
    private void clamp(){int w=context.getResources().getDisplayMetrics().widthPixels,h=context.getResources().getDisplayMetrics().heightPixels;params.x=Math.max(0,Math.min(params.x,w-params.width));params.y=Math.max(0,Math.min(params.y,h-Math.max(dp(90),root.getHeight())));}
    void refreshStyle(){
        GradientDrawable bg=new GradientDrawable();bg.setColor(Color.argb(prefs.opacity()*255/100,12,20,36));bg.setCornerRadius(dp(14));root.setBackground(bg);
        caption.setTextSize(prefs.fontSize());source.setVisibility(prefs.showSource()?View.VISIBLE:View.GONE);
        params.width=Math.min(dp(900),Math.round(context.getResources().getDisplayMetrics().widthPixels*prefs.width()/100f));clamp();
        if(attached)wm.updateViewLayout(root,params);
    }
    void render(){caption.setText(SessionState.subtitle);source.setText(SessionState.source);status.setText(SessionState.detail+"  ·  "+SessionState.status);pause.setText(SessionState.paused?"▶":"Ⅱ");}
    void close(){if(attached){wm.removeView(root);attached=false;}}
}
