# GlassBoard · Stock Glass by s23_hype

v1.3.0 restores native Samsung Keyboard (HoneyBoard) layout, shapes, number-row preference, labels, font, emojis, icons and actions. Only glass background effects remain: Liquid Glass lighting, Live Blur, Frosted Glass, optional toolbar backgrounds and individual key blur. No screen capture, key logging or internet permission. True optical refraction is not implemented. Firmware controls compositor blur availability.

Upgrade: install the debug APK from Actions, scope only Samsung Keyboard in LSPosed, then reboot or restart the keyboard process. Legacy custom-layout preferences are removed automatically. Separately installed system font/emoji modules are not changed. If Android rejects an upgrade because CI debug signing keys differ, uninstall GlassBoard only and reinstall, then re-enable in LSPosed. Never uninstall Samsung Keyboard.

Build verifies the stock-only hook entry point, APK signature and package. Device compatibility is not proven by compilation. The previous reference-layout work remains in Git history, and the historical separate GPL GlassLayer port is not part of this APK.
