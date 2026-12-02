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
 private static void log(String s){android.util.Log.i("GlassBoard",s);XposedBridge.log("GlassBoard: "+s);}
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
  View input,decor,panel;Drawable original,installed; Window glassWindow; int stockFormat; boolean formatChanged;
  final Map<View,Drawable> backgrounds=new IdentityHashMap<>();
  final Map<View,Drawable> replacements=new IdentityHashMap<>();
  final Map<View,Drawable> keys=new IdentityHashMap<>();
  final Map<View,Drawable> keyReplacements=new IdentityHashMap<>();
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
    for(String name:new String[]{"keyboard_view_holder_shell","layout_honeyboard_inner","layout_honeyboard","keyboard_view_holder"}){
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
     clearLayers(v);shadeKeys(v,v);return;
    }
    restore();panel=v;original=v.getBackground();
    prepareWindow();
    float d=v.getResources().getDisplayMetrics().density;
    int r=Math.min(180,Math.round(config.radius*d*(config.mode==2?1.25f:config.mode==0?0.65f:1f)));
    float corner=18*d;
    Drawable blur=r>0?compositorBlur(v,r,corner):null;
    sem=blur==null&&r>0&&samsungBlur(v,r,corner);
    boolean dark=(v.getResources().getConfiguration().uiMode&0x30)==0x20;
    int rgb=dark?0x101522:0xf0f4fa;
    int a=Math.round(255*config.opacity/100f*(config.mode==0?0.35f:config.mode==1?0.22f:0.65f));
    GradientDrawable tint=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{(Math.min(255,a+(config.mode==0?12:3))<<24)|rgb,(a<<24)|rgb});
    tint.setCornerRadius(corner);
    installed=blur==null?tint:new LayerDrawable(new Drawable[]{blur,tint});
    int pl=v.getPaddingLeft(),pt=v.getPaddingTop(),pr=v.getPaddingRight(),pb=v.getPaddingBottom();
    v.setBackground(installed);v.setPadding(pl,pt,pr,pb);
    clearLayers(v);shadeKeys(v,v);
    active=true;signature=sig;
    report("panel="+name(v)+" "+v.getWidth()+"x"+v.getHeight()+" blur="+(blur!=null?"compositor":sem?"Samsung":"unavailable / transparency only")+" translucentKeys="+keys.size()+" clearedLayers="+backgrounds.size()+" settings="+(c!=null?"connected":"defaults"));
   }catch(Throwable e){report("render failure: "+e.getClass().getSimpleName());restore();}
  }
  String name(View v){try{return v.getResources().getResourceEntryName(v.getId());}catch(Throwable e){return v.getClass().getSimpleName();}}
  void clearLayers(View root){
   // Walk visible structural layers instead of assuming backgrounds are direct children.
   strip(root,root);
   for(ViewParent p=root.getParent();p instanceof View;p=p.getParent()){
    View parent=(View)p;
    if(parent==decor||parent.getWidth()>root.getWidth()*1.25f||parent.getHeight()>root.getHeight()*1.35f)break;
    if(parent.getWidth()>=root.getWidth()*0.9f&&parent.getHeight()>=root.getHeight()*0.8f)stripFill(parent);
   }

   for(String n:new String[]{"keyboard_background","keyboard_background_image","layout_body_wrapper","layout_body","body_layout","layout_honey_frame"}){
    View v=find(root,n);
    if(v==null||v==root)continue;
    Drawable bg=v.getBackground();
    if(bg!=null){
     if(!replacements.containsKey(v)||bg!=replacements.get(v))stripFill(v);
    }
    if(n.equals("keyboard_background")&&v instanceof ImageView){
     ImageView im=(ImageView)v;Drawable image=im.getDrawable();
     if(image!=null){images.put(im,image);im.setImageDrawable(null);}
    }
   }
  }
  void strip(View root,View node){
   if(node!=root&&usable(node)){
    String n=name(node).toLowerCase(java.util.Locale.ROOT);
    boolean large=node.getWidth()>=root.getWidth()*0.72f&&node.getHeight()>=root.getHeight()*0.10f;
    boolean safe=node instanceof ViewGroup||n.contains("background")||n.contains("body")||n.contains("holder")||n.contains("toolbar");
    if(large&&safe&&!(node instanceof android.widget.EditText)){
     stripFill(node);
     if(node instanceof ImageView&&n.contains("background")){
      ImageView im=(ImageView)node;
      if(im.getDrawable()!=null){images.put(im,im.getDrawable());im.setImageDrawable(null);}
     }
    }
   }
   if(node instanceof ViewGroup){ViewGroup g=(ViewGroup)node;for(int i=0;i<g.getChildCount();i++)strip(root,g.getChildAt(i));}
  }
  void stripFill(View v){
   Drawable bg=v.getBackground();
   if(bg==null||bg==replacements.get(v)||bg instanceof RippleDrawable)return;
   backgrounds.put(v,bg);
   // Preserve the background's padding: replacing it must not change keyboard geometry.
   int l=v.getPaddingLeft(),t=v.getPaddingTop(),r=v.getPaddingRight(),b=v.getPaddingBottom();
   ColorDrawable clear=new ColorDrawable(Color.TRANSPARENT);
   replacements.put(v,clear);v.setBackground(clear);v.setPadding(l,t,r,b);
  }
  void prepareWindow(){
   try{
    Window w=service.getWindow()==null?null:service.getWindow().getWindow();
    if(w!=null){glassWindow=w;stockFormat=w.getAttributes().format;if(stockFormat!=PixelFormat.TRANSLUCENT){w.setFormat(PixelFormat.TRANSLUCENT);formatChanged=true;}}
    // Remove only the stock IME window fill; never alter app windows or touch regions.
    if(decor!=null&&decor!=panel)stripFill(decor);
   }catch(Throwable ignored){}
  }
  void shadeKeys(View root,View node){
   if(node!=root&&usable(node)&&!(node instanceof ViewGroup)&&!(node instanceof EditText)){
    String n=name(node).toLowerCase(java.util.Locale.ROOT);
    String cl=node.getClass().getSimpleName().toLowerCase(java.util.Locale.ROOT);
    float d=node.getResources().getDisplayMetrics().density;
    boolean size=node.getWidth()>=18*d&&node.getWidth()<root.getWidth()*0.72f&&node.getHeight()>=23*d&&node.getHeight()<=root.getHeight()*0.35f;
    boolean isKey=n.contains("key")||cl.contains("keyview")||node instanceof TextView;
    Drawable bg=node.getBackground();
    if(size&&isKey&&bg!=null&&bg!=keyReplacements.get(node)&&!replacements.containsKey(node)){
     try{
      Drawable.ConstantState cs=bg.getConstantState();
      if(cs!=null){
       Drawable copy=cs.newDrawable(node.getResources()).mutate();
       copy.setState(bg.getState());copy.setLevel(bg.getLevel());
       copy.setAlpha(config.mode==0?80:config.mode==1?105:145);
       keys.put(node,bg);keyReplacements.put(node,copy);
       int l=node.getPaddingLeft(),t=node.getPaddingTop(),r=node.getPaddingRight(),b=node.getPaddingBottom();
       node.setBackground(copy);node.setPadding(l,t,r,b);
      }
     }catch(Throwable ignored){}
    }
   }
   if(node instanceof ViewGroup){ViewGroup g=(ViewGroup)node;for(int i=0;i<g.getChildCount();i++)shadeKeys(root,g.getChildAt(i));}
  }
  void restore(){
   for(Map.Entry<View,Drawable> e:keys.entrySet())try{View v=e.getKey();if(v.getBackground()==keyReplacements.get(v)){int l=v.getPaddingLeft(),t=v.getPaddingTop(),r=v.getPaddingRight(),b=v.getPaddingBottom();v.setBackground(e.getValue());v.setPadding(l,t,r,b);}}catch(Throwable ignored){}
   keys.clear();keyReplacements.clear();
   if(formatChanged&&glassWindow!=null)try{if(glassWindow.getAttributes().format==PixelFormat.TRANSLUCENT)glassWindow.setFormat(stockFormat);}catch(Throwable ignored){}
   glassWindow=null;formatChanged=false;
   if(panel!=null){try{if(sem)clearSamsung(panel);if(panel.getBackground()==installed)panel.setBackground(original);}catch(Throwable ignored){}}
   for(Map.Entry<View,Drawable> e:backgrounds.entrySet())try{if(e.getKey().getBackground()==replacements.get(e.getKey())){View v=e.getKey();int l=v.getPaddingLeft(),t=v.getPaddingTop(),r=v.getPaddingRight(),b=v.getPaddingBottom();v.setBackground(e.getValue());v.setPadding(l,t,r,b);}}catch(Throwable ignored){}
   for(Map.Entry<ImageView,Drawable> e:images.entrySet())try{if(e.getKey().getDrawable()==null)e.getKey().setImageDrawable(e.getValue());}catch(Throwable ignored){}
   backgrounds.clear();replacements.clear();images.clear();panel=null;original=null;installed=null;signature=Integer.MIN_VALUE;active=false;sem=false;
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
