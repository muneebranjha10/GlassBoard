package com.s23hype.glassboard;

import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.*;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.util.TypedValue;
import de.robv.android.xposed.*;
import java.util.Locale;

final class ReferenceLook {
 private static final String P="com.samsung.android.honeyboard";
 private static final String LABEL=P+".textboard.keyboard.presenter.viewmodel.keylabel.";
 private static Typeface light;
 private static boolean logged;
 static void install(ClassLoader cl,KeyGeometry.Enabled enabled){
  try{
   Class<?> binding=XposedHelpers.findClass(P+".textboard.databinding.KeyLabelViewBindingImpl",cl);
   Class<?> main=XposedHelpers.findClass(LABEL+"MainKeyLabelViewModel",cl);
   Class<?> secondary=XposedHelpers.findClass(LABEL+"SecondaryKeyLabelViewModel",cl);
   Class<?> tertiary=XposedHelpers.findClass(LABEL+"TertiaryKeyLabelViewModel",cl);
   XposedHelpers.findAndHookMethod(binding,"executeBindings",new XC_MethodHook(){
    @Override protected void afterHookedMethod(MethodHookParam p){
     if(p.hasThrowable()||!enabled.get())return;
     try{
      Object vm=XposedHelpers.callMethod(p.thisObject,"getViewModel");
      Object raw=XposedHelpers.getObjectField(p.thisObject,"keyLabelView");
      if(vm==null||!(raw instanceof TextView))return;
      TextView v=(TextView)raw;
      Object key=XposedHelpers.callMethod(vm,"getKey");
      Object normal=XposedHelpers.callMethod(key,"getNormalKey");
      Object entry=XposedHelpers.callMethod(normal,"getKeyCodeLabel");
      Object name=XposedHelpers.callMethod(entry,"getKeyLabel");
      String label=name instanceof String?(String)name:"";
      boolean letter=label.length()==1&&((label.charAt(0)>='A'&&label.charAt(0)<='Z')||(label.charAt(0)>='a'&&label.charAt(0)<='z'));
      if(letter&&(secondary.isInstance(vm)||tertiary.isInstance(vm))){
       CharSequence hint=v.getText();
       if(hint!=null&&hint.length()==1&&hint.charAt(0)>='0'&&hint.charAt(0)<='9')v.setVisibility(View.INVISIBLE);
      }else if(main.isInstance(vm)&&letter){
       if(light==null)light=Typeface.create("sans-serif-light",Typeface.NORMAL);
       v.setTypeface(light);v.setTextColor(0xff28251f);
       v.setTextSize(TypedValue.COMPLEX_UNIT_DIP,16.5f);
       if(!logged){logged=true;android.util.Log.i("GlassBoard","Reference main letter label binding applied");}
      }
     }catch(Throwable ignored){}
    }
   });
   android.util.Log.i("GlassBoard","Reference label binding installed");
  }catch(Throwable e){android.util.Log.i("GlassBoard","Reference label binding unavailable: "+e.getClass().getSimpleName());}
 }
 static boolean isSearchKey(View v){
  CharSequence desc=v.getContentDescription();
  if(desc!=null&&"search".equals(desc.toString().trim().toLowerCase(Locale.ROOT)))return true;
  if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++)if(isSearchKey(g.getChildAt(i)))return true;}
  return false;
 }
 static void colorNativeLayers(View v,Drawable d,boolean search,int depth){
  if(!(d instanceof LayerDrawable)||depth>5)return;
  LayerDrawable l=(LayerDrawable)d;
  for(int i=0;i<l.getNumberOfLayers();i++){
   Drawable child=l.getDrawable(i);
   try{
    int id=l.getId(i);
    if(id>0&&P.equals(v.getResources().getResourcePackageName(id))&&child instanceof GradientDrawable){
     String name=v.getResources().getResourceEntryName(id);
     GradientDrawable shape=(GradientDrawable)child;
     if("key_background".equals(name)||"key_background_inner".equals(name)){
      int normal=search?0xe33c587b:0xc9d2cdbd;
      int pressed=search?0xff5478a3:0xf2eee6d4;
      shape.setColor(new ColorStateList(new int[][]{new int[]{android.R.attr.state_pressed},new int[]{}},new int[]{pressed,normal}));
      shape.setStroke(0,0);
      float dp=v.getResources().getDisplayMetrics().density;
      shape.setCornerRadius(Math.min(9*dp,Math.min(v.getWidth(),v.getHeight())*0.25f));
     }else if("key_background_stroke".equals(name)){shape.setColor(0);shape.setStroke(0,0);}
    }
   }catch(Throwable ignored){}
   colorNativeLayers(v,child,search,depth+1);
  }
 }
}
