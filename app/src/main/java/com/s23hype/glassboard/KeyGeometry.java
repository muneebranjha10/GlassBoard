package com.s23hype.glassboard;

import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.View;
import android.view.ViewParent;
import java.util.*;
import de.robv.android.xposed.*;

/**
 * Phase 1. Hook only the verified HoneyBoard binding, not arbitrary TextViews.
 * DEX classes3: KeyViewBindingImpl.executeBindings() applies KeyViewModel.getBindableDrawable()
 * to KeyViewBinding.keyView. Native key_bg / key_bg_with_stroke XMLs are LayerDrawables
 * with key_background, key_background_inner, key_background_stroke layer IDs.
 * Draw the existing native surface into the reference key silhouette; do not alter
 * LayoutParams, key coordinates, dispatchTouchEvent, text, or the input model.
 */
final class KeyGeometry {
 interface Enabled { boolean get(); }
 private static final String PKG="com.samsung.android.honeyboard";
 private static final WeakHashMap<View,Boolean> seen=new WeakHashMap<>();
 private static boolean logged;
 static void install(ClassLoader cl,Enabled enabled){
  try{
   Class<?> binding=XposedHelpers.findClass("com.samsung.android.honeyboard.textboard.databinding.KeyViewBindingImpl",cl);
   XposedHelpers.findAndHookMethod(binding,"executeBindings",new XC_MethodHook(){
    @Override protected void afterHookedMethod(MethodHookParam p){
     if(p.hasThrowable())return;
     try{
      Object o=XposedHelpers.getObjectField(p.thisObject,"keyView");
      if(!(o instanceof View))return;
      View key=(View)o;seen.put(key,Boolean.TRUE);
      if(!enabled.get()){restore(key);return;}
      // Register only. Session.refresh applies geometry AFTER the blur/tint/lighting
      // layers are installed, so those layers retain their original ownership.
     }catch(Throwable ignored){}
    }
   });
   android.util.Log.i("GlassBoard","Phase1: native KeyViewBindingImpl.executeBindings hook installed");
  }catch(Throwable e){android.util.Log.i("GlassBoard","Phase1: binding unavailable "+e.getClass().getSimpleName());}
 }
 static boolean isKey(View v){return seen.containsKey(v);}
 static List<View> boundViews(){return new ArrayList<>(seen.keySet());}
 static boolean isWrapped(Drawable d){return d instanceof Shape;}
 static Drawable unwrap(Drawable d){return d instanceof Shape?((Shape)d).source:d;}
 static boolean nativeKey(View v,Drawable d){return nativeKey(v,unwrap(d),0);}
 private static boolean nativeKey(View v,Drawable d,int depth){
  if(d instanceof ReferenceLook.Surface)return true;
  if(depth>4||!(d instanceof LayerDrawable))return false;
  LayerDrawable l=(LayerDrawable)d;
  for(int i=0;i<l.getNumberOfLayers();i++){
   try{
    int id=l.getId(i);
    if(id>0&&PKG.equals(v.getResources().getResourcePackageName(id))){
     String n=v.getResources().getResourceEntryName(id);
     if(("key_background".equals(n)||"key_background_inner".equals(n)||"key_background_stroke".equals(n))&&l.getDrawable(i) instanceof GradientDrawable)return true;
    }
   }catch(Throwable ignored){}
   // Existing key blur/lighting wraps the native layered key background.
   if(nativeKey(v,l.getDrawable(i),depth+1))return true;
  }
  return false;
 }
 private static boolean within(View v,View panel){
  if(v==panel)return true;
  for(ViewParent p=v.getParent();p instanceof View;p=p.getParent())if(p==panel)return true;
  return false;
 }
 static void sync(boolean enabled,View panel){
  if(!enabled){for(View v:new ArrayList<>(seen.keySet()))if(v!=null)restore(v);return;}
  if(panel==null)return;
  ArrayList<Slot> slots=new ArrayList<>();
  View root=panel.getRootView();
  for(View v:new ArrayList<>(seen.keySet())){
   if(v==null)continue;
   if(!v.isAttachedToWindow()||v.getRootView()!=root||!within(v,panel)){restore(v);continue;}
   if(!v.isShown()||v.getWidth()<=0||v.getHeight()<=0)continue;
   Drawable bg=v.getBackground();
   if(bg instanceof Shape||nativeKey(v,bg))slots.add(new Slot(v));
  }
  // Reference frame (680px panel): letter keys ~60x72, pitch ~68x87.
  // Desired visible gaps at 360dp: ~4.2dp horizontal and ~7.9dp vertical.
  // Subtract native slot gaps so existing Samsung margins are not counted twice.
  int count=0;
  for(Slot a:slots){
   float d=a.v.getResources().getDisplayMetrics().density;
   int targetX=Math.max(1,Math.round(4.2f*d));
   int targetY=Math.max(1,Math.round(7.5f*d));
   int gx=Integer.MAX_VALUE,gy=Integer.MAX_VALUE;
   for(Slot b:slots){
    if(a==b)continue;
    int overlapY=Math.min(a.bottom,b.bottom)-Math.max(a.top,b.top);
    int overlapX=Math.min(a.right,b.right)-Math.max(a.left,b.left);
    int dx=Math.max(b.left-a.right,a.left-b.right);
    int dy=Math.max(b.top-a.bottom,a.top-b.bottom);
    if(overlapY>=Math.min(a.height(),b.height())*0.65f&&dx>=0&&dx<=targetX*3)gx=Math.min(gx,dx);
    if(overlapX>=Math.min(a.width(),b.width())*0.45f&&dy>=0&&dy<=targetY*3)gy=Math.min(gy,dy);
   }
   int x=Math.max(0,Math.round((targetX-(gx==Integer.MAX_VALUE?targetX/3:gx))/2f));
   int y=Math.max(0,Math.round((targetY-(gy==Integer.MAX_VALUE?targetY/3:gy))/2f));
   if(apply(a.v,x,y))count++;
  }
  if(count>0&&!logged){logged=true;android.util.Log.i("GlassBoard","Phase1: "+count+" native keys styled; slot hit areas unchanged");}
 }
 private static final class Slot{
  final View v;final int left,top,right,bottom;
  Slot(View v){this.v=v;int[] p=new int[2];v.getLocationInWindow(p);left=p[0];top=p[1];right=left+v.getWidth();bottom=top+v.getHeight();}
  int width(){return right-left;}int height(){return bottom-top;}
 }
 private static boolean apply(View v,int x,int y){
  try{
   Drawable bg=v.getBackground();
   if(bg instanceof Shape){((Shape)bg).insets(x,y);return true;}
   if(!nativeKey(v,bg))return false;
   Shape shape=new Shape(bg,x,y,v.getResources().getDisplayMetrics().density);
   int l=v.getPaddingLeft(),t=v.getPaddingTop(),r=v.getPaddingRight(),b=v.getPaddingBottom();
   v.setBackground(shape);shape.connect();v.setPadding(l,t,r,b);
   return true;
  }catch(Throwable ignored){return false;}
 }
 static void restore(View v){
  try{
   Drawable bg=v.getBackground();if(!(bg instanceof Shape))return;
   Shape s=(Shape)bg;int l=v.getPaddingLeft(),t=v.getPaddingTop(),r=v.getPaddingRight(),b=v.getPaddingBottom();
   // Only restore our own wrapper, never overwrite a new Samsung background.
   s.disconnect();v.setBackground(s.source);v.setPadding(l,t,r,b);
  }catch(Throwable ignored){}
 }
 private static final class Shape extends Drawable implements Drawable.Callback{
  final Drawable source;final float density;final Rect area=new Rect();final RectF rect=new RectF();final Path clip=new Path();
  int insetX,insetY;float radius;
  Shape(Drawable src,int x,int y,float d){source=src;insetX=x;insetY=y;density=d;}
  void connect(){source.setCallback(this);source.setState(getState());source.setLevel(getLevel());update();}
  void disconnect(){if(source.getCallback()==this)source.setCallback(null);}
  void insets(int x,int y){if(x==insetX&&y==insetY)return;insetX=x;insetY=y;update();invalidateSelf();}
  @Override protected void onBoundsChange(Rect bounds){update();}
  private void update(){
   Rect b=getBounds();
   int x=Math.min(insetX,Math.max(0,(b.width()-1)/4)),y=Math.min(insetY,Math.max(0,(b.height()-1)/4));
   area.set(b.left+x,b.top+y,b.right-x,b.bottom-y);
   rect.set(area);radius=Math.max(0,Math.min(11*density,Math.min(rect.width(),rect.height())*0.25f));
   clip.reset();if(!area.isEmpty())clip.addRoundRect(rect,radius,radius,Path.Direction.CW);
   source.setBounds(area);
  }
  @Override public void draw(Canvas c){if(area.isEmpty())return;int save=c.save();c.clipPath(clip);source.draw(c);c.restoreToCount(save);}
  @Override public void getOutline(Outline o){if(area.isEmpty()){o.setEmpty();return;}float a=0f;try{source.getOutline(o);a=o.getAlpha();}catch(Throwable ignored){}o.setRoundRect(area,radius);o.setAlpha(a);}
  @Override public boolean getPadding(Rect p){return source.getPadding(p);}
  @Override public int getIntrinsicWidth(){return source.getIntrinsicWidth();}
  @Override public int getIntrinsicHeight(){return source.getIntrinsicHeight();}
  @Override public int getMinimumWidth(){return source.getMinimumWidth();}
  @Override public int getMinimumHeight(){return source.getMinimumHeight();}
  @Override public boolean isStateful(){return source.isStateful();}
  @Override protected boolean onStateChange(int[] states){return source.setState(states);}
  @Override protected boolean onLevelChange(int level){return source.setLevel(level);}
  @Override public boolean setVisible(boolean visible,boolean restart){return super.setVisible(visible,restart)|source.setVisible(visible,restart);}
  @Override public void jumpToCurrentState(){source.jumpToCurrentState();}
  @Override public void setHotspot(float x,float y){source.setHotspot(x,y);}
  @Override public void setHotspotBounds(int l,int t,int r,int b){source.setHotspotBounds(l,t,r,b);}
  @Override public void setAlpha(int a){source.setAlpha(a);}
  @Override public int getAlpha(){return source.getAlpha();}
  @Override public void setColorFilter(ColorFilter f){source.setColorFilter(f);}
  @Override public ColorFilter getColorFilter(){return source.getColorFilter();}
  @Override public void setTintList(ColorStateList tint){source.setTintList(tint);}
  @Override public void setTintMode(PorterDuff.Mode mode){source.setTintMode(mode);}
  @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
  @Override public void invalidateDrawable(Drawable who){invalidateSelf();}
  @Override public void scheduleDrawable(Drawable who,Runnable what,long when){scheduleSelf(what,when);}
  @Override public void unscheduleDrawable(Drawable who,Runnable what){unscheduleSelf(what);}
 }
}
