# GlassBoard · by s23_hype

Experimental classic LSPosed visual module for native Samsung Keyboard (HoneyBoard). Four themes: Liquid Glass (surface lighting, not optical refraction), Live Blur, Frosted Glass and Champagne Glass.

## Current audited preview (1.2.1)
- Phase 1: optional native key surface geometry.
- Phase 2: optional reference QWERTY proportions, with conservative model matching and number-row preference override. Other layouts or incompatible bottom rows retain stock geometry.
- Phase 3: optional installed local font and emoji font support. Exact toolbar, microphone, language icon and action-key styling remain unfinished.
- Native compositor blur is requested where available. Firmware, window opacity and rendering backend determine actual blur. No screen capture, key logging or internet permission.
- No font files bundled; local installed fonts may be stock fonts if the separate font module is not installed. Image-based emojis may be unaffected.

## Installation and verification
Download the debug APK from the successful Build GlassBoard APK workflow. Enable only Samsung Keyboard in LSPosed. Restart the keyboard or reboot after activation and native layout/font changes. Configure options in GlassBoard. A fresh CI debug key may differ from an older build; if Android reports signature mismatch, uninstall the old GlassBoard app first (settings will be reset), then install and enable the new one. Do not uninstall Samsung Keyboard.

The workflow checks width invariants, builds the APK, verifies its signature and LSPosed entry point. These checks do not prove runtime compatibility, exact visual matching, refraction or FPS. Disable the module in LSPosed if needed.

## Source audit
Lifecycle hooks find inherited implementations and filter to HoneyBoardService. Settings fail closed on initial provider failure; the last valid configuration is retained on subsequent transient errors. Stale key and toolbar layers are pruned on layout changes, and model copies are cached with identity checks. Optional typography errors do not tear down the blur engine.

## Historical port
The separate `port/` experiment is not included in the active app build. It remains an archived GPL-3.0 GlassLayer-derived experiment with its original attribution and license; its last build failed because upstream dependencies required a newer SDK. Do not install it alongside the active module.

## 1.2.3 reference rendering
Reference mode uses a dedicated stateful key surface on verified native KeyViewBinding instances, rather than relying on Samsung's cached theme colors. Native label bindings style letters, numeric hints and the symbol-switch label; a recognized Search action can use a text drawable while retaining its original event. Native toolbar, actual language switch, and microphone action are not yet reconstructed. Exact output and hit areas require device verification.
