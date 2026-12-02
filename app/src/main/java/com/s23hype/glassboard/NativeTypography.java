package com.s23hype.glassboard;

import android.graphics.Typeface;
import android.graphics.fonts.Font;
import android.graphics.fonts.FontFamily;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.io.File;
import java.util.ArrayList;
import java.util.WeakHashMap;

/** Optional local font support. No bundled font assets, system writes, input reading,
 * or replacement of emoji code points. Only bound key labels and recognized emoji views.
 */
final class NativeTypography {
 private static final String PKG="com.samsung.android.honeyboard";
 private static final WeakHashMap<TextView,Typeface> originals=new WeakHashMap<>();
 private static final WeakHashMap<TextView,Typeface> installed=new WeakHashMap<>();
 private static Typeface textFace,emojiFace;
 private static boolean triedText,triedEmoji;
 private static Typeface textFont(){
  if(!triedText){
   triedText=true;
   try{
    File f=new File("/system/fonts/OneUISans-VF.ttf");
    if(f.isFile())textFace=Typeface.createFromFile(f);
   }catch(Throwable ignored){}
   android.util.Log.i("GlassBoard","Phase3 local text font available="+(textFace!=null));
  }
  return textFace;
 }
 private static Typeface emojiFont(){
  if(!triedEmoji){
   triedEmoji=true;
   try{
    File f=new File("/system/fonts/NotoColorEmoji.ttf");
    if(f.isFile()){
     Font font=new Font.Builder(f).build();
     emojiFace=new Typeface.CustomFallbackBuilder(new FontFamily.Builder(font).build())
       .setSystemFallback("sans-serif").build();
    }
   }catch(Throwable ignored){}
   android.util.Log.i("GlassBoard","Phase3 local color emoji font available="+(emojiFace!=null));
  }
  return emojiFace;
 }
 static void sync(View decor,boolean text,boolean emoji){
  // Clear only our own typeface changes when disabled or when a view leaves the IME.
  for(TextView v:new ArrayList<>(originals.keySet())){
   if(v==null)continue;
   if(decor==null||(!text&&!emoji)||!v.isAttachedToWindow()||v.getRootView()!=decor.getRootView()){
    restore(v);
   }
  }
  if(decor==null||(!text&&!emoji))return;
  Typeface normal=text?textFont():null, faces=emoji?emojiFont():null;
  // Compute an identity set of the current targets, so switching either option
  // restores old faces even when the keyboard remains visible.
  java.util.IdentityHashMap<TextView,Typeface> targets=new java.util.IdentityHashMap<>();
  if(normal!=null)for(View v:KeyGeometry.boundViews()){
   if(v!=null&&v.isAttachedToWindow()&&v.isShown()&&v.getRootView()==decor.getRootView())collect(v,normal,targets,0);
  }
  if(faces!=null)scanEmoji(decor,faces,targets,0);
  for(TextView v:new ArrayList<>(originals.keySet()))if(v!=null&&!targets.containsKey(v))restore(v);
  for(java.util.Map.Entry<TextView,Typeface> e:targets.entrySet()){
   TextView v=e.getKey();Typeface wanted=e.getValue(),now=v.getTypeface();
   if(now==wanted&&installed.get(v)==wanted)continue;
   if(!installed.containsKey(v)||now!=installed.get(v))originals.put(v,now);
   installed.put(v,wanted);
   try{v.setTypeface(wanted);}catch(Throwable ignored){}
  }
 }
 private static void collect(View v,Typeface face,java.util.IdentityHashMap<TextView,Typeface> out,int depth){
  if(depth>8)return;
  if(v instanceof TextView&&!(v instanceof android.widget.EditText)){
   out.put((TextView)v,face);
  }else if(v instanceof ViewGroup){
   ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++)collect(g.getChildAt(i),face,out,depth+1);
  }
 }
 private static void scanEmoji(View v,Typeface face,java.util.IdentityHashMap<TextView,Typeface> out,int depth){
  if(depth>16||!v.isShown())return;
  String n="";
  try{if(PKG.equals(v.getResources().getResourcePackageName(v.getId())))n=v.getResources().getResourceEntryName(v.getId());}catch(Throwable ignored){}
  // Verified HoneyBoard emoji item resource. Do not apply to search fields,
  // toolbar labels, suggestions, or other apps.
  if("ambi_emoji_item_container".equals(n)){
   collect(v,face,out,0);return;
  }
  if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++)scanEmoji(g.getChildAt(i),face,out,depth+1);}
 }
 private static void restore(TextView v){
  try{if(v.getTypeface()==installed.get(v))v.setTypeface(originals.get(v));}catch(Throwable ignored){}
  originals.remove(v);installed.remove(v);
 }
}
