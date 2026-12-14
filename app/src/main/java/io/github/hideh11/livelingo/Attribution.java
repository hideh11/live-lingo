package io.github.hideh11.livelingo;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.view.Gravity;
import android.widget.*;

final class Attribution {
    static LinearLayout view(Context c,boolean dark){
        float density=c.getResources().getDisplayMetrics().density;
        LinearLayout row=new LinearLayout(c);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(0,(int)(7*density),0,0);
        TextView before=new TextView(c);before.setText("powered by  ");before.setTextSize(10);before.setTextColor(dark?0xFFD2D9E7:0xFF52627C);row.addView(before);
        ImageView mark=new ImageView(c);mark.setImageResource(R.drawable.google_translate_wordmark);mark.setContentDescription("Google");mark.setScaleType(ImageView.ScaleType.FIT_CENTER);row.addView(mark,new LinearLayout.LayoutParams((int)(49*density),(int)(16*density)));
        TextView after=new TextView(c);after.setText(" Translate");after.setTextSize(12);after.setTextColor(dark?0xFFD2D9E7:0xFF52627C);row.addView(after);
        row.setContentDescription("Google Translate 자동 번역");
        row.setOnClickListener(v->c.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://translate.google.com/")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)));
        return row;
    }
}
