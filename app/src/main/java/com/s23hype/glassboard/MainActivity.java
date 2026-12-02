package com.s23hype.glassboard;
import android.app.*;
import android.os.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
public final class MainActivity extends Activity {
 private SharedPreferences prefs;
 private LinearLayout page;
 private TextView[] modes=new TextView[4];
 private final int ink=0xffedf4ff, muted=0xff9aaac3, accent=0xffa4c7ff;
 private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
 private GradientDrawable bg(int color,int stroke,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));if(stroke!=0)d.setStroke(dp(1),stroke);return d;}
 private TextView text(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);return t;}
 private void add(View v,int top){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(top);page.addView(v,lp);}
 private void save(String k,int v){prefs.edit().putInt(k,v).apply();getContentResolver().notifyChange(ThemeProvider.URI,null);}
 private void refresh(){int selected=Math.max(0,Math.min(3,prefs.getInt("mode",0)));for(int i=0;i<4;i++){modes[i].setBackground(bg(i==selected?0xff263c5a:0xff151b27,i==selected?accent:0xff303c50,20));}}
 @Override public void onCreate(Bundle b){
  super.onCreate(b);prefs=getSharedPreferences("style",0);getWindow().setStatusBarColor(0xff080c13);getWindow().setNavigationBarColor(0xff080c13);
  ScrollView sc=new ScrollView(this);sc.setFillViewport(true);sc.setBackgroundColor(0xff080c13);
  page=new LinearLayout(this);page.setOrientation(1);page.setPadding(dp(22),dp(25),dp(22),dp(30));sc.addView(page);setContentView(sc);
  add(text("G L A S S B O A R D",13,accent),0);
  TextView title=text("Make it glass.",36,ink);title.setTypeface(Typeface.DEFAULT,Typeface.BOLD);add(title,8);
  add(text("Native Samsung Keyboard  ·  1.2.3 native reference surfaces",14,muted),6);
  Switch enable=new Switch(this);enable.setText("Enable GlassBoard");enable.setTextColor(ink);enable.setChecked(prefs.getBoolean("enabled",true));add(enable,25);enable.setOnCheckedChangeListener((v,c)->{prefs.edit().putBoolean("enabled",c).apply();getContentResolver().notifyChange(ThemeProvider.URI,null);});
  Button preset=new Button(this);preset.setText("Apply approved reference style");add(preset,14);
  preset.setOnClickListener(v->{prefs.edit().putBoolean("enabled",true).putInt("mode",3).putBoolean("geometry",true).putBoolean("reference_layout",true).putBoolean("hide_numbers",true).putBoolean("toolbar",true).putBoolean("ios_font",false).putBoolean("ios_emoji",true).putBoolean("key_blur",false).putInt("opacity",45).apply();getContentResolver().notifyChange(ThemeProvider.URI,null);Toast.makeText(this,"Reference style applied. Restart Samsung Keyboard.",Toast.LENGTH_LONG).show();recreate();});
  String[] names={"Liquid Glass","Live Blur","Frosted Glass","Champagne Glass"};
  String[] desc={"Clear glass · optional optical lighting","Live background diffusion","Soft matte · stronger diffusion","Video-inspired warm glass · compact QWERTY"};
  for(int i=0;i<4;i++){final int index=i;TextView t=text(names[i]+"\n"+desc[i],17,ink);t.setPadding(dp(19),dp(17),dp(19),dp(17));t.setLineSpacing(dp(5),1);modes[i]=t;add(t,10);t.setOnClickListener(v->{save("mode",index);refresh();});}
  refresh();slider("Blur radius","radius",100,30);slider("Tint opacity","opacity",75,25);
  Switch toolbar=new Switch(this);toolbar.setText("Toolbar & icon glass");toolbar.setTextColor(ink);toolbar.setChecked(prefs.getBoolean("toolbar",true));add(toolbar,18);toolbar.setOnCheckedChangeListener((v,c)->{prefs.edit().putBoolean("toolbar",c).apply();getContentResolver().notifyChange(ThemeProvider.URI,null);});
  add(text("PHASE 1 · KEY GEOMETRY",12,accent),24);
  toggle("Reference key shapes & spacing","geometry",false);
  add(text("Rounded rectangles and measured gaps from the approved design. Native key positions, hit areas and labels are preserved. Restart the keyboard if its cached layout does not update.",12,muted),6);
  add(text("PHASE 2 · ENGLISH REFERENCE LAYOUT",12,accent),22);
  toggle("Reference QWERTY proportions (restart keyboard)","reference_layout",false);
  add(text("Automatically enables reference key shapes and requests no number row. Adjusts widths in recognized English QWERTY models only; retains native key actions. Restart Samsung Keyboard after changing.",12,muted),6);
  add(text("PHASE 3 · TYPOGRAPHY",12,accent),22);
  toggle("Use installed iOS-style font","ios_font",false);
  toggle("Use installed color emoji font","ios_emoji",false);
  add(text("Uses the fonts already mounted by your own font module, where supported. The Champagne reference preset uses lighter key lettering instead of the heavy local text font. No font files bundled. Stock fonts remain available; custom-drawn or image emoji may be unaffected.",12,muted),6);
  add(text("KEY SURFACES",12,accent),20);
  toggle("Individual key live blur (experimental)","key_blur",false);
  slider("Key blur radius","key_radius",50,18);
  toggle("Hide number row (restart keyboard)","hide_numbers",false);
  add(text("For the video-style layout, select Champagne Glass, hide the number row and use Samsung Keyboard QWERTY. Stock language and action-key placement remain unchanged.",12,muted),6);
  slider("Optical lighting (Liquid / Champagne Glass)","optics",100,0);
  add(text("Optional GPU shader adds curved highlights and Fresnel-style reflections. It does not refract the live app behind the keyboard. Set to zero to disable.",12,muted),6);
  EditText test=new EditText(this);test.setSingleLine(true);test.setHint("Tap to test your native keyboard");test.setTextColor(ink);test.setHintTextColor(muted);test.setPadding(dp(15),dp(15),dp(15),dp(15));test.setBackground(bg(0xff151b27,0xff303c50,16));add(test,20);
  add(text("Activate in LSPosed → Samsung Keyboard only. Restart the keyboard once after activation. Restart Samsung Keyboard after changing a theme to reload cached native key colors. If blur is missing, send logcat GlassBoard diagnostics.",13,muted),16);
  TextView credit=text("Made by s23_hype  ↗",15,accent);add(credit,24);credit.setOnClickListener(v->{try{startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse("https://t.me/s23_hype")));}catch(Exception ignored){}});
 }
 private void toggle(String label,String key,boolean def){
  Switch s=new Switch(this);s.setText(label);s.setTextColor(ink);s.setChecked(prefs.getBoolean(key,def));add(s,12);
  s.setOnCheckedChangeListener((v,c)->{prefs.edit().putBoolean(key,c).apply();getContentResolver().notifyChange(ThemeProvider.URI,null);});
 }
 private void slider(String label,String key,int max,int def){TextView t=text(label+"  ·  "+prefs.getInt(key,def),15,ink);add(t,22);SeekBar s=new SeekBar(this);s.setMax(max);s.setProgress(prefs.getInt(key,def));add(s,2);s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar s,int p,boolean user){t.setText(label+"  ·  "+p);if(user)save(key,p);}public void onStartTrackingTouch(SeekBar s){}public void onStopTrackingTouch(SeekBar s){}});}
}
