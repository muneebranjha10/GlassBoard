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
import java.util.*;
import de.robv.android.xposed.*;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public final class GlassHook implements IXposedHookLoadPackage {
 private static final String PKG="com.samsung.android.honeyboard";
 private static final String SERVICE=PKG+".service.HoneyBoardService";
 private static final Uri CONFIG=Uri.parse("content://com.s23hype.glassboard.theme/style");
 private static final Map<InputMethodService,Session> sessions=new WeakHashMap<>();
 private static void log(String s){XposedBridge.log("GlassBoard: "+s);}
 public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lp){
  if(!PKG.equals(lp.packageName))return;
  Class<?> c=XposedHelpers.findClassIfExists(SERVICE,lp.classLoader);
  if(c==null){log("HoneyBoardService missing");return;}
  log("loaded "+lp.processName);
  for(String method:new String[]{"onCreateInputView","setInputView","onStartInputView","onWindowShown","onConfigurationChanged","updateViewMessage"}){
   try{int n=XposedBridge.hookAllMethods(c,method,new XC_MethodHook(){
    protected void afterHookedMethod(MethodHookParam p){
     if(p.hasThrowable())return;
     try{
      InputMethodService service=(InputMethodService)p.thisObject;
      Session s=sessions.get(service);
      if(s==null){s=new Session(service);sessions.put(service,s);}
      if(method.equals("onCreateInputView")&&p.getResult() instanceof View)s.input=(View)p.getResult();
      if(method.equals("setInputView")&&p.args.length>0&&p.args[0] instanceof View)s.input=(View)p.args[0];
      if(method.equals("onStartInputView")||method.equals("onWindowShown"))s.visible=true;
      s.start();
     }catch(Throwable e){log(method+": "+e.getClass().getSimpleName());}
    }
   }).size();log(method+" hooks="+n);}catch(Throwable e){log(method+" unavailable");}
  }
  for(String method:new String[]{"onWindowHidden","onDestroy"}){
   try{XposedBridge.hookAllMethods(c,method,new XC_MethodHook(){
    protected void beforeHookedMethod(MethodHookParam p){
     Session s=sessions.get(p.thisObject);
     if(s!=null){s.stop();if(method.equals("onDestroy")){s.close();sessions.remove(p.thisObject);}}
    }
   });}catch(Throwable ignored){}
  }
 }
 private static final class Config {
  final int mode,radius,opacity;final boolean enabled;
  Config(int m,int r,int o,boolean e){mode=Math.max(0,Math.min(2,m));radius=Math.max(0,Math.min(100,r));opacity=Math.max(0,Math.min(75,o));enabled=e;}
  static Config read(Context c){
   try(Cursor cur=c.getContentResolver().query(CONFIG,null,null,null,null)){
    if(cur!=null&&cur.moveToFirst())return new Config(cur.getInt(0),cur.getInt(1),cur.getInt(2),cur.getInt(3)!=0);
   }catch(Throwable ignored){}
   return null;
  }
 }
 private static final class Session {
  final InputMethodService service;final Handler handler=new Handler(Looper.getMainLooper());
  final ContentObserver observer;boolean registered,visible,active,sem;
  View input,decor,panel;Drawable original,installed;
  final Map<View,Drawable> backgrounds=new IdentityHashMap<>();
  final Map<ImageView,Drawable> images=new IdentityHashMap<>();
  int signature=Integer.MIN_VALUE;String last="";
  Config config=new Config(0,30,25,true);
  final Runnable scan=()->refresh();
  final Runnable tick=new Runnable(){public void run(){if(!visible)return;refresh();handler.postDelayed(this,800);}};
  final ViewTreeObserver.OnGlobalLayoutListener layout=()->schedule();
  Session(InputMethodService s){
   service=s;observer=new ContentObserver(handler){public void onChange(boolean self){schedule();}};
   try{s.getContentResolver().registerContentObserver(CONFIG,false,observer);registered=true;}catch(Throwable ignored){}
  }
  void report(String state){if(!state.equals(last)){last=state;log(state);}}
  void start(){
   try{
    Window w=service.getWindow()==null?null:service.getWindow().getWindow();
    View d=w==null?null:w.getDecorView();
    if(d!=decor){detachLayout();restore();decor=d;if(d!=null)d.getViewTreeObserver().addOnGlobalLayoutListener(layout);}
   }catch(Throwable ignored){}
   schedule();
   handler.removeCallbacks(tick);if(visible)handler.postDelayed(tick,500);
  }
  void schedule(){handler.removeCallbacks(scan);handler.postDelayed(scan,50);}
  void detachLayout(){if(decor!=null)try{decor.getViewTreeObserver().removeOnGlobalLayoutListener(layout);}catch(Throwable ignored){}}
  void stop(){visible=false;handler.removeCallbacks(scan);handler.removeCallbacks(tick);restore();}
  void close(){stop();detachLayout();if(registered)try{service.getContentResolver().unregisterContentObserver(observer);}catch(Throwable ignored){}decor=null;input=null;}
  View find(View base,String name){if(base==null)return null;int id=service.getResources().getIdentifier(name,"id",PKG);return id==0?null:base.findViewById(id);}
  boolean usable(View v){return v!=null&&v.isAttachedToWindow()&&v.isShown()&&v.getWidth()>0&&v.getHeight()>0;}
  View choose(){
   // Actual resource names confirmed in the supplied Samsung APK. Locate within the IME window,
   // not its full-screen decor, so the floating panel keeps its own bounds.
   for(View base:new View[]{decor,input}){
    for(String name:new String[]{"layout_honeyboard_inner","layout_honeyboard","keyboard_view_holder_shell","keyboard_view_holder"}){
     View v=find(base,name);if(usable(v))return v;
    }
   }
   return null;
  }
  void refresh(){
   try{
    if(!visible)return;
    Config c=Config.read(service);if(c!=null)config=c;
    if(!config.enabled){restore();report("disabled");return;}
    View v=choose();if(v==null){restore();report("no visible HoneyBoard panel");return;}
    int sig=Objects.hash(config.mode,config.radius,config.opacity,System.identityHashCode(v),v.getWidth(),v.getHeight());
    if(v==panel&&active&&sig==signature&&v.getBackground()==installed){
     clearLayers(v);return;
    }
    restore();panel=v;original=v.getBackground();
    float d=v.getResources().getDisplayMetrics().density;
    int r=Math.min(180,Math.round(config.radius*d*(config.mode==2?1.25f:config.mode==0?0.65f:1f)));
    float corner=18*d;
    Drawable blur=r>0?compositorBlur(v,r,corner):null;
    sem=blur==null&&r>0&&samsungBlur(v,r,corner);
    boolean dark=(v.getResources().getConfiguration().uiMode&0x30)==0x20;
    int rgb=dark?0x101522:0xf0f4fa;
    int a=Math.round(255*config.opacity/100f);if(config.mode==2)a=Math.max(a,75);
    GradientDrawable tint=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{(Math.min(255,a+20)<<24)|rgb,(a<<24)|rgb});
    tint.setCornerRadius(corner);
    if(config.mode==0)tint.setStroke(Math.max(1,Math.round(d)),dark?0x80e0f0ff:0x99ffffff);
    if(config.mode==2)tint.setStroke(Math.max(1,Math.round(d)),0x38ffffff);
    installed=blur==null?tint:new LayerDrawable(new Drawable[]{blur,tint});
    v.setBackground(installed);
    clearLayers(v);
    active=true;signature=sig;
    report("panel="+name(v)+" "+v.getWidth()+"x"+v.getHeight()+" blur="+(blur!=null?"compositor":sem?"Samsung":"unavailable / transparency only")+" settings="+(c!=null?"connected":"defaults"));
   }catch(Throwable e){report("render failure: "+e.getClass().getSimpleName());restore();}
  }
  String name(View v){try{return v.getResources().getResourceEntryName(v.getId());}catch(Throwable e){return v.getClass().getSimpleName();}}
  void clearLayers(View root){
   for(String n:new String[]{"keyboard_background","keyboard_background_image","layout_body_wrapper","layout_body","body_layout","layout_honey_frame"}){
    View v=find(root,n);
    if(v==null||v==root)continue;
    Drawable bg=v.getBackground();
    if(bg!=null){
     if(!backgrounds.containsKey(v))backgrounds.put(v,bg);
     else backgrounds.put(v,bg);
     v.setBackground(null);
    }
    if(n.equals("keyboard_background")&&v instanceof ImageView){
     ImageView im=(ImageView)v;Drawable image=im.getDrawable();
     if(image!=null){images.put(im,image);im.setImageDrawable(null);}
    }
   }
  }
  void restore(){
   if(panel!=null){try{if(sem)clearSamsung(panel);if(panel.getBackground()==installed)panel.setBackground(original);}catch(Throwable ignored){}}
   for(Map.Entry<View,Drawable> e:backgrounds.entrySet())try{if(e.getKey().getBackground()==null)e.getKey().setBackground(e.getValue());}catch(Throwable ignored){}
   for(Map.Entry<ImageView,Drawable> e:images.entrySet())try{if(e.getKey().getDrawable()==null)e.getKey().setImageDrawable(e.getValue());}catch(Throwable ignored){}
   backgrounds.clear();images.clear();panel=null;original=null;installed=null;signature=Integer.MIN_VALUE;active=false;sem=false;
  }
 }
 static Drawable compositorBlur(View v,int radius,float corner){
  try{
   Object root=XposedHelpers.callMethod(v,"getViewRootImpl");
   if(root==null)return null;
   Object blur=XposedHelpers.callMethod(root,"createBackgroundBlurDrawable");
   if(!(blur instanceof Drawable))return null;
   XposedHelpers.callMethod(blur,"setBlurRadius",radius);
   try{XposedHelpers.callMethod(blur,"setCornerRadius",corner);}catch(Throwable e){
    try{XposedHelpers.callMethod(blur,"setCornerRadius",corner,corner,corner,corner);}catch(Throwable ignored){}
   }
   return (Drawable)blur;
  }catch(Throwable e){return null;}
 }
 static boolean samsungBlur(View v,int radius,float corner){
  try{
   Class<?> info=Class.forName("android.view.SemBlurInfo"),builder=Class.forName("android.view.SemBlurInfo$Builder");
   int mode=0;try{mode=info.getField("BLUR_MODE_WINDOW").getInt(null);}catch(Throwable ignored){}
   Object b=builder.getConstructor(int.class).newInstance(mode);
   builder.getMethod("setRadius",int.class).invoke(b,radius);
   try{builder.getMethod("setBackgroundCornerRadius",float.class).invoke(b,corner);}catch(Throwable ignored){}
   XposedHelpers.callMethod(v,"semSetBlurInfo",builder.getMethod("build").invoke(b));
   return true;
  }catch(Throwable e){return false;}
 }
 static void clearSamsung(View v){try{Class<?> c=Class.forName("android.view.SemBlurInfo");XposedHelpers.callMethod(v,"semSetBlurInfo",new Class<?>[]{c},new Object[]{null});}catch(Throwable ignored){}}
}
