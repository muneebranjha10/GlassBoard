package com.s23hype.glassboard;

import java.util.*;
import de.robv.android.xposed.*;
import android.util.Log;

/** Phase 2: immutable copies of the Samsung layout model.
 * Never intercept input events, translate labels into different actions,
 * or reposition visual children independently of their native model.
 */
final class ReferenceLayout {
 private static final String PKG="com.samsung.android.honeyboard.forms.model.";
 private static boolean reported, skipped;
 private static Class<?> rowType,keyType;
 private static java.lang.ref.WeakReference<List<?>> lastInput=new java.lang.ref.WeakReference<>(null);
 private static Object[][] lastSnapshot;
 private static List<Object> lastAdapted;
 static void install(ClassLoader cl,KeyGeometry.Enabled enabled){
  try{
   Class<?> keyboard=XposedHelpers.findClass(PKG+"KeyboardVO",cl);
   rowType=XposedHelpers.findClass(PKG+"RowVO",cl);
   keyType=XposedHelpers.findClass(PKG+"KeyVO",cl);
   XposedHelpers.findAndHookMethod(keyboard,"getElements",new XC_MethodHook(){
    @Override protected void afterHookedMethod(MethodHookParam p){
     if(p.hasThrowable()||!enabled.get()||!(p.getResult() instanceof List))return;
     try{
      List<?> old=(List<?>)p.getResult();
      List<Object> out=adaptCached(old);
      if(out!=null)p.setResult(out);
     }catch(Throwable e){
      if(!skipped){skipped=true;Log.i("GlassBoard","Phase2 native model fallback: "+e.getClass().getSimpleName());}
     }
    }
   });
   Log.i("GlassBoard","Phase2 native KeyboardVO layout hook installed");
  }catch(Throwable e){Log.i("GlassBoard","Phase2 unavailable: "+e.getClass().getSimpleName());}
 }
 private static Object call(Object o,String name,Object... args){return XposedHelpers.callMethod(o,name,args);}
 private static List<?> elements(Object row){Object v=call(row,"getElements");return v instanceof List?(List<?>)v:Collections.emptyList();}
 private static String label(Object key){
  Object normal=call(key,"getNormalKey");if(normal==null)return "";
  Object code=call(normal,"getKeyCodeLabel");if(code==null)return "";
  Object v=call(code,"getKeyLabel");return v instanceof String?(String)v:"";
 }
 private static int code(Object key){
  Object normal=call(key,"getNormalKey");if(normal==null)return Integer.MIN_VALUE;
  Object entry=call(normal,"getKeyCodeLabel");if(entry==null)return Integer.MIN_VALUE;
  Object v=call(entry,"getKeyCode");return v instanceof Number?((Number)v).intValue():Integer.MIN_VALUE;
 }
 private static boolean allKeys(List<?> row,int count){
  if(row.size()!=count)return false;
  for(Object k:row)if(!keyType.isInstance(k))return false;
  return true;
 }
 private static boolean letters(List<?> row,int start,String target){
  if(row.size()<start+target.length())return false;
  for(int i=0;i<target.length();i++){
   Object key=row.get(i+start);
   if(!keyType.isInstance(key))return false;
   String s=label(key);
   if(s.length()!=1||Character.toUpperCase(s.charAt(0))!=target.charAt(i))return false;
  }
  return true;
 }
 // Keep stable resized row/key identities on repeated reads of the same model.
 // Verify nested list identities before reuse, and never give callers our cached list.
 private static synchronized List<Object> adaptCached(List<?> old){
  Object[][] snapshot=new Object[old.size()+1][];
  snapshot[0]=old.toArray();
  for(int i=0;i<old.size();i++)if(rowType.isInstance(old.get(i)))snapshot[i+1]=elements(old.get(i)).toArray();
  if(lastInput.get()==old&&sameSnapshot(snapshot,lastSnapshot))return lastAdapted==null?null:new ArrayList<>(lastAdapted);
  List<Object> result=adapt(old);
  lastInput=new java.lang.ref.WeakReference<>(old);lastSnapshot=snapshot;lastAdapted=result;
  return result==null?null:new ArrayList<>(result);
 }
 private static boolean sameSnapshot(Object[][] a,Object[][] b){
  if(b==null||a.length!=b.length)return false;
  for(int i=0;i<a.length;i++){
   Object[] x=a[i],y=b[i];if(x==null||y==null){if(x!=y)return false;continue;}
   if(x.length!=y.length)return false;for(int j=0;j<x.length;j++)if(x[j]!=y[j])return false;
  }
  return true;
 }
 private static List<Object> adapt(List<?> old){
  // Match a contiguous QWERTY block; do not touch split, numeric, emoji, or symbol boards.
  // Keep the remaining elements, including the native number row if Samsung ignores its preference.
  if(old.size()<4||old.size()>7)return null;
  for(int i=0;i+3<old.size();i++){
   Object a=old.get(i),b=old.get(i+1),c=old.get(i+2),d=old.get(i+3);
   if(!rowType.isInstance(a)||!rowType.isInstance(b)||!rowType.isInstance(c)||!rowType.isInstance(d))continue;
   List<?> ar=elements(a),br=elements(b),cr=elements(c),dr=elements(d);
   if(!allKeys(ar,10)||!allKeys(br,9)||!allKeys(cr,9)||!letters(ar,0,"QWERTYUIOP")||!letters(br,0,"ASDFGHJKL")||!letters(cr,1,"ZXCVBNM"))continue;
   // Reference visual ratio 45:31. Keep existing row width and native margins.
   Object third=resizeRow(c,cr,new float[]{45,31,31,31,31,31,31,31,45});
   if(third==null)return null;
   List<Object> out=new ArrayList<>(old);
   out.set(i+2,third);
   // Only accept the exact compatible bottom-row structure:
   // [symbols, comma, space, language/period, editor action]. No remapping.
   boolean bottom=false;
   if(allKeys(dr,5)&&(",".equals(label(dr.get(1)))||code(dr.get(1))==44)&&
       (code(dr.get(2))==32||" ".equals(label(dr.get(2))))){
    try{Object last=resizeRow(d,dr,new float[]{69,31,128,34,70});
    if(last!=null){out.set(i+3,last);bottom=true;}}catch(Throwable ignored){/* Keep verified third row even if the native bottom model differs. */}
   }
   if(!reported){reported=true;Log.i("GlassBoard","Phase2 reference QWERTY widths applied; compatible bottom row="+bottom);}
   return out;
  }
  return null;
 }
 private static Object resizeRow(Object row,List<?> keys,float[] weights){
  float total=0f;
  float[] widths=new float[keys.size()];
  for(int i=0;i<keys.size();i++){
   Object size=call(keys.get(i),"getSize");
   if(size==null)return null;
   float w=((Number)call(size,"getWidth")).floatValue();
   if(!Float.isFinite(w)||w<=0)return null;
   widths[i]=w;total+=w;
  }
  float[] target=ReferenceWidths.distribute(total,weights);
  if(target==null)return null;
  // Conservative limit: don't transform unusual/special layouts with drastically different proportions.
  for(int i=0;i<widths.length;i++)if(target[i]<widths[i]*0.55f||target[i]>widths[i]*1.8f)return null;
  ArrayList<Object> changed=new ArrayList<>(keys.size());
  for(int i=0;i<keys.size();i++){
   Object k=keys.get(i),size=call(k,"getSize");
   float height=((Number)call(size,"getHeight")).floatValue();
   if(!Float.isFinite(height)||height<=0)return null;
   Object resized=call(size,"copy",target[i],height);
   Object[] args=new Object[20];
   for(int j=0;j<20;j++)args[j]=call(k,"component"+(j+1));
   args[0]=resized;
   changed.add(call(k,"copy",args));
  }
  Object[] rowArgs=new Object[9];
  for(int j=0;j<9;j++)rowArgs[j]=call(row,"component"+(j+1));
  rowArgs[5]=changed;
  return call(row,"copy",rowArgs);
 }
}
