# GlassBoard · by s23_hype

Experimental LSPosed visual module for native Samsung Keyboard (HoneyBoard).
Three selectable styles: Liquid Glass (optical-style rim and translucent fill, not true refraction), Live Blur, Frosted Glass. Samsung compositor blur is requested on the keyboard panel only; availability depends on firmware. No screen capture, no key logging, no internet permission. Original IME remains installed.

## Install
Download the debug APK from Actions, install, enable module in LSPosed and select Samsung Keyboard only, then restart Samsung Keyboard or reboot once. Open GlassBoard and adjust settings. If blur is unsupported the keyboard uses its original background. Turn off the module in LSPosed if anything goes wrong. First experimental release, not device-tested. 

## v0.2
Reworked lifecycle and window discovery using resource names verified in the supplied HoneyBoard APK. Native Android background blur drawable preferred, Samsung blur as fallback; translucency remains if neither API is available. Reference architecture reviewed: Glass Layer by drdisagree (GPL-3.0); implementation written independently, no source copied. No capture of screen or input. LSPosed logs show panel discovery and requested backend, not proof of compositor output. True optical refraction is not yet implemented.
