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


## Revised product contract — six slots, setup-first phone experience (2026-12-03)

The phone UI is a first-run setup and later settings utility, not a daily driving dashboard. Normal use should be automatic USB connection, foreground connected-device service with a notification, and no requirement to keep the phone activity open. Respect Android permission prompts, service startup restrictions, force-stop, reboot and OEM battery limits. Screen-off and reconnect behavior require physical tests; existing independent-display activation is not yet eliminated.

Car home has exactly six ordered roles: Google Maps; the phone's default dialer; three distinct installed launchable apps chosen by the user; Gemini voice assistant. Gemini is a command entry point, not an ordinary fourth favorite. Empty/uninstalled slots remain explicit; no silent substitute. Phone setup owns selection; car screen does not expose the unrestricted app catalog in the target UI. Existing launcher remains until the six-slot replacement is wired and verified.

Voice: use installed/configured system Gemini and documented Android intents/deep links and supported connected apps. Test navigation to a destination, calling a contact, opening selected apps and supported in-app actions. Do not claim arbitrary third-party control, intercept private Gemini output, bypass permissions, fake an active assistant or continuously capture microphone audio. Unsupported operations remain explicit. Gemini may require internet/account/Google services; D-STREAM does not need to introduce its own remote service. Minimize distraction and preserve Android confirmation for sensitive actions. Do not activate video while driving without a verified safe condition.

Implementation sequence replaces the previous dashboard-centric plan: 1) six-slot profile contract and persistent optional choices; 2) first-run app picker, permissions and assistant readiness; 3) USB/service lifecycle tests and headless normal operation; 4) six-slot car launcher and launch restrictions, preserve adaptive rendering; 5) Gemini invocation and per-app verified action matrix; 6) visual/device/reconnect and performance acceptance. Scope change approved by user's new requirements; phase 1 implemented as a pure model and storage, not yet connected to existing UI. Legacy launcher favorites remain preserved pending explicit migration. Phase 02 dashboard/palette CI run 47173663714 passed source/build; dashboard is now treated as setup/status screen rather than daily usage.

### Clarified product contract — phone settings and automatic USB / compatible Wi-Fi

The phone application is only for first-time setup and later configuration, including choosing or changing the three optional apps at any time. The six car slots are not an unrestricted app browser. Persist edits locally; leave missing/unselected slots explicit. Normal compatible USB or Wi-Fi car connection should start the bridge automatically without requiring the owner to open D-STREAM; after initial setup, phone UI remains optional. Wi-Fi must be a supported vehicle transport with the previously configured vehicle/network and permissions, not any Wi-Fi network. Existing WIRELESS_BETA remains a feature gate pending verification. Android USB authorization, foreground service notification, system startup and battery constraints still apply. No Android Auto, external hardware or D-STREAM remote server reintroduced.

Phase 01 profile CI run 47177690049 passed source and build. Phase 02 initial phone UI now includes DriveProfileScreen, a catalog of installed enabled/exported launcher activities, default dialer lookup, fixed role rows, immediate local persistence, duplicate/reserved-app rejection and a permanent settings entry. First normal launch offers the profile after existing setup; USB/debug/restored entry does not open a new profile automatically. Five locales included. Gemini row opens Android default-app settings but does not claim configured assistant or working voice commands. New profile startup gate has 16 test combinations. Prior branch collision was reconciled without overwriting existing design changes. Physical auto-start, Wi-Fi compatibility, six-slot car launcher binding, and Gemini actions remain pending. Existing USB path calls Actions.scan and starts BridgeService on permission; Wi-Fi ACL path is gated by configuration and Android service restrictions. Neither transport is changed in this batch. Full phone dashboard simplification and background behavior remain future work.

### Superseding presentation contract — five floating apps and invisible voice role

The user clarified that Gemini does not need a permanent icon. The car home presents exactly five visible app positions (Google Maps, the default phone app, and three apps chosen in D-STREAM phone settings). The sixth logical role is Gemini voice assistance, separate from visible tiles. The phone settings still expose assistant setup/readiness. Use restrained glass surfaces, floating visual treatment, short enter/exit transitions with stable touch targets and reduced-motion support; no perpetual decorative animation. Actual car UI binding and rendering remain pending.

Use the system-configured Gemini assistant for hands-free wake phrase (Hey Google where enabled and supported); do not implement continuous microphone capture or claim a custom wake phrase. Voice goals include opening the selected apps on the car display, navigation, contact calls, WhatsApp messages, song search and playback, volume and app switching. Verify each action end-to-end, including display targeting, screen lock, microphone/audio routing, permissions, network, and app-specific capabilities. Gemini device assistance does not provide a general third-party API to intercept every spoken command; unsupported app actions or display routing remain explicit limitations. No invented ready/listening indicator. Preserve platform confirmations, privacy and safe driving constraints. Sources: https://support.google.com/gemini/answer/14576209 and https://developer.android.com/reference/android/service/voice/VoiceInteractionService.html .

Implemented pure DriveProfile.visibleApps / voiceSlot separation and a regression test for both assistant readiness states. Existing phone profile settings remain. No operational Gemini integration or floating car launcher is claimed yet. Previous phone picker CI must complete; new changes require their own acceptance.

### Clarification — free-floating positions, not stationary tiles

The five app bubbles must have independent free coordinates rather than permanent grid slots. A balanced initial arrangement adapts to the available car viewport; subsequent moves can travel in both axes, within bounds, with collision avoidance. An optional slow drift is only eligible when stationary state is verified and motion is allowed; freeze actual hit targets during touch, when reduced motion is requested, or when vehicle motion state is unknown. No fixed-cell swapping and no animated assistant icon. Implemented FloatingAppLayout as a pure geometry and movement engine, with tests for multiple viewport shapes, free movement, segment collisions, target bounds and motion gates. Rendering, gesture integration, persistent free positions, safe stationary-state evidence and device verification are not yet implemented. Never claim the UI is already floating until actual launcher integration passes.

### Ambient free movement — continuous, quiet, randomized

Each of the five floating app positions has an independent slowly changing trajectory. AmbientAppMotion uses a seeded random generator, individual target directions and speeds, 3–7 second target intervals, bounded turning and acceleration, and collision-safe segment moves. Target speeds are 1.2–3 dp/s with gradual starts; a blocked bubble redirects without a sudden position change. Frame displacement is capped, including after suspension. No synchronized looping pattern or mandatory grid. The visual engine must pause on touch, while a foreground app is open, when reduced motion is enabled, or when parked state is not verified. These values are initial engineering defaults, subject to visual and device testing. Three unit tests exercise 18,000 simulated frames across seeds, reproducibility and suspend/resume gates. This is the pure movement engine, not yet a live Compose integration; actual frame cadence, resource use and vehicle-state verification remain pending. No Gemini or protocol changes.
