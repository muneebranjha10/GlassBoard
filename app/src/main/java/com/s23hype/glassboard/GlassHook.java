package com.s23hype.glassboard;

import android.content.*;
import android.database.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.inputmethodservice.InputMethodService;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.lang.reflect.*;
import java.util.*;
import de.robv.android.xposed.*;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public final class GlassHook implements IXposedHookLoadPackage {
 private static final String PKG="com.samsung.android.honeyboard";
 private static final Uri CONFIG=Uri.parse("content://com.s23hype.glassboard.theme/style");
 private static final String SERVICE=PKG+".service.HoneyBoardService";
 private static final Map<InputMethodService,Session> sessions=new WeakHashMap<>();
 public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lp){
  if(!PKG.equals(lp.packageName))return;
  Class<?> c=XposedHelpers.findClassIfExists(SERVICE,lp.classLoader);
  if(c==null)return;
  hook(c,"onCreateInputView",new XC_MethodHook(){protected void afterHookedMethod(MethodHookParam p){
   if(p.hasThrowable()||!(p.getResult() instanceof View))return;
   try{InputMethodService svc=(InputMethodService)p.thisObject;Session s=session(svc);s.attach((View)p.getResult());}catch(Throwable e){log(e);}
  }});
  for(String name:new String[]{"onStartInputView","onWindowShown","onConfigurationChanged"}){
   hook(c,name,new XC_MethodHook(){protected void afterHookedMethod(MethodHookParam p){if(p.hasThrowable())return;try{Session s=sessions.get((InputMethodService)p.thisObject);if(s!=null)s.schedule();}catch(Throwable e){log(e);}}});
  }
  hook(c,"onDestroy",new XC_MethodHook(){protected void beforeHookedMethod(MethodHookParam p){try{Session s=sessions.remove((InputMethodService)p.thisObject);if(s!=null)s.close();}catch(Throwable e){log(e);}}});
 }
 private static Session session(InputMethodService service){Session s=sessions.get(service);if(s==null){s=new Session(service);sessions.put(service,s);}return s;}
 private static void hook(Class<?> c,String n,XC_MethodHook h){try{XposedBridge.hookAllMethods(c,n,h);}catch(Throwable e){log(e);}}
 private static void log(Throwable e){XposedBridge.log("GlassBoard: "+e.getClass().getSimpleName());}
 private static final class Config {
  final int mode,radius,opacity;final boolean enabled;
  Config(int m,int r,int o,boolean e){mode=Math.max(0,Math.min(2,m));radius=Math.max(0,Math.min(100,r));opacity=Math.max(0,Math.min(75,o));enabled=e;}
  static Config read(Context c){try(Cursor cur=c.getContentResolver().query(CONFIG,null,null,null,null)){if(cur!=null&&cur.moveToFirst())return new Config(cur.getInt(0),cur.getInt(1),cur.getInt(2),cur.getInt(3)!=0);}catch(Throwable ignored){}return new Config(0,30,25,true);}
 }
 private static final class Session {
  final InputMethodService service;final Handler handler=new Handler(Looper.getMainLooper());
  final ContentObserver observer;View root,panel;boolean registered,applied;
  int signature=Integer.MIN_VALUE;Drawable original;final Map<View,Drawable> modified=new WeakHashMap<>();
  final Runnable work=()->apply();
  final View.OnLayoutChangeListener layout=(v,l,t,r,b,ol,ot,or,ob)->{if(l!=ol||t!=ot||r!=or||b!=ob)schedule();};
  Session(InputMethodService s){service=s;observer=new ContentObserver(handler){public void onChange(boolean self){signature=Integer.MIN_VALUE;schedule();}};try{s.getContentResolver().registerContentObserver(CONFIG,false,observer);registered=true;}catch(Throwable ignored){}}
  void attach(View v){if(root!=null){root.removeOnLayoutChangeListener(layout);restore();}root=v;root.addOnLayoutChangeListener(layout);signature=Integer.MIN_VALUE;schedule();}
  void schedule(){handler.removeCallbacks(work);handler.postDelayed(work,48);}
  void close(){handler.removeCallbacks(work);if(root!=null)root.removeOnLayoutChangeListener(layout);restore();if(registered)try{service.getContentResolver().unregisterContentObserver(observer);}catch(Throwable ignored){}root=null;}
  private View find(String name){int id=service.getResources().getIdentifier(name,"id",PKG);return id==0||root==null?null:root.findViewById(id);}
  private View choose(){for(String n:new String[]{"layout_honeyboard_inner","keyboard_layout","keyboard_view_holder_shell","keyboard_view_holder"}){View v=find(n);if(v!=null&&v.getWidth()>0&&v.getHeight()>0&&v.isShown())return v;}return null;}
  void apply(){try{
   if(root==null||!root.isAttachedToWindow())return;
   Config cfg=Config.read(service);View candidate=choose();
   if(!cfg.enabled||candidate==null){restore();return;}
   int sig=Objects.hash(cfg.mode,cfg.radius,cfg.opacity,candidate.getWidth(),candidate.getHeight(),System.identityHashCode(candidate));
   if(panel==candidate&&applied&&signature==sig)return;
   restore();
   panel=candidate;original=panel.getBackground();
   float density=service.getResources().getDisplayMetrics().density;
   int radius=Math.round(cfg.radius*density*(cfg.mode==2?1.35f:cfg.mode==0?0.65f:1f));
   radius=Math.min(180,radius);
   if(radius>0&&!blur(panel,radius,18*density)){restore();return;}
   if(radius==0)clearBlur(panel);
   // Limit modifications to known keyboard panel backgrounds, never touch input or key events.
   int alpha=Math.round(255*cfg.opacity/100f);if(cfg.mode==2)alpha=Math.max(alpha,95);
   GradientDrawable glass=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{Color.argb(alpha,31,42,61),Color.argb(Math.min(210,alpha+18),12,16,24)});
   glass.setCornerRadius(18*density);
   if(cfg.mode==0)glass.setStroke(Math.max(1,Math.round(density)),0x70c9e8ff);
   else if(cfg.mode==2)glass.setStroke(Math.max(1,Math.round(density)),0x30ffffff);
   panel.setBackground(glass);
   for(String n:new String[]{"keyboard_background","keyboard_background_image","keyboard_view_holder_shell","keyboard_view_holder"}){
    View v=find(n);if(v!=null&&v!=panel&&isDescendant(v,panel)&&v.getBackground()!=null){modified.put(v,v.getBackground());v.setBackground(new ColorDrawable(Color.TRANSPARENT));}
   }
   signature=sig;applied=true;
  }catch(Throwable e){log(e);restore();}}
  private boolean isDescendant(View v,View ancestor){for(android.view.ViewParent p=v.getParent();p instanceof View;p=p.getParent())if(p==ancestor)return true;return false;}
  void restore(){if(panel!=null){try{clearBlur(panel);panel.setBackground(original);}catch(Throwable ignored){}}
   for(Map.Entry<View,Drawable> e:modified.entrySet())try{if(e.getKey()!=null)e.getKey().setBackground(e.getValue());}catch(Throwable ignored){}
   modified.clear();panel=null;original=null;applied=false;signature=Integer.MIN_VALUE;}
 }
 private static boolean blur(View v,int radius,float corner){
  try{
   Class<?> info=Class.forName("android.view.SemBlurInfo"), builder=Class.forName("android.view.SemBlurInfo$Builder");
   int mode=0;try{mode=info.getField("BLUR_MODE_WINDOW").getInt(null);}catch(Throwable ignored){}
   Object b=builder.getConstructor(int.class).newInstance(mode);
   builder.getMethod("setRadius",int.class).invoke(b,radius);
   try{builder.getMethod("setBackgroundCornerRadius",float.class).invoke(b,corner);}catch(Throwable ignored){}
   try{builder.getMethod("setBackgroundColor",int.class).invoke(b,Color.TRANSPARENT);}catch(Throwable ignored){}
   Object i=builder.getMethod("build").invoke(b);
   XposedHelpers.callMethod(v,"semSetBlurInfo",i);return true;
  }catch(Throwable e){log(e);return false;}
 }
 private static void clearBlur(View v){try{Class<?> c=Class.forName("android.view.SemBlurInfo");XposedHelpers.callMethod(v,"semSetBlurInfo",new Class<?>[]{c},new Object[]{null});}catch(Throwable ignored){}}
}
