package com.s23hype.glassboard;
public class ReferenceWidthsCheck {
 static void check(boolean value){if(!value)throw new AssertionError();}
 static void close(float a,float b){check(Math.abs(a-b)<0.001f);}
 public static void main(String[] args){
  float[] w=ReferenceWidths.distribute(360,new float[]{45,31,31,31,31,31,31,31,45});
  check(w.length==9);close(w[0]/w[1],45f/31);close(w[0],w[8]);
  float s=0;for(float x:w)s+=x;close(s,360);
  float[] b=ReferenceWidths.distribute(100,new float[]{69,31,128,34,70});
  s=0;for(float x:b)s+=x;close(s,100);close(b[2]/b[0],128f/69);
  check(ReferenceWidths.distribute(0,new float[]{1})==null);
  check(ReferenceWidths.distribute(100,new float[]{1,0})==null);
  check(ReferenceWidths.distribute(100,new float[]{Float.NaN})==null);
  check(ReferenceWidths.distribute(Float.POSITIVE_INFINITY,new float[]{1})==null);
  System.out.println("Reference width invariants passed");
 }
}
