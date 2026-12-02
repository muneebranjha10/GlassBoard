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
 private TextView[] modes=new TextView[3];
 private final int ink=0xffedf4ff, muted=0xff9aaac3, accent=0xffa4c7ff;
 private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
 private GradientDrawable bg(int color,int stroke,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));if(stroke!=0)d.setStroke(dp(1),stroke);return d;}
 private TextView text(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);return t;}
 private void add(View v,int top){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(top);page.addView(v,lp);}
 private void save(String k,int v){prefs.edit().putInt(k,v).apply();getContentResolver().notifyChange(ThemeProvider.URI,null);}
 private void refresh(){int selected=Math.max(0,Math.min(2,prefs.getInt("mode",0)));for(int i=0;i<3;i++){modes[i].setBackground(bg(i==selected?0xff263c5a:0xff151b27,i==selected?accent:0xff303c50,20));}}
 @Override public void onCreate(Bundle b){
  super.onCreate(b);prefs=getSharedPreferences("style",0);GlassSettings.migrate(prefs);getWindow().setStatusBarColor(0xff080c13);getWindow().setNavigationBarColor(0xff080c13);
  ScrollView sc=new ScrollView(this);sc.setFillViewport(true);sc.setBackgroundColor(0xff080c13);
  page=new LinearLayout(this);page.setOrientation(1);page.setPadding(dp(22),dp(25),dp(22),dp(30));sc.addView(page);setContentView(sc);
  add(text("G L A S S B O A R D",13,accent),0);
  TextView title=text("Make it glass.",36,ink);title.setTypeface(Typeface.DEFAULT,Typeface.BOLD);add(title,8);
  add(text("Native Samsung Keyboard  ·  1.3.0 · stock layout",14,muted),6);
  Switch enable=new Switch(this);enable.setText("Enable GlassBoard");enable.setTextColor(ink);enable.setChecked(prefs.getBoolean("enabled",true));add(enable,25);enable.setOnCheckedChangeListener((v,c)->{prefs.edit().putBoolean("enabled",c).apply();getContentResolver().notifyChange(ThemeProvider.URI,null);});
  String[] names={"Liquid Glass","Live Blur","Frosted Glass"};
  String[] desc={"Translucent glass with optical-style lighting","Live background diffusion","Soft matte · stronger diffusion"};
  for(int i=0;i<3;i++){final int index=i;TextView v=text(names[i]+"\n"+desc[i],17,ink);v.setPadding(dp(19),dp(17),dp(19),dp(17));v.setLineSpacing(dp(5),1);modes[i]=v;add(v,10);v.setOnClickListener(t->{save("mode",index);refresh();});}
  refresh();slider("Blur radius","radius",100,30);slider("Tint opacity","opacity",75,25);
  Switch toolbar=new Switch(this);toolbar.setText("Toolbar & icon glass");toolbar.setTextColor(ink);toolbar.setChecked(prefs.getBoolean("toolbar",true));add(toolbar,18);toolbar.setOnCheckedChangeListener((v,c)->{prefs.edit().putBoolean("toolbar",c).apply();getContentResolver().notifyChange(ThemeProvider.URI,null);});
  add(text("KEY SURFACES",12,accent),20);
  toggle("Individual key live blur (experimental)","key_blur",false);
  slider("Key blur radius","key_radius",50,18);
  slider("Liquid Glass lighting","optics",100,35);
  add(text("Native Samsung layout, labels, fonts and icons remain unchanged. Live blur requires firmware support. Lighting adds highlights, not true optical refraction.",12,muted),6);
  EditText test=new EditText(this);test.setSingleLine(true);test.setHint("Tap to test your native keyboard");test.setTextColor(ink);test.setHintTextColor(muted);test.setPadding(dp(15),dp(15),dp(15),dp(15));test.setBackground(bg(0xff151b27,0xff303c50,16));add(test,20);
  add(text("Activate in LSPosed → Samsung Keyboard only. Restart the keyboard once after activation. Restart Samsung Keyboard after updating or changing a theme to reload cached native colors. If blur is missing, send logcat GlassBoard diagnostics.",13,muted),16);
  TextView credit=text("Made by s23_hype  ↗",15,accent);add(credit,24);credit.setOnClickListener(v->{try{startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse("https://t.me/s23_hype")));}catch(Exception ignored){}});
 }
 private void toggle(String label,String key,boolean def){
  Switch s=new Switch(this);s.setText(label);s.setTextColor(ink);s.setChecked(prefs.getBoolean(key,def));add(s,12);
  s.setOnCheckedChangeListener((v,c)->{prefs.edit().putBoolean(key,c).apply();getContentResolver().notifyChange(ThemeProvider.URI,null);});
 }
 private void slider(String label,String key,int max,int def){TextView t=text(label+"  ·  "+prefs.getInt(key,def),15,ink);add(t,22);SeekBar s=new SeekBar(this);s.setMax(max);s.setProgress(prefs.getInt(key,def));add(s,2);s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar s,int p,boolean user){t.setText(label+"  ·  "+p);if(user)save(key,p);}public void onStartTrackingTouch(SeekBar s){}public void onStopTrackingTouch(SeekBar s){}});}
}
