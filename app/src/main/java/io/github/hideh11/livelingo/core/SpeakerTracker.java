package io.github.hideh11.livelingo.core;

import java.util.*;

/** Session-local anonymous voices; no names, enrollment, disk storage or cross-session tracking. */
public final class SpeakerTracker {
    private final List<float[]> centroids=new ArrayList<>();
    public String label(float[] embedding,float seconds){
        if(seconds<1.0f)return "화자 미확정";
        float[] value=normalized(embedding);
        if(value==null)return "화자 미확정";
        int best=-1;double first=-2,second=-2;
        for(int i=0;i<centroids.size();i++){
            double score=dot(value,centroids.get(i));
            if(score>first){second=first;first=score;best=i;}else if(score>second)second=score;
        }
        if(first>=0.68 && first-second>=0.06){
            // Update only a clear match. Ambiguous fragments cannot corrupt a voice centroid.
            float[] prior=centroids.get(best),sum=new float[value.length];
            for(int j=0;j<sum.length;j++)sum[j]=prior[j]*0.9f+value[j]*0.1f;
            centroids.set(best,normalized(sum));return "화자 "+(best+1);
        }
        if(seconds>=1.5 && (centroids.isEmpty() || first<0.45) && centroids.size()<8){
            centroids.add(value);return "화자 "+centroids.size();
        }
        return "화자 미확정";
    }
    private static float[] normalized(float[] input){
        if(input==null || input.length==0)return null;
        double norm=0;for(float f:input){if(!Float.isFinite(f))return null;norm+=f*f;}
        if(norm<1e-12)return null;
        float[] out=input.clone();for(int i=0;i<out.length;i++)out[i]/=(float)Math.sqrt(norm);return out;
    }
    private static double dot(float[] a,float[] b){if(a.length!=b.length)return -2;double s=0;for(int i=0;i<a.length;i++)s+=a[i]*b[i];return s;}
    public int size(){return centroids.size();}
}
