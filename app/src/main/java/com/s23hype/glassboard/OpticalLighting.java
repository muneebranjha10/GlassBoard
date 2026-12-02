package com.s23hype.glassboard;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.os.Build;

/** GPU surface-lighting overlay. No external screen pixels are sampled. */
final class OpticalLighting extends Drawable {
 private static final String SOURCE =
  "uniform float2 size; uniform float radius; uniform float strength; uniform float key;"+
  "half4 main(float2 p){"+
  " float2 centered=p-size*0.5; float2 q=abs(centered)-(size*0.5-float2(radius)); float2 outside=max(q,float2(0.0)); float len=length(outside);"+
  " float dist=len+min(max(q.x,q.y),0.0)-radius;"+
  " float2 axis=q.x>q.y?float2(1.0,0.0):float2(0.0,1.0); float2 n=sign(centered)*(len>0.001?outside/max(len,0.001):axis);"+
  " float width=max(2.0,min(size.x,size.y)*mix(0.17,0.22,key));"+
  " float bend=clamp(1.0+dist/width,0.0,1.0);"+
  " float directional=max(0.0,dot(n,float2(-0.57346,-0.81923)));"+
  " float opposing=max(0.0,dot(n,float2(0.57346,0.81923)));"+
  " float2 uv=p/max(size,float2(1.0));"+
  " float band=(uv.y+uv.x*0.28-0.24)*3.6; float broad=exp(-band*band);"+
  " float curve=bend*bend; float highlight=(curve*directional*0.16+broad*0.065)*strength;"+
  " float shadow=curve*opposing*0.055*strength;"+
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
  paint.setShader(shader);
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
