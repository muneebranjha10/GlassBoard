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
 private static volatile Config palette;
 private static final java.util.concurrent.ConcurrentHashMap<Integer,Integer> colorRoles=new java.util.concurrent.ConcurrentHashMap<>();
 private static final java.util.concurrent.atomic.AtomicInteger colorHits=new java.util.concurrent.atomic.AtomicInteger();
 private static final Map<InputMethodService,Session> sessions=new WeakHashMap<>();
 private static void log(String s){android.util.Log.i("GlassBoard",s);XposedBridge.log("GlassBoard: "+s);}
 public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lp){
  if(!PKG.equals(lp.packageName))return;
  Class<?> c=XposedHelpers.findClassIfExists(SERVICE,lp.classLoader);
  if(c==null){log("HoneyBoardService missing");return;}
  log("loaded "+lp.processName);
  installPalette();
  installNumberRow();
  ReferenceLook.install(lp.classLoader,()->{Config c2=palette;return c2!=null&&c2.enabled&&c2.referenceLayout&&c2.mode==3;});
  ReferenceLayout.install(lp.classLoader,()->{Config settings=palette;return settings!=null&&settings.enabled&&settings.referenceLayout;});
  KeyGeometry.install(lp.classLoader,()->{Config settings=palette;return settings!=null&&settings.enabled&&(settings.geometry||settings.referenceLayout);});
  try{hookNearest(c,"onCreate",new XC_MethodHook(){protected void beforeHookedMethod(MethodHookParam p){if(!c.isInstance(p.thisObject))return;try{Config loaded=Config.read((Context)p.thisObject);if(loaded!=null)palette=loaded;}catch(Throwable ignored){}}});}catch(Throwable ignored){}
  for(String method:new String[]{"onCreateInputView","setInputView","onStartInputView","onWindowShown","onConfigurationChanged","updateViewMessage"}){
   try{int n=hookNearest(c,method,new XC_MethodHook(){
    protected void afterHookedMethod(MethodHookParam p){
     if(p.hasThrowable()||!c.isInstance(p.thisObject))return;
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
   });log(method+" hooks="+n);}catch(Throwable e){log(method+" unavailable");}
  }
  for(String method:new String[]{"onWindowHidden","onDestroy"}){
   try{int count=hookNearest(c,method,new XC_MethodHook(){
    protected void beforeHookedMethod(MethodHookParam p){
     if(!c.isInstance(p.thisObject))return;
     try{
      Session session=method.equals("onDestroy")?sessions.remove(p.thisObject):sessions.get(p.thisObject);
      if(session!=null){if(method.equals("onDestroy"))session.close();else session.stop();}
     }catch(Throwable e){log(method+": "+e.getClass().getSimpleName());}
    }
   });log(method+" hooks="+count);}catch(Throwable ignored){}
  }
 }
 // hookAllMethods only sees declared methods. Find the nearest actual implementation
 // and scope inherited hooks back to HoneyBoardService in every callback.
 private static int hookNearest(Class<?> target,String name,XC_MethodHook callback){
  for(Class<?> type=target;type!=null&&InputMethodService.class.isAssignableFrom(type);type=type.getSuperclass()){
   for(java.lang.reflect.Method method:type.getDeclaredMethods()){
    if(name.equals(method.getName()))return XposedBridge.hookAllMethods(type,name,callback).size();
   }
  }
  return 0;
 }
 // Resource names extracted from the supplied HoneyBoard resources.arsc.
 // Only fill / stroke color resources are modified; never glyph colors, input or app content.
 private static int role(android.content.res.Resources res,int id){
  int role=0;
  try{
   if(!PKG.equals(res.getResourcePackageName(id))||!"color".equals(res.getResourceTypeName(id)))return 0;
   Integer cached=colorRoles.get(id);if(cached!=null)return cached;
   String n=res.getResourceEntryName(id);
   if(n.contains("high_contrast"))return 0;
   if(n.matches("(text_key_main_label|function_key_main_label|function_key_main_icon|text_key_secondary_label|function_key_secondary_label)(_[a-z0-9_]+)?"))role=7;
   if(n.matches("(rp_toolbar_icon_bg_color|toolbar_expand_close_icon_background_color|rp_candidate_close_button_bg)(_[a-z0-9_]+)?"))role=5;
   else if(n.matches("(rp_toolbar_background_color|rp_toolbar_expand_background_color|toolbar_background_color|toolbar_expand_background_color|smart_candidate_container_bg_color)(_[a-z0-9_]+)?"))role=6;
   if(n.matches("(keyboard_background|floating_keyboard_border_active_color|text_key_background|function_key_background|number_key_background|phonetic_key_background|shift_key_background|normal_key_background|pressed_key_background|ctrl_key_pressed_background)(_[a-z0-9_]+)?")){
    if(n.contains("image")||n.contains("elevation"))role=0;
    else if(n.contains("stroke")||n.contains("border"))role=3;
    else if(n.startsWith("keyboard_background"))role=1;
    else role=n.contains("pressed")?4:2;
   }
  }catch(Throwable ignored){}
  if(colorRoles.size()<4096)colorRoles.putIfAbsent(id,role);
  return role;
 }
 private static int shade(int color,int role,Config c){
  if((role==5||role==6)&&!c.toolbar)return color;
  if(role==7)return c.mode==3&&Color.alpha(color)>0?(color&0xff000000)|0x28251f:color;
  if(c.mode==3&&Color.alpha(color)>0){switch(role){case 1:return 0x121c1915;case 2:return 0xafd9d3c5;case 3:return color&0xffffff;case 4:return 0xd5f3ead8;case 5:return 0xb5e0d8c6;case 6:return 0x161f1c17;}}
  if(role==3)return color&0xffffff;
  if(Color.alpha(color)==0)return color;
  int a=role==5?(c.mode==2?80:45):role==6?(c.mode==2?35:8):role==1?(c.mode==0?12:c.mode==1?8:40):role==4?115:(c.mode==0?48:c.mode==1?58:90);
  if(role==1)a=Math.round(a*c.opacity/25f);
  return (Math.min(Color.alpha(color),Math.min(255,a))<<24)|(color&0xffffff);
 }
 private static void installPalette(){
  try{
   XC_MethodHook colorHook=new XC_MethodHook(){
    protected void afterHookedMethod(MethodHookParam p){
     Config c=palette;
     if(c==null||!c.enabled||p.hasThrowable()||p.args.length==0||!(p.args[0] instanceof Integer))return;
     int role=role((android.content.res.Resources)p.thisObject,(Integer)p.args[0]);
     if(role==0)return;
     Object result=p.getResult();
     if(result instanceof Integer){p.setResult(shade((Integer)result,role,c));colorHits.incrementAndGet();}
     else if(result instanceof android.content.res.ColorStateList){
      android.content.res.ColorStateList list=(android.content.res.ColorStateList)result;
      if(!list.isStateful()){p.setResult(android.content.res.ColorStateList.valueOf(shade(list.getDefaultColor(),role,c)));colorHits.incrementAndGet();}
      else if(android.os.Build.VERSION.SDK_INT>=31){
       // Preserve selector states and their ordering.
       try{
        int[][] states=(int[][])XposedHelpers.callMethod(list,"getStates");
        int[] colors=((int[])XposedHelpers.callMethod(list,"getColors")).clone();
        for(int i=0;i<colors.length;i++)colors[i]=shade(colors[i],role,c);
        p.setResult(new android.content.res.ColorStateList(states,colors));colorHits.incrementAndGet();
       }catch(Throwable ignored){}
      }
     }
    }
   };
   XposedBridge.hookAllMethods(android.content.res.Resources.class,"getColor",colorHook);
   XposedBridge.hookAllMethods(android.content.res.Resources.class,"getColorStateList",colorHook);
   XposedBridge.hookAllMethods(android.content.res.Resources.class,"getValue",new XC_MethodHook(){
    protected void afterHookedMethod(MethodHookParam p){
     Config c=palette;if(c==null||!c.enabled||p.hasThrowable()||p.args.length<2||!(p.args[0] instanceof Integer)||!(p.args[1] instanceof android.util.TypedValue))return;
     int role=role((android.content.res.Resources)p.thisObject,(Integer)p.args[0]);if(role==0)return;
     android.util.TypedValue v=(android.util.TypedValue)p.args[1];
     if(v.type>=android.util.TypedValue.TYPE_FIRST_COLOR_INT&&v.type<=android.util.TypedValue.TYPE_LAST_COLOR_INT){v.data=shade(v.data,role,c);colorHits.incrementAndGet();}
    }
   });
   log("Samsung theme palette hooks installed");
  }catch(Throwable e){log("palette hooks: "+e.getClass().getSimpleName());}
 }
 private static void installNumberRow(){
  try{
   Class<?> sp=XposedHelpers.findClass("android.app.SharedPreferencesImpl",null);
   XposedHelpers.findAndHookMethod(sp,"getBoolean",String.class,boolean.class,new XC_MethodHook(){
    protected void afterHookedMethod(MethodHookParam p){
     Config c=palette;
     if(c!=null&&c.enabled&&(c.hideNumbers||c.referenceLayout)&&!p.hasThrowable()&&"SETTINGS_DEFAULT_USE_ADDTO_NUMBER_KEY_FIRST_LINE".equals(p.args[0]))p.setResult(false);
    }
   });
   log("native number-row preference override installed");
  }catch(Throwable e){log("number-row hook unavailable: "+e.getClass().getSimpleName());}
 }
 private static final class Config {
  final int mode,radius,opacity,optics,keyRadius;final boolean enabled,toolbar,keyBlur,hideNumbers,geometry,referenceLayout,iosFont,iosEmoji;
  Config(int m,int r,int o,boolean e){this(m,r,o,e,0,true,false,18,false,false,false,false,false);}
  Config(int m,int r,int o,boolean e,int optical,boolean bar,boolean kb,int kr,boolean hn,boolean geo,boolean layout,boolean font,boolean emoji){mode=Math.max(0,Math.min(3,m));radius=Math.max(0,Math.min(100,r));opacity=Math.max(0,Math.min(75,o));enabled=e;optics=Math.max(0,Math.min(100,optical));toolbar=bar;keyBlur=kb;keyRadius=Math.max(0,Math.min(50,kr));hideNumbers=hn;geometry=geo;referenceLayout=layout;iosFont=font;iosEmoji=emoji;}
  static Config read(Context c){
   try(Cursor cur=c.getContentResolver().query(CONFIG,null,null,null,null)){
    if(cur!=null&&cur.moveToFirst())return new Config(cur.getInt(0),cur.getInt(1),cur.getInt(2),cur.getInt(3)!=0,cur.getColumnCount()>4?cur.getInt(4):0,cur.getColumnCount()<=5||cur.getInt(5)!=0,cur.getColumnCount()>6&&cur.getInt(6)!=0,cur.getColumnCount()>7?cur.getInt(7):18,cur.getColumnCount()>8&&cur.getInt(8)!=0,cur.getColumnCount()>9&&cur.getInt(9)!=0,cur.getColumnCount()>10&&cur.getInt(10)!=0,cur.getColumnCount()>11&&cur.getInt(11)!=0,cur.getColumnCount()>12&&cur.getInt(12)!=0);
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
  final Map<View,Drawable> toolbarOriginal=new IdentityHashMap<>();
  final Map<View,Drawable> toolbarReplacement=new IdentityHashMap<>();
  final Map<ImageView,Drawable> images=new IdentityHashMap<>();
  int signature=Integer.MIN_VALUE;String last="";boolean shaderFailed; int keyRegions;
  final Set<View> blurredKeys=Collections.newSetFromMap(new WeakHashMap<View,Boolean>());
  Config config=palette!=null?palette:new Config(0,30,25,false);
  final Runnable scan=()->refresh();
  final Runnable tick=new Runnable(){public void run(){if(!visible)return;refresh();handler.postDelayed(this,1500);}};
  final ViewTreeObserver.OnGlobalLayoutListener layout=()->schedule();
  Session(InputMethodService s){
   service=s;observer=new ContentObserver(handler){public void onChange(boolean self){reloadConfig();schedule();}};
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
  void reloadConfig(){Config loaded=Config.read(service);if(loaded!=null){config=loaded;palette=loaded;}}
  void schedule(){handler.removeCallbacks(scan);if(visible)handler.postDelayed(scan,50);}
  void detachLayout(){if(decor!=null)try{decor.getViewTreeObserver().removeOnGlobalLayoutListener(layout);}catch(Throwable ignored){}}
  void stop(){visible=false;handler.removeCallbacks(scan);handler.removeCallbacks(tick);try{NativeTypography.sync(null,false,false);ReferenceLook.sync(null,false);}catch(Throwable ignored){}restore();}
  void close(){try{stop();}finally{detachLayout();if(registered)try{service.getContentResolver().unregisterContentObserver(observer);}catch(Throwable ignored){}registered=false;decor=null;input=null;}}
  View find(View base,String name){if(base==null)return null;int id=service.getResources().getIdentifier(name,"id",PKG);return id==0?null:base.findViewById(id);}
  boolean usable(View v){return v!=null&&v.isAttachedToWindow()&&v.isShown()&&v.getWidth()>0&&v.getHeight()>0;}
  View choose(){
   // Actual resource names confirmed in the supplied Samsung APK. Locate within the IME window,
   // not its full-screen decor, so the floating panel keeps its own bounds.
   for(View base:new View[]{decor,input}){
    for(String name:new String[]{"layout_honeyboard_inner","keyboard_view_holder_shell","layout_honeyboard","keyboard_view_holder"}){
     View v=find(base,name);if(usable(v))return v;
    }
   }
   return null;
  }
  void refresh(){
   try{
    if(!visible)return;
    Config c=Config.read(service);if(c!=null){config=c;palette=c;}
    // A typography failure must never tear down a working blur surface.
    try{NativeTypography.sync(decor,config.enabled&&config.iosFont&&!(config.referenceLayout&&config.mode==3),config.enabled&&config.iosEmoji);ReferenceLook.sync(decor,config.enabled&&config.referenceLayout&&config.mode==3);}catch(Throwable e){log("typography fallback: "+e.getClass().getSimpleName());}
    if(!config.enabled){KeyGeometry.sync(false,null);restore();report("disabled; restart keyboard to reload cached stock colors");return;}
    View v=choose();if(v==null){restore();report("no visible HoneyBoard panel");return;}
    if(!config.geometry&&!config.referenceLayout)KeyGeometry.sync(false,null);
    int sig=Objects.hash(config.mode,config.radius,config.opacity,config.optics,config.toolbar,config.keyBlur,config.keyRadius,config.hideNumbers,config.geometry,config.referenceLayout,System.identityHashCode(v),v.getWidth(),v.getHeight());
    if(v==panel&&active&&sig==signature&&v.getBackground()==installed){
     pruneLayers();clearLayers(v);shadeKeys(v,v);styleToolbar(v);KeyGeometry.sync(config.geometry||config.referenceLayout,v);report("active panel="+name(v)+" paletteHits="+colorHits.get()+" keys="+keys.size()+" keyBlurRegions="+keyRegions+" layers="+backgrounds.size()+" crossWindowBlur="+crossWindow());return;
    }
    restore();panel=v;original=v.getBackground();
    prepareWindow();
    float d=v.getResources().getDisplayMetrics().density;
    int r=Math.min(180,Math.round(config.radius*d*(config.mode==2?1.25f:config.mode==0?0.65f:config.mode==3?0.40f:1f)));
    float corner=(config.mode==3?24:18)*d;
    Drawable blur=r>0?compositorBlur(v,r,corner):null;
    sem=blur==null&&r>0&&samsungBlur(v,r,corner);
    boolean dark=(v.getResources().getConfiguration().uiMode&0x30)==0x20;
    int rgb=config.mode==3?0x211c16:dark?0x101522:0xf0f4fa;
    int a=Math.round(255*config.opacity/100f*(config.mode==3?(config.referenceLayout?0.85f:0.30f):config.mode==0?0.35f:config.mode==1?0.22f:0.65f));
    GradientDrawable tint=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{(Math.min(255,a+(config.mode==0?12:3))<<24)|rgb,(a<<24)|rgb});
    tint.setCornerRadius(corner);
    if(config.referenceLayout&&config.mode==3)tint.setStroke(Math.max(1,Math.round(0.7f*d)),0x70e2d9c4);
    installed=blur==null?tint:new LayerDrawable(new Drawable[]{blur,tint});
    installed=withOptics(installed,corner, false);
    int pl=v.getPaddingLeft(),pt=v.getPaddingTop(),pr=v.getPaddingRight(),pb=v.getPaddingBottom();
    v.setBackground(installed);v.setPadding(pl,pt,pr,pb);
    clearLayers(v);shadeKeys(v,v);styleToolbar(v);KeyGeometry.sync(config.geometry||config.referenceLayout,v);
    active=true;signature=sig;
    report("panel="+name(v)+" "+v.getWidth()+"x"+v.getHeight()+" blur="+(blur!=null?"compositor":sem?"Samsung":"unavailable / transparency only")+" crossWindowBlur="+crossWindow()+" paletteHits="+colorHits.get()+" toolbar="+toolbarOriginal.size()+" optics="+config.optics+" keyBlurRegions="+keyRegions+" translucentKeys="+keys.size()+" clearedLayers="+backgrounds.size()+" settings="+(c!=null?"connected":"defaults"));
   }catch(Throwable e){report("render failure: "+e.getClass().getSimpleName());restore();}
  }
  // Drop replaced or detached layers so switching layouts cannot retain old keyboards
  // or exhaust the 64-region cap. Restore only drawables still owned by this session.
  void pruneLayers(){
   prune(backgrounds,replacements,false);
   prune(keys,keyReplacements,true);
   prune(toolbarOriginal,toolbarReplacement,false);
   blurredKeys.removeIf(v->!v.isAttachedToWindow()||!keyReplacements.containsKey(v));
   keyRegions=blurredKeys.size();
   for(ImageView v:new ArrayList<>(images.keySet()))if(!v.isAttachedToWindow()||v.getRootView()!=decor){
    try{if(v.getDrawable()==null)v.setImageDrawable(images.get(v));}catch(Throwable ignored){}images.remove(v);
   }
  }
  void prune(Map<View,Drawable> old,Map<View,Drawable> owned,boolean key){
   for(View v:new ArrayList<>(owned.keySet())){
    boolean detached=!v.isAttachedToWindow()||v.getRootView()!=decor;
    Drawable current=key?KeyGeometry.unwrap(v.getBackground()):v.getBackground();
    if(!detached&&current==owned.get(v))continue;
    if(detached&&current==owned.get(v))try{if(key)KeyGeometry.restore(v);restoreBackground(v,old.get(v));}catch(Throwable ignored){}
    owned.remove(v);old.remove(v);
   }
  }
  void restoreBackground(View v,Drawable d){int l=v.getPaddingLeft(),t=v.getPaddingTop(),r=v.getPaddingRight(),b=v.getPaddingBottom();v.setBackground(d);v.setPadding(l,t,r,b);}
  String crossWindow(){try{WindowManager wm=(WindowManager)service.getSystemService(Context.WINDOW_SERVICE);return String.valueOf(wm.isCrossWindowBlurEnabled());}catch(Throwable e){return "unknown";}}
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
    boolean safe=!KeyGeometry.isKey(node)&&(node instanceof ViewGroup||n.contains("background")||n.contains("body")||n.contains("holder")||n.contains("toolbar"));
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
   if(bg==null||bg==replacements.get(v)||bg==toolbarReplacement.get(v)||bg==keyReplacements.get(v)||bg instanceof RippleDrawable)return;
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
   // HoneyBoard KeyViewBinding.keyView is a ConstraintLayout, not a leaf button.
   boolean trackedKey=KeyGeometry.isKey(node);
   boolean reference=config.referenceLayout&&config.mode==3&&trackedKey;
   boolean boundKey=trackedKey&&(reference||KeyGeometry.nativeKey(node,node.getBackground()));
   if(node!=root&&usable(node)&&(!(node instanceof ViewGroup)||boundKey)&&!(node instanceof EditText)){
    String n=name(node).toLowerCase(java.util.Locale.ROOT);
    String cl=node.getClass().getSimpleName().toLowerCase(java.util.Locale.ROOT);
    float d=node.getResources().getDisplayMetrics().density;
    boolean size=node.getWidth()>=18*d&&node.getWidth()<root.getWidth()*0.72f&&node.getHeight()>=23*d&&node.getHeight()<=root.getHeight()*0.35f;
    boolean toolbarLike=n.contains("toolbar")||n.contains("candidate")||n.contains("suggestion");
    boolean isKey=boundKey||(!trackedKey&&!toolbarLike&&(n.contains("key")||cl.contains("keyview")));
    boolean realKey=boundKey||((n.contains("key")||cl.contains("keyview"))&&!n.contains("toolbar")&&!n.contains("candidate")&&!n.contains("suggestion"));
    Drawable bg=node.getBackground();
    if(size&&isKey&&(bg!=null||reference)&&(!keyReplacements.containsKey(node)||KeyGeometry.unwrap(bg)!=keyReplacements.get(node))&&!KeyGeometry.isWrapped(bg)&&!replacements.containsKey(node)&&!toolbarReplacement.containsKey(node)){
     try{
      Drawable.ConstantState cs=bg==null?null:bg.getConstantState();
      if(reference||cs!=null){
       // The registered native binding is the authority. Reference keys do not
       // depend on cached Samsung color resources or drawable layer IDs.
       Drawable copy=reference?ReferenceLook.surface(node,ReferenceLook.isSearchKey(node)):cs.newDrawable(node.getResources()).mutate();
       if(bg!=null){copy.setState(bg.getState());copy.setLevel(bg.getLevel());}
       if(!reference)copy.setAlpha(config.keyBlur&&realKey?55:config.mode==3?220:config.mode==0?80:config.mode==1?105:145);
       float corner=Math.min((config.mode==3?9:10)*d,node.getHeight()*0.32f);
       Drawable surface=copy;
       // Limit compositor regions; native canvas-drawn keys still show the shared live backdrop.
       if(config.keyBlur&&realKey&&config.keyRadius>0&&(blurredKeys.contains(node)||blurredKeys.size()<64)){
        Drawable blur=compositorBlur(node,Math.min(100,Math.round(config.keyRadius*d)),corner);
        if(blur!=null){surface=new LayerDrawable(new Drawable[]{blur,copy});blurredKeys.add(node);keyRegions=blurredKeys.size();}
       }
       Drawable styled=withOptics(surface,corner,true);
       keys.put(node,bg);keyReplacements.put(node,styled);
       int l=node.getPaddingLeft(),t=node.getPaddingTop(),r=node.getPaddingRight(),b=node.getPaddingBottom();
       node.setBackground(styled);node.setPadding(l,t,r,b);
      }
     }catch(Throwable ignored){}
    }
   }
   // A bound key owns its background; do not restyle its label or icon children.
   if(!trackedKey&&node instanceof ViewGroup){ViewGroup g=(ViewGroup)node;for(int i=0;i<g.getChildCount();i++)shadeKeys(root,g.getChildAt(i));}
  }
  Drawable withOptics(Drawable base,float corner,boolean key){
   if((config.mode!=0&&config.mode!=3)||config.optics==0||Build.VERSION.SDK_INT<33||shaderFailed)return base;
   try{return new LayerDrawable(new Drawable[]{base,new OpticalLighting(corner,config.optics/100f,key)});}
   catch(Throwable e){shaderFailed=true;report("optical shader unavailable: "+e.getClass().getSimpleName());return base;}
  }
  boolean inside(View v,View ancestor){
   for(ViewParent p=v.getParent();p instanceof View;p=p.getParent())if(p==ancestor)return true;
   return false;
  }
  void setToolbarBackground(View v,Drawable d){
   if(v.getBackground()==toolbarReplacement.get(v)&&toolbarReplacement.containsKey(v))return;
   toolbarOriginal.put(v,v.getBackground());toolbarReplacement.put(v,d);
   int l=v.getPaddingLeft(),t=v.getPaddingTop(),r=v.getPaddingRight(),b=v.getPaddingBottom();
   v.setBackground(d);v.setPadding(l,t,r,b);
  }
  void styleToolbar(View root){
   if(!config.toolbar||decor==null)return;
   // These IDs are in HoneyBoard resources. Draw one shared backdrop for a toolbar
   // outside the main panel, and keep all icon glyphs untouched.
   View bar=null;
   for(String id:new String[]{"toolbar_background_layout","toolbar_container","toolbar_button_container","candidate_container"}){
    View v=find(decor,id);if(!usable(v)||v==root||inside(root,v))continue;
    if(v.getWidth()<root.getWidth()*0.5f||v.getHeight()>root.getHeight()*0.45f)continue;
    bar=v;break;
   }
   if(bar!=null&&!inside(bar,root)){
    int[] a=new int[2],b=new int[2];root.getLocationInWindow(a);bar.getLocationInWindow(b);
    boolean near=b[0]<a[0]+root.getWidth()&&b[0]+bar.getWidth()>a[0]&&Math.abs((b[1]+bar.getHeight())-a[1])<bar.getHeight()*2;
    if(near&&!toolbarReplacement.containsKey(bar)){
     float d=bar.getResources().getDisplayMetrics().density;
     Drawable blur=config.radius>0?compositorBlur(bar,Math.min(180,Math.round(config.radius*d)),12*d):null;
     GradientDrawable tint=new GradientDrawable();tint.setColor(0x15181820);tint.setCornerRadius(12*d);
     setToolbarBackground(bar,withOptics(blur==null?tint:new LayerDrawable(new Drawable[]{blur,tint}),12*d,false));
    }
   }
   if(bar!=null)styleToolbarIcons(bar);
  }
  void styleToolbarIcons(View v){
   if(!usable(v))return;
   String n=name(v);
   boolean icon=n.equals("toolbar_main_button")||n.equals("toolbar_emoji_button")||n.equals("toolbar_language_change_button")||n.equals("toolbar_backspace_button")||n.equals("toolbar_keyboard_button")||n.equals("toolbar_item_container")||n.equals("candidate_close_button")||n.equals("candidate_expand_button")||n.equals("suggestion_icon_button");
   Drawable bg=v.getBackground();
   if(icon&&!toolbarReplacement.containsKey(v)&&!keys.containsKey(v)&&!replacements.containsKey(v)&&bg!=null&&bg.getConstantState()!=null){
    float d=v.getResources().getDisplayMetrics().density;
    if(v.getWidth()<=100*d&&v.getHeight()<=80*d){
     try{
      Drawable copy=bg.getConstantState().newDrawable(v.getResources()).mutate();copy.setAlpha(config.mode==3?205:config.mode==2?140:85);
      setToolbarBackground(v,withOptics(copy,Math.min(v.getWidth(),v.getHeight())*0.4f,true));
     }catch(Throwable ignored){}
    }
   }
   if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++)styleToolbarIcons(g.getChildAt(i));}
  }
  void restore(){
   // Geometry is the outermost wrapper; detach it before restoring the underlying glass layers.
   KeyGeometry.sync(false,null);
   for(Map.Entry<View,Drawable> e:toolbarOriginal.entrySet())try{
    View v=e.getKey();if(v.getBackground()==toolbarReplacement.get(v)){
     int l=v.getPaddingLeft(),t=v.getPaddingTop(),r=v.getPaddingRight(),b=v.getPaddingBottom();v.setBackground(e.getValue());v.setPadding(l,t,r,b);
    }
   }catch(Throwable ignored){}
   toolbarOriginal.clear();toolbarReplacement.clear();
   for(Map.Entry<View,Drawable> e:keys.entrySet())try{View v=e.getKey();if(v.getBackground()==keyReplacements.get(v)){int l=v.getPaddingLeft(),t=v.getPaddingTop(),r=v.getPaddingRight(),b=v.getPaddingBottom();v.setBackground(e.getValue());v.setPadding(l,t,r,b);}}catch(Throwable ignored){}
   keys.clear();keyReplacements.clear();blurredKeys.clear();keyRegions=0;
   if(formatChanged&&glassWindow!=null)try{if(glassWindow.getAttributes().format==PixelFormat.TRANSLUCENT)glassWindow.setFormat(stockFormat);}catch(Throwable ignored){}
   glassWindow=null;formatChanged=false;
   if(panel!=null){try{if(sem)clearSamsung(panel);if(panel.getBackground()==installed)restoreBackground(panel,original);}catch(Throwable ignored){}}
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
   try{XposedHelpers.callMethod(blur,"setAlpha",255);}catch(Throwable ignored){}
   try{XposedHelpers.callMethod(blur,"setCornerRadius",corner,corner,corner,corner);}catch(Throwable e){try{XposedHelpers.callMethod(blur,"setCornerRadius",corner);}catch(Throwable ignored){}}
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
