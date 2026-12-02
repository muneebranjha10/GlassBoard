# GlassBoard original-renderer port (experimental)

Based on [GlassLayer 1.4.0 by DrDisagree](https://github.com/Mahmud0808/GlassLayer), pinned to bd2e7ceeace2ecf05703bf847901eecbf8b96ff5. GPL-3.0. Original attribution and third-party notices retained. Samsung adaptations by s23_hype.

The build checks out the original upstream source, applies port/patch.py, and uploads the complete corresponding modified source plus the APK. No replacement keyboard, no screen capture activated, no key logging. Only Samsung HoneyBoard is scoped.

This port preserves the original keyboard slab, blur, draw underlay and rim rendering, adapts panel geometry for Samsung floating mode and provides keyboard-only settings. The upstream keyboard path explicitly disables full optical backdrop refraction; this is not a claim that the shader refracts other apps through Samsung Keyboard.

Requirements: Android 16+, a modern libxposed 101+ framework, Samsung Keyboard. Disable legacy GlassBoard before enabling the port. No device testing yet.
