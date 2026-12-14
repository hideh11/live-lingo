package io.github.hideh11.livelingo;

import android.content.Context;
import android.content.SharedPreferences;

final class Prefs {
    final SharedPreferences p;
    Prefs(Context c) { p=c.getSharedPreferences("settings",Context.MODE_PRIVATE); }
    String model() { return p.getString("model","tiny"); }
    String language() { return p.getString("language",""); }
    String glossary() { return p.getString("glossary",""); }
    int chunkSeconds() { return p.getInt("chunk",5); }
    boolean correction() { return p.getBoolean("correction",true); }
    boolean showSource() { return p.getBoolean("source",true); }
    boolean wifiOnly() { return p.getBoolean("wifi",true); }
    int fontSize() { return p.getInt("font",22); }
    int opacity() { return p.getInt("opacity",78); }
    int width() { return p.getInt("width",88); }
    void put(String k,String v) { p.edit().putString(k,v).apply(); }
    void put(String k,int v) { p.edit().putInt(k,v).apply(); }
    void put(String k,boolean v) { p.edit().putBoolean(k,v).apply(); }
}
