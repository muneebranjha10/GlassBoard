package com.s23hype.glassboard;
import android.content.*;
import android.database.*;
import android.net.Uri;
public final class ThemeProvider extends ContentProvider {
 public static final Uri URI=Uri.parse("content://com.s23hype.glassboard.theme/style");
 public boolean onCreate(){return true;}
 public Cursor query(Uri u,String[] p,String s,String[] a,String sort){
  if(!URI.equals(u))return null;
  android.content.SharedPreferences prefs=getContext().getSharedPreferences("style",0);
  MatrixCursor c=new MatrixCursor(new String[]{"mode","radius","opacity","enabled","optics","toolbar","key_blur","key_radius","hide_numbers","geometry","reference_layout","ios_font","ios_emoji"});
  c.addRow(new Object[]{prefs.getInt("mode",0),prefs.getInt("radius",30),prefs.getInt("opacity",25),prefs.getBoolean("enabled",true)?1:0,prefs.getInt("optics",0),prefs.getBoolean("toolbar",true)?1:0,prefs.getBoolean("key_blur",false)?1:0,prefs.getInt("key_radius",18),prefs.getBoolean("hide_numbers",false)?1:0,prefs.getBoolean("geometry",false)?1:0,prefs.getBoolean("reference_layout",false)?1:0,prefs.getBoolean("ios_font",false)?1:0,prefs.getBoolean("ios_emoji",false)?1:0});
  return c;
 }
 public String getType(Uri u){return "vnd.android.cursor.item/vnd.glassboard.style";}
 public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
 public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
 public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
}
