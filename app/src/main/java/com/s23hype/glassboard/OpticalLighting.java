package com.s23hype.glassboard;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.os.Build;

/** GPU surface-lighting overlay. No external screen pixels are sampled. */
final class OpticalLighting extends Drawable {
 private static final String SOURCE =
  "uniform float2 size; uniform float radius; uniform float strength; uniform float key;"+
  "float sdf(float2 p){ float2 q=abs(p-size*0.5)-(size*0.5-float2(radius)); return length(max(q,float2(0.0)))+min(max(q.x,q.y),0.0)-radius;}"+
  "half4 main(float2 p){"+
  " float dist=sdf(p); float2 n=float2(sdf(p+float2(1.0,0.0))-sdf(p-float2(1.0,0.0)),sdf(p+float2(0.0,1.0))-sdf(p-float2(0.0,1.0))); n=n/max(length(n),0.001);"+
  " float width=max(2.0,min(size.x,size.y)*mix(0.10,0.18,key));"+
  " float bend=clamp(1.0+dist/width,0.0,1.0);"+
  " float directional=max(0.0,dot(n,normalize(float2(-0.7,-1.0))));"+
  " float opposing=max(0.0,dot(n,normalize(float2(0.7,1.0))));"+
  " float2 uv=p/max(size,float2(1.0));"+
  " float band=(uv.y+uv.x*0.28-0.24)*3.6; float broad=exp(-band*band);"+
  " float highlight=(pow(bend,2.0)*directional*0.20+broad*0.045)*strength;"+
  " float shadow=pow(bend,2.0)*opposing*0.07*strength;"+
  " float alpha=clamp(highlight+shadow,0.0,0.30);"+
  " float3 rgb=float3(highlight*0.92,highlight*0.97,highlight);"+
  " return half4(half3(rgb),half(alpha)); }";
 private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
 private final float radius,strength;private final boolean key;
 private final RuntimeShader shader;
 OpticalLighting(float r,float s,boolean k){
  radius=r;strength=s;key=k;
  if(Build.VERSION.SDK_INT<33)throw new IllegalStateException("AGSL unavailable");
  shader=new RuntimeShader(SOURCE);paint.setShader(shader);
 }
 @Override protected void onBoundsChange(Rect b){
  if(b.width()<=0||b.height()<=0)return;
  shader.setFloatUniform("size",(float)b.width(),(float)b.height());
  shader.setFloatUniform("radius",Math.min(radius,Math.min(b.width(),b.height())*0.5f));
  shader.setFloatUniform("strength",strength);shader.setFloatUniform("key",key?1f:0f);
 }
 @Override public void draw(Canvas canvas){
  Rect b=getBounds();if(b.isEmpty()||!canvas.isHardwareAccelerated())return;
  int saved=canvas.save();canvas.translate(b.left,b.top);
  float r=Math.min(radius,Math.min(b.width(),b.height())*0.5f);
  canvas.drawRoundRect(0,0,b.width(),b.height(),r,r,paint);canvas.restoreToCount(saved);
 }
 @Override public void setAlpha(int a){paint.setAlpha(a);invalidateSelf();}
 @Override public void setColorFilter(ColorFilter f){paint.setColorFilter(f);invalidateSelf();}
 @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}
