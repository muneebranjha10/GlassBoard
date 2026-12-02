package com.s23hype.glassboard;
/** Pure geometry shared by runtime and host-side tests. */
final class ReferenceWidths {
 static float[] distribute(float total,float[] weights){
  if(!Float.isFinite(total)||total<=0||weights==null||weights.length==0)return null;
  float sum=0;for(float w:weights){if(!Float.isFinite(w)||w<=0)return null;sum+=w;}
  if(!Float.isFinite(sum)||sum<=0)return null;
  float[] out=new float[weights.length];float used=0;
  for(int i=0;i<out.length;i++){out[i]=i==out.length-1?total-used:total*weights[i]/sum;used+=out[i];if(out[i]<=0||!Float.isFinite(out[i]))return null;}
  return out;
 }
}
