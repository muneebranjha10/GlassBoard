package com.s23hype.glassboard;
import android.content.SharedPreferences;
final class GlassSettings {
 static synchronized void migrate(SharedPreferences p){
  if(p.getBoolean("stock_layout_v13",false))return;
  SharedPreferences.Editor e=p.edit();
  e.remove("reference_layout").remove("geometry").remove("hide_numbers").remove("ios_font").remove("ios_emoji");
  if(p.getInt("mode",0)>2||p.getInt("mode",0)<0)e.putInt("mode",0);
  e.putBoolean("stock_layout_v13",true);
  e.apply();
 }
}
