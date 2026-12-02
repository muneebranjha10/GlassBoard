package com.s23hype.glassboard;
import android.view.View;
import java.util.WeakHashMap;
import de.robv.android.xposed.*;
/** Registers native bound key views only. Never modifies layout, labels or input. */
final class NativeKeys {
 private static final WeakHashMap<View,Boolean> seen=new WeakHashMap<>();
 static boolean isKey(View v){return seen.containsKey(v);}
 static void install(ClassLoader cl){
  try{
   Class<?> binding=XposedHelpers.findClass("com.samsung.android.honeyboard.textboard.databinding.KeyViewBindingImpl",cl);
   XposedHelpers.findAndHookMethod(binding,"executeBindings",new XC_MethodHook(){
    @Override protected void afterHookedMethod(MethodHookParam p){
     if(p.hasThrowable())return;
     try{Object key=XposedHelpers.getObjectField(p.thisObject,"keyView");if(key instanceof View)seen.put((View)key,Boolean.TRUE);}catch(Throwable ignored){}
    }
   });
  }catch(Throwable e){android.util.Log.i("GlassBoard","native key registration unavailable: "+e.getClass().getSimpleName());}
 }
}
