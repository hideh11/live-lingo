package io.github.hideh11.livelingo.core;

import java.util.*;
import java.util.regex.*;

/** Conservative edits only: never generates words that are absent from the ASR or glossary. */
public final class CaptionText {
    private CaptionText() {}
    public static String clean(String text) {
        return text == null ? "" : text.replaceAll("<\\|[^>]*\\|>", "")
                .replaceAll("[\\p{Cntrl}&&[^\\n\\t]]", "")
                .replaceAll("\\s+", " ").trim();
    }
    public static String glossary(String text, String rules) {
        // One pass prevents chained substitutions (A=B and B=C must not turn A into C).
        LinkedHashMap<String,String> map = new LinkedHashMap<>();
        for (String line : rules.split("\\R")) {
            int at = line.indexOf('=');
            if (at > 0 && !line.trim().startsWith("#")) {
                String from = line.substring(0,at).trim(), to = line.substring(at+1).trim();
                if (!from.isEmpty() && !to.isEmpty()) map.put(from,to);
            }
        }
        if (map.isEmpty()) return text;
        List<String> keys = new ArrayList<>(map.keySet());
        keys.sort((a,b)->Integer.compare(b.length(),a.length()));
        List<String> patterns = new ArrayList<>();
        for (String key : keys) {
            boolean latin = key.matches("[\\p{IsLatin}0-9 _'-]+");
            patterns.add((latin ? "(?<![\\p{IsLatin}0-9_])" : "") + Pattern.quote(key)
                    + (latin ? "(?![\\p{IsLatin}0-9_])" : ""));
        }
        Matcher m = Pattern.compile(String.join("|",patterns)).matcher(text);
        StringBuffer out = new StringBuffer();
        while(m.find()) m.appendReplacement(out,Matcher.quoteReplacement(map.get(m.group())));
        m.appendTail(out);
        return out.toString();
    }
    public static boolean suspicious(String text, float seconds) {
        String compact=text.replaceAll("[\\s\\p{Punct}。！？、]", "");
        if (compact.length() < 2 && seconds > 2.5f) return true;
        return Pattern.compile("(.{2,35})\\1{3,}",Pattern.DOTALL).matcher(compact).find();
    }
    /** Remove only a verified previous-transcript prefix from a context retry. */
    public static String contextTail(String previous, String combined) {
        String a=clean(previous), b=clean(combined);
        if(a.isEmpty() || b.isEmpty()) return null;
        if(b.startsWith(a)) return clean(b.substring(a.length()));
        for(int n=Math.min(a.length(),b.length()); n>=6; n--) {
            if(a.regionMatches(a.length()-n,b,0,n)) return clean(b.substring(n));
        }
        return null; // Ambiguous alignment: retain the first recognition.
    }
}
