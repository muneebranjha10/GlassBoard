#!/usr/bin/env python3
"""Samsung-only port of GlassLayer v1.4.0 (GPL-3.0).
Original project: https://github.com/Mahmud0808/GlassLayer
Upstream commit bd2e7ceeace2ecf05703bf847901eecbf8b96ff5.
Modifications by s23_hype / GlassBoard. Original renderers retained.
"""
from pathlib import Path
import sys
root=Path(sys.argv[1])
src=root/"app/src/main/java/com/drdisagree/glasslayer"
def edit(path, old, new):
    data=path.read_text()
    if old not in data: raise RuntimeError(f"Upstream patch target not found: {path}: {old[:80]}")
    path.write_text(data.replace(old,new,1))
def write(path,content):
    path.parent.mkdir(parents=True,exist_ok=True)
    path.write_text(content)
# Use an independent ID, leaving the original GlassLayer and earlier GlassBoard install intact.
gradle=root/"app/build.gradle.kts"
edit(gradle,"version = release(37)","version = release(36)")
edit(gradle,"targetSdk = 37","targetSdk = 36")
edit(gradle,'applicationId = "com.drdisagree.glasslayer"','applicationId = "com.s23hype.glassboard.port"')
edit(gradle,'versionCode = 8','versionCode = 5')
edit(gradle,'versionName = "1.4.0"','versionName = "0.5.0-port"')
edit(gradle,'output.outputFileName = "GlassLayer ','output.outputFileName = "GlassBoard ')
# Keep namespace / Kotlin packages unchanged, change only app-owned IPC identifiers.
for p in src.rglob("*.kt"):
    content=p.read_text()
    changed=content.replace('"com.drdisagree.glasslayer.', '"com.s23hype.glassboard.port.')
    # Do not rewrite any reflective class names of this module; the app namespace stays upstream.
    if p.name not in ("PrefsContract.kt","ReportContract.kt"): continue
    changed=changed.replace('"com.drdisagree.glasslayer"', '"com.s23hype.glassboard.port"')
    if changed!=content: p.write_text(changed)
report=src/"data/source/ReportContract.kt"
edit(report,'listOf("com.android.settings", "com.google.android.packageinstaller", "com.android.packageinstaller", "com.google.android.inputmethod.latin")','listOf("com.samsung.android.honeyboard")')
edit(src/"data/source/PrefsContract.kt",'setOf(ReportContract.SYSTEMUI_PACKAGE) + ReportContract.APP_SCOPES','ReportContract.APP_SCOPES.toSet()')
write(root/"app/src/main/resources/META-INF/xposed/scope.list","com.samsung.android.honeyboard\n")
# Enforce scope in code, not just the Xposed scope metadata.
write(src/"xposed/ModuleMain.kt",'''package com.drdisagree.glasslayer.xposed
import com.drdisagree.glasslayer.xposed.hook.HookEnv
import com.drdisagree.glasslayer.xposed.apps.AppModule
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface.ModuleLoadedParam
import io.github.libxposed.api.XposedModuleInterface.PackageReadyParam

class ModuleMain : XposedModule() {
    private var processName: String? = null
    override fun onModuleLoaded(param: ModuleLoadedParam) { processName = param.processName }
    override fun onPackageReady(param: PackageReadyParam) {
        if (param.packageName != "com.samsung.android.honeyboard" || !param.isFirstPackage) return
        if (processName != null && processName != param.packageName) return
        if (!AppModule.claim()) return
        HookEnv.init(this, param.classLoader)
        AppModule.start(param.applicationInfo)
    }
}
''')
write(src/"xposed/apps/AppModule.kt",'''package com.drdisagree.glasslayer.xposed.apps

import android.content.pm.ApplicationInfo
import com.drdisagree.glasslayer.xposed.hook.HookEnv
import com.drdisagree.glasslayer.xposed.prefs.ModulePrefs
import com.drdisagree.glasslayer.xposed.systemui.GlassConfig
import com.drdisagree.glasslayer.xposed.systemui.KeyboardGlass
import com.drdisagree.glasslayer.xposed.systemui.ViewGlassUnderlay
import java.util.concurrent.atomic.AtomicBoolean

object AppModule {
    val PACKAGES = setOf("com.samsung.android.honeyboard")
    private val started = AtomicBoolean(false)
    fun claim(): Boolean = started.compareAndSet(false,true)
    fun start(info: ApplicationInfo?) {
        // Upstream keyboard deliberately uses native compositor blur, not display capture.
        GlassConfig.liveGlass = false
        ModulePrefs.init(HookEnv.module, info?.deviceProtectedDataDir)
        GlassConfig.reload()
        ModulePrefs.addListener {
            GlassConfig.reload()
            KeyboardGlass.refresh()
            ViewGlassUnderlay.refresh()
        }
        listOf("ViewGlassUnderlay" to ViewGlassUnderlay::install, "KeyboardGlass" to KeyboardGlass::install).forEach { (name, install) ->
            try {
                HookEnv.owner = name
                HookEnv.log("GlassBoard " + name + " hooks=" + install())
            } catch (e: Throwable) { HookEnv.log("GlassBoard install failed: " + name,e) }
        }
        HookEnv.owner = ""
    }
}
''')
# Disable any other feature hooks by using the upstream keyboard and underlay only.
# Keep the original GlassRim, ViewGlassDrawable, LiquidGlassShader, LiquidGlassRenderer unchanged.
k=src/"xposed/systemui/KeyboardGlass.kt"
edit(k,'''fun install(): Int = HookEnv.findClass(IME_SERVICE).hookAllAfter("onStartInputView") { chain, _ ->
        val window = chain.thisObject.call("getWindow")?.call("getWindow") as? Window ?: return@hookAllAfter
        val decor = window.decorView
        decor.post { Guard.run("KeyboardGlass.attach", Unit) { track(decor) } }
    }''','''fun install(): Int {
        val base = HookEnv.findClass(IME_SERVICE)
        val samsung = HookEnv.findClass("com.samsung.android.honeyboard.service.HoneyBoardService")
        var count = 0
        for (type in listOfNotNull(base, samsung).distinct()) {
            for (method in listOf("onStartInputView", "setInputView", "onWindowShown")) {
                count += type.hookAllAfter(method) { chain, _ ->
                    val window = chain.thisObject.call("getWindow")?.call("getWindow") as? Window ?: return@hookAllAfter
                    val decor = window.decorView
                    decor.post { Guard.run("KeyboardGlass.attach", Unit) { track(decor) } }
                }
            }
        }
        return count
    }''')
edit(k,'''walk(decor, decor.width, null)
        hideNavScrim(decor)''','''// Samsung floating IMEs are narrower than their window. Use the actual HoneyBoard
        // panel bounds as the upstream walk width, rather than the entire display.
        val samsungPanel = listOf("layout_honeyboard_inner", "keyboard_view_holder_shell",
            "layout_honeyboard", "keyboard_view_holder").firstNotNullOfOrNull { name ->
            val id = decor.resources.getIdentifier(name, "id", "com.samsung.android.honeyboard")
            val view = if (id == 0) null else decor.findViewById<View>(id)
            view?.takeIf { it.isShown && it.width > 0 && it.height > 0 && it.background != null }
        }
        if (samsungPanel != null) {
            if (samsungPanel !in panels) {
                val shape = SolidShapes.of(samsungPanel.background) ?: GradientDrawable().apply {
                    setColor(renderedColor(samsungPanel.background) ?: Color.TRANSPARENT)
                }
                attachPanel(samsungPanel, shape)
                HookEnv.log("GlassBoard Samsung panel " + samsungPanel.width + "x" + samsungPanel.height)
            }
            walk(samsungPanel, samsungPanel.width, samsungPanel)
            if (samsungPanel.width >= decor.width * PANEL_SPAN) hideNavScrim(decor)
        } else {
            walk(decor, decor.width, null)
            hideNavScrim(decor)
        }''')
edit(k,'val slab = KeyboardSlabDrawable(','val slab = KeyboardSlabDrawable(')
# Original native blur follows the floating view. Avoid extending the floating panel into nav space.
edit(k,'extend = { stripHeight() }','extend = { stripHeight(view) }')
edit(k,'rimExtend = { stripHeight() }','rimExtend = { stripHeight(view) }')
edit(k,'private fun stripHeight(): Int = navFrames.firstOrNull { it.isShown }?.height ?: 0','''private fun stripHeight(panel: View): Int {
        if (panel.width < panel.rootView.width * PANEL_SPAN) return 0
        return navFrames.firstOrNull { it.isShown }?.height ?: 0
    }''')
# Preserve the original slab's exact rendering for docked mode; round all corners when floating.
edit(k,'topRadius = { topRadius(view) },','topRadius = { topRadius(view) },\n            bottomRadius = { if (view.width < view.rootView.width * PANEL_SPAN) topRadius(view) else 0f },')
edit(k,'val wanted = floatArrayOf(radius, radius, radius, radius, 0f, 0f, 0f, 0f)','val bottom = if (panel.width < panel.rootView.width * PANEL_SPAN) radius else 0f\n            val wanted = floatArrayOf(radius, radius, radius, radius, bottom, bottom, bottom, bottom)')
edit(k,'blur.call("setCornerRadius", top, top, 0f, 0f)','val bottom = if (panel.width < panel.rootView.width * PANEL_SPAN) top else 0f\n        blur.call("setCornerRadius", top, top, bottom, bottom)')
slab=src/"xposed/systemui/KeyboardSlabDrawable.kt"
edit(slab,'private val topRadius: () -> Float,','private val topRadius: () -> Float,\n    private val bottomRadius: () -> Float,')
edit(slab,'radii[index] = 0f','radii[index] = bottomRadius()')
# Separate settings activity. No root prompts or SystemUI restart controls.
write(root/"app/src/main/AndroidManifest.xml",'''<manifest xmlns:android="http://schemas.android.com/apk/res/android">
    <permission android:name="com.s23hype.glassboard.port.permission.PREFS" android:protectionLevel="signature" />
    <uses-permission android:name="com.s23hype.glassboard.port.permission.PREFS" />
    <queries><package android:name="com.samsung.android.honeyboard" /></queries>
    <application android:name="com.drdisagree.glasslayer.KeyboardApp"
        android:label="GlassBoard" android:description="@string/xposed_description"
        android:icon="@mipmap/ic_launcher" android:allowBackup="false"
        android:theme="@android:style/Theme.Material.NoActionBar">
        <activity android:name="com.drdisagree.glasslayer.KeyboardSettingsActivity" android:exported="true" android:windowSoftInputMode="adjustResize">
            <intent-filter><action android:name="android.intent.action.MAIN"/><category android:name="android.intent.category.LAUNCHER"/></intent-filter>
        </activity>
        <provider android:name="com.drdisagree.glasslayer.data.source.PrefsProvider"
            android:authorities="com.s23hype.glassboard.port.prefs" android:directBootAware="true" android:exported="true"/>
    </application>
</manifest>''')
edit(root/"app/src/main/res/values/strings.xml",'<string name="app_name">Glass Layer</string>','<string name="app_name">GlassBoard</string>')
edit(root/"app/src/main/res/values/strings.xml",'Liquid glass for quick settings, notifications and lock screen','GlassBoard') if False else None
write(src/"KeyboardApp.kt",'''package com.drdisagree.glasslayer
import android.app.Application
import com.drdisagree.glasslayer.data.source.PrefsChangeNotifier
import com.drdisagree.glasslayer.data.source.XposedServiceSource

class KeyboardApp : Application() {
    private lateinit var notifier: PrefsChangeNotifier
    override fun onCreate() {
        super.onCreate()
        XposedServiceSource.init()
        notifier = PrefsChangeNotifier(this)
        notifier.start()
    }
}
''')
write(src/"KeyboardSettingsActivity.kt",'''package com.drdisagree.glasslayer

import android.app.Activity
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.View
import android.widget.*
import com.drdisagree.glasslayer.data.source.PrefKeys
import com.drdisagree.glasslayer.data.source.PrefsStorage
import com.drdisagree.glasslayer.data.source.XposedServiceSource

class KeyboardSettingsActivity : Activity() {
    private lateinit var prefs: SharedPreferences
    private lateinit var page: LinearLayout
    private val controls = mutableListOf<() -> Unit>()
    private fun dp(v: Int) = (v * resources.displayMetrics.density + .5f).toInt()
    private fun text(s: String, size: Float, color: Int = 0xffeef3ff.toInt()) =
        TextView(this).apply { text=s; textSize=size; setTextColor(color) }
    private fun put(vararg entries: Pair<String, Any>) {
        fun applyTo(e: SharedPreferences.Editor) { entries.forEach { (k,v) ->
            when(v) { is Float -> e.putFloat(k,v); is Boolean -> e.putBoolean(k,v) }
        } }
        prefs.edit().also { applyTo(it) }.apply()
        XposedServiceSource.edit { applyTo(it) }
        controls.forEach { it() }
    }
    private fun style(param: String) = PrefKeys.styleOverride(PrefKeys.KEYBOARD,param)
    private fun preset(mode:Int) {
        val values = when(mode) {
            0 -> floatArrayOf(12f,12f,40f,65f,0f,100f)
            1 -> floatArrayOf(28f,8f,30f,55f,0f,0f)
            else -> floatArrayOf(40f,40f,55f,75f,0f,0f)
        }
        put(style(PrefKeys.BLUR_RADIUS) to values[0], PrefKeys.KEYBOARD_TINT to values[1],
            PrefKeys.KEYBOARD_KEY_TINT to values[2], PrefKeys.KEYBOARD_ACCENT_TINT to values[3],
            style(PrefKeys.RIM) to values[4], style(PrefKeys.REFLECTION) to values[5])
    }
    override fun onCreate(b:Bundle?) {
        super.onCreate(b)
        prefs=PrefsStorage.of(this)
        if(!prefs.contains(PrefKeys.ENABLED)){
            put(PrefKeys.ENABLED to true, PrefKeys.KEYBOARD to true)
            preset(0)
        }
        val sc=ScrollView(this).apply { setBackgroundColor(0xff080c14.toInt()); isFillViewport=true }
        page=LinearLayout(this).apply { orientation=1; setPadding(dp(22),dp(24),dp(22),dp(30)) }
        sc.addView(page); setContentView(sc)
        window.statusBarColor=0xff080c14.toInt(); window.navigationBarColor=0xff080c14.toInt()
        page.addView(text("G L A S S B O A R D",13f,0xffa6c9ff.toInt()))
        page.addView(text("Native glass",35f).apply { setTypeface(typeface,Typeface.BOLD) })
        page.addView(text("GlassLayer 1.4.0 renderer · Samsung port",14f))
        page.addView(Switch(this).apply {
            text="Enable keyboard glass"; setTextColor(Color.WHITE)
            isChecked=prefs.getBoolean(PrefKeys.ENABLED,true)
            setOnCheckedChangeListener { _,v -> put(PrefKeys.ENABLED to v) }
        })
        listOf("GlassLayer original lighting","Live Blur","Frosted Glass").forEachIndexed { index,name ->
            page.addView(Button(this).apply { text=name; isAllCaps=false; setOnClickListener { preset(index) } })
        }
        slider("Blur radius",style(PrefKeys.BLUR_RADIUS),60,12)
        slider("Panel tint",PrefKeys.KEYBOARD_TINT,100,12)
        slider("Key tint",PrefKeys.KEYBOARD_KEY_TINT,100,40)
        slider("Accent key tint",PrefKeys.KEYBOARD_ACCENT_TINT,100,65)
        slider("Rim lighting",style(PrefKeys.RIM),100,0)
        slider("Reflection",style(PrefKeys.REFLECTION),100,100)
        page.addView(EditText(this).apply { hint="Test Samsung Keyboard here"; setTextColor(Color.WHITE); setSingleLine(true) })
        page.addView(text("Enable this module in an Xposed framework with API 101+ and scope Samsung Keyboard only. Disable the old GlassBoard module first, then restart your keyboard. Full optical refraction is not enabled in the upstream keyboard path.",13f))
        page.addView(text("Samsung adaptation by s23_hype\\nOriginal rendering: GlassLayer by DrDisagree (GPL-3.0)\\nOriginal credits: Kyant / AndroidLiquidGlass (Apache-2.0)",13f,0xffa6c9ff.toInt()))
    }
    private fun slider(name:String,key:String,max:Int,default:Int){
        val label=text(name,15f); page.addView(label)
        val bar=SeekBar(this);bar.max=max;page.addView(bar)
        var syncing=false
        val update:()->Unit={
            syncing=true
            val v=prefs.getFloat(key,default.toFloat()).toInt().coerceIn(0,max)
            bar.progress=v;label.text=name+" · "+v
            syncing=false
        }
        controls.add(update);update()
        bar.setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener{
            override fun onProgressChanged(s:SeekBar,p:Int,user:Boolean){label.text=name+" · "+p;if(user&&!syncing)put(key to p.toFloat())}
            override fun onStartTrackingTouch(s:SeekBar){}
            override fun onStopTrackingTouch(s:SeekBar){}
        })
    }
}
''')
# Clarify what was modified and retain upstream licensing/credits.
write(root/"GLASSBOARD-PORT.md",'''# GlassBoard 0.5 port
Modified from GlassLayer 1.4.0 by DrDisagree, original commit bd2e7ceeace2ecf05703bf847901eecbf8b96ff5 (GPL-3.0).
https://github.com/Mahmud0808/GlassLayer
Modifications: Samsung HoneyBoard-only scope and lifecycle, floating panel bounds and corners, settings activity, independent application ID.
The upstream native keyboard blur slab, underlay, rim and liquid glass shader are retained; the original keyboard path uses native blur and lighting rather than captured-backdrop optical refraction. No display capture is activated.
Original license, README and third-party notices are retained in this source bundle.
''')
print("Samsung-only GlassLayer port patched successfully")
