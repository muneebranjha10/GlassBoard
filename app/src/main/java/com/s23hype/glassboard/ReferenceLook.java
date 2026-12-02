package com.s23hype.glassboard;

import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.ImageView;
import android.util.TypedValue;
import de.robv.android.xposed.*;
import java.util.*;

final class ReferenceLook {
 private static final String P="com.samsung.android.honeyboard";
 private static final String LABEL=P+".textboard.keyboard.presenter.viewmodel.keylabel.";
 private static Typeface light;
 private static Class<?> main,secondary,tertiary;
 private static final WeakHashMap<TextView,Object> labels=new WeakHashMap<>();
 private static final WeakHashMap<TextView,LabelState> originals=new WeakHashMap<>();
 private static final WeakHashMap<ImageView,Drawable> oldIcons=new WeakHashMap<>();
 private static final WeakHashMap<ImageView,Drawable> ourIcons=new WeakHashMap<>();
 private static boolean logged;
 static void install(ClassLoader cl,KeyGeometry.Enabled enabled){
  try{
   Class<?> binding=XposedHelpers.findClass(P+".textboard.databinding.KeyLabelViewBindingImpl",cl);
   main=XposedHelpers.findClass(LABEL+"MainKeyLabelViewModel",cl);
   secondary=XposedHelpers.findClass(LABEL+"SecondaryKeyLabelViewModel",cl);
   tertiary=XposedHelpers.findClass(LABEL+"TertiaryKeyLabelViewModel",cl);
   XposedHelpers.findAndHookMethod(binding,"executeBindings",new XC_MethodHook(){
    @Override protected void beforeHookedMethod(MethodHookParam p){
     try{Object raw=XposedHelpers.getObjectField(p.thisObject,"keyLabelView");if(raw instanceof TextView)restoreLabel((TextView)raw);}catch(Throwable ignored){}
    }
    @Override protected void afterHookedMethod(MethodHookParam p){
     if(p.hasThrowable())return;
     try{
      Object vm=XposedHelpers.callMethod(p.thisObject,"getViewModel");
      Object raw=XposedHelpers.getObjectField(p.thisObject,"keyLabelView");
      if(vm==null||!(raw instanceof TextView))return;
      TextView v=(TextView)raw;labels.put(v,vm);
      if(enabled.get())applyLabel(v,vm);
     }catch(Throwable ignored){}
    }
   });
   android.util.Log.i("GlassBoard","Reference label binding installed");
  }catch(Throwable e){android.util.Log.i("GlassBoard","Reference label binding unavailable: "+e.getClass().getSimpleName());}
  try{
   Class<?> binding=XposedHelpers.findClass(P+".textboard.databinding.KeyIconViewBindingImpl",cl);
   Class<?> mainIcon=XposedHelpers.findClass(P+".textboard.keyboard.presenter.viewmodel.keyicon.MainKeyIconViewModel",cl);
   XposedHelpers.findAndHookMethod(binding,"executeBindings",new XC_MethodHook(){
    @Override protected void beforeHookedMethod(MethodHookParam p){
     try{Object raw=XposedHelpers.getObjectField(p.thisObject,"keyIconView");if(raw instanceof ImageView)restoreIcon((ImageView)raw);}catch(Throwable ignored){}
    }
    @Override protected void afterHookedMethod(MethodHookParam p){
     if(p.hasThrowable()||!enabled.get())return;
     try{
      Object vm=XposedHelpers.callMethod(p.thisObject,"getViewModel");
      Object raw=XposedHelpers.getObjectField(p.thisObject,"keyIconView");
      if(!mainIcon.isInstance(vm)||!(raw instanceof ImageView))return;
      ImageView view=(ImageView)raw;
      Object desc=XposedHelpers.callMethod(vm,"getBindableContentDescription");
      if(desc instanceof String&&"search".equalsIgnoreCase(((String)desc).trim()))applySearchIcon(view);
     }catch(Throwable ignored){}
    }
   });
   android.util.Log.i("GlassBoard","Reference search icon binding installed");
  }catch(Throwable e){android.util.Log.i("GlassBoard","Reference icon binding unavailable: "+e.getClass().getSimpleName());}
 }
 private static String keyLabel(Object vm){
  try{
   Object key=XposedHelpers.callMethod(vm,"getKey");
   Object normal=XposedHelpers.callMethod(key,"getNormalKey");
   Object entry=XposedHelpers.callMethod(normal,"getKeyCodeLabel");
   Object name=XposedHelpers.callMethod(entry,"getKeyLabel");
   return name instanceof String?(String)name:"";
  }catch(Throwable ignored){return "";}
 }
 private static boolean letter(String s){return s.length()==1&&((s.charAt(0)>='A'&&s.charAt(0)<='Z')||(s.charAt(0)>='a'&&s.charAt(0)<='z'));}
 private static Typeface light(){if(light==null)light=Typeface.create("sans-serif-light",Typeface.NORMAL);return light;}
 private static void applyLabel(TextView v,Object vm){
  if(originals.containsKey(v)||main==null||secondary==null||tertiary==null)return;
  String key=keyLabel(vm);
  CharSequence text=v.getText();String shown=text==null?"":text.toString();
  boolean mainLetter=main.isInstance(vm)&&(letter(key)||letter(shown));
  boolean digitHint=(secondary.isInstance(vm)||tertiary.isInstance(vm))&&letter(key)&&shown.length()==1&&shown.charAt(0)>='0'&&shown.charAt(0)<='9';
  boolean symbol=main.isInstance(vm)&&("!#1".equals(shown)||"!#1".equals(key)||"123".equals(shown));
  boolean punctuation=main.isInstance(vm)&&(",".equals(shown)||".".equals(shown)||"?".equals(shown));
  if(!mainLetter&&!digitHint&&!symbol&&!punctuation)return;
  LabelState state=new LabelState(v);originals.put(v,state);
  if(digitHint){v.setAlpha(0f);return;} // keep native view, accessibility and long-press action
  v.setTypeface(light());v.setTextColor(0xff28251f);
  v.setTextSize(TypedValue.COMPLEX_UNIT_DIP,mainLetter?16.5f:15f);
  if(symbol)v.setText("123");
  if(!logged){logged=true;android.util.Log.i("GlassBoard","Reference native label styling active");}
 }
 static void sync(View decor,boolean enabled){
  for(TextView v:new ArrayList<>(originals.keySet()))if(v!=null&&(!enabled||decor==null||!v.isAttachedToWindow()||v.getRootView()!=decor.getRootView()))restoreLabel(v);
  for(ImageView v:new ArrayList<>(ourIcons.keySet()))if(v!=null&&(!enabled||decor==null||!v.isAttachedToWindow()||v.getRootView()!=decor.getRootView()))restoreIcon(v);
  if(!enabled||decor==null)return;
  for(Map.Entry<TextView,Object> e:new ArrayList<>(labels.entrySet())){
   TextView v=e.getKey();if(v!=null&&v.isAttachedToWindow()&&v.isShown()&&v.getRootView()==decor.getRootView())try{applyLabel(v,e.getValue());}catch(Throwable ignored){}
  }
 }
 private static final class LabelState{
  final Typeface face;final ColorStateList colors;final float size,alpha;final CharSequence text;
  LabelState(TextView v){face=v.getTypeface();colors=v.getTextColors();size=v.getTextSize();alpha=v.getAlpha();text=v.getText();}
 }
 private static void restoreLabel(TextView v){
  LabelState o=originals.remove(v);if(o==null)return;
  try{v.setTypeface(o.face);v.setTextColor(o.colors);v.setTextSize(TypedValue.COMPLEX_UNIT_PX,o.size);v.setAlpha(o.alpha);if("123".contentEquals(v.getText())&&o.text!=null&&"!#1".contentEquals(o.text))v.setText(o.text);}catch(Throwable ignored){}
 }
 private static void applySearchIcon(ImageView v){
  if(ourIcons.containsKey(v))return;
  Drawable icon=new SearchText(v.getResources().getDisplayMetrics().density);
  oldIcons.put(v,v.getDrawable());ourIcons.put(v,icon);v.setImageDrawable(icon);
 }
 private static void restoreIcon(ImageView v){
  Drawable own=ourIcons.remove(v);Drawable old=oldIcons.remove(v);
  if(own!=null&&v.getDrawable()==own)v.setImageDrawable(old);
 }
 static boolean isSearchKey(View v){
  CharSequence desc=v.getContentDescription();
  if(desc!=null&&"search".equalsIgnoreCase(desc.toString().trim()))return true;
  if(v instanceof ImageView&&((ImageView)v).getDrawable() instanceof SearchText)return true;
  if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++)if(isSearchKey(g.getChildAt(i)))return true;}
  return false;
 }
 static Drawable surface(View v,boolean search){return new Surface(v.getResources().getDisplayMetrics().density,search);}
 static final class Surface extends GradientDrawable{
  Surface(float density,boolean search){
   setShape(RECTANGLE);setCornerRadius(9*density);
   setColor(new ColorStateList(new int[][]{new int[]{android.R.attr.state_pressed},new int[]{android.R.attr.state_focused},new int[]{}},
    search?new int[]{0xff557da6,0xe0446385,0xdc38516e}:new int[]{0xf0f0e9d8,0xc0e2daca,0xb8d5cfc0}));
  }
 }
 private static final class SearchText extends Drawable{
  final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);final float density;
  SearchText(float d){density=d;p.setTypeface(light());p.setTextAlign(Paint.Align.CENTER);p.setColor(0xffffffff);}
  @Override public int getIntrinsicWidth(){return Math.round(54*density);}
  @Override public int getIntrinsicHeight(){return Math.round(24*density);}
  @Override public void draw(Canvas c){Rect b=getBounds();if(b.isEmpty())return;p.setTextSize(Math.min(14*density,b.height()*0.75f));float width=p.measureText("Search");if(width>b.width()*0.96f)p.setTextSize(p.getTextSize()*b.width()*0.96f/width);Paint.FontMetrics fm=p.getFontMetrics();c.drawText("Search",b.exactCenterX(),b.exactCenterY()-(fm.ascent+fm.descent)/2,p);}
  @Override public void setAlpha(int a){p.setAlpha(a);invalidateSelf();}
  @Override public void setColorFilter(ColorFilter f){/* native icon tint must not recolor the reference white label */}
  @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
 }
}
