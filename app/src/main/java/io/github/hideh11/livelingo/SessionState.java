package io.github.hideh11.livelingo;

import java.util.ArrayList;

final class SessionState {
    static volatile boolean active,stopping,paused;
    static volatile String status="준비됨", subtitle="재생 중인 소리를 한국어 자막으로", source="", detail="";
    static volatile float level;
    static volatile int skipped;
    private static final ArrayList<String> history=new ArrayList<>();
    static synchronized void add(String text){history.add(text);while(history.size()>40)history.remove(0);}
    static synchronized String history(){return String.join("\n\n",history);}
    static synchronized void clear(){history.clear();subtitle="음성을 기다리는 중…";source="";detail="";skipped=0;}
}
