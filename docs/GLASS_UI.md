# D-STREAM Glass UI

## Phase 01 — foundation

Implement opaque frosted gradients, highlight edges, and text contrast safeguards in the existing phone View toolkit. Standard cards, standalone toggle rows and unselected radio rows use the new surface. Selected and semantic status colors remain unchanged. No live backdrop blur or additional frame buffers. Theme preferences, RTL layout, interaction handlers and protocol code remain unchanged.

Tests: light/dark contrast samples, fallback and blend bounds. Reuse existing build, unit tests, APK retirement audit and protected CarLife baseline gate. No claim of rendering verification until screenshots and device checks exist.

## Next phases

02. Phone dashboard layout and status hierarchy.
03. Phone connection and settings screens.
04. Independent car launcher glass composition, large touch targets, portrait/landscape adaptation.
05. Accessibility, screenshot/device verification and performance regression.

All changes on a separate design branch; main is the accepted retirement baseline. Physical CarLife compatibility and independent-display activation remain unverified.

## Visual direction — restrained automotive glass

Original signal-lane D monogram, strong typography, calm neutral surfaces, single state accent, thin rules and modest rounded corners. Avoid neon, decorative gradients, floating orbs, oversized pill collections, fake metrics and repeated card grids. Existing light/dark/medium themes remain. Glass is a low-cost simulated surface, not live transparency.

## Phase 02 — phone dashboard (initial implementation)

Rebuilt header and status hierarchy in HomeScreen. One glass status panel, neutral logo tile, live state title allowed to wrap, action controls immediately following status, compact technical state rows with dividers and wrapping secondary labels. The full body scrolls on small screens and large text settings. Header follows locale direction, wordmark remains LTR. Original status provider, button handlers, activation flow and updater callbacks remain unchanged. No invented status data. New vector mark is original to D-STREAM; launcher icon and other screens are not yet redesigned. Build, visual device screenshots and layout/accessibility checks pending.

### Phase 02 — palette integration

Foundation accepted by CI run 47172513098 (source/build passed, protected CarLife and APK retirement gates passed). Graphite, silver and steel-blue tokens now replace the inherited amber identity in light, dark and medium View themes. Semantic success, warning and error tokens remain intact. Glass gradient tests now cover 21 samples in each of the three palettes. Other hardcoded drawable and Compose colors still need review. No visual screenshot or device verification yet. Dashboard and palette integration require a fresh build.

### Phase 03 — shared control foundation (implementation, verification pending)

Introduced shared phone View dimensions, type scale, icon sizes and motion duration. Shared buttons now use restrained 16dp corners rather than full pills, with a 48dp minimum touch height and wrap-content height to accommodate larger fonts and translated labels. Home dashboard uses shared status type and page spacing; its active-state spinner respects the system's disabled animation setting. Action callbacks, theme selection, activation and transport code are unchanged. Unit tests cover touch-height clamping and design hierarchy; actual rendered text, TalkBack, RTL, focus and screenshots still require device/emulator verification. This is a shared control foundation, not a completed migration of every settings screen.
