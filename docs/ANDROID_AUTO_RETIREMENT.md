# Android Auto retirement — stage 1

Baseline: v1.0.0-lab (78db37f2cdbb9418f5a304d0d13d397cbfebeaf3). Preserve GPL-3.0 and upstream attribution. No authentication material is to be copied or modified.

## Disposition

| Class | Components | Decision |
|---|---|---|
| Remove from runtime | AaConnector, AA host construction, AA mode selection, AA server probes and shadow navigation | Retired in stage 1; legacy connector regression fixture remains in test scope only. Original implementation recoverable from baseline history. |
| Keep | CarLifeSession, Protocol, Proto, USB transport, BridgeHost, desktop display source | Required for independent operation. |
| Keep / extract | AaBridgeCore, VideoMode, AaTranscoder, GlRelay, RefDecoder, Transcode, SpsCrop, Idr*, CavlcTables, VideoPacing, BitratePolicy, ThermalThrottle, FeedQueue, Touch*, Equalizer, MusicResampler, PhoneMicCapture, MediaChunk, MusicRate, VoiceChunk, VolumeSwipe, RailSwipe, DesktopVideo*, DesktopNavHints, CarPreset | Shared media, input, geometry and recovery; preserve regression tests and separate protocol-specific portions before deleting. |
| Possible reuse / reference | AaAudio, AaMeta, AaMic, AapFraming, AapMessages, AapSession, AapTls, AaProjectionDecoder, AaProbe, AaServerCheck, AaSettings, Aap session tests | Mixed or protocol-specific dependencies remain pending dependency audit. Generic algorithms may be extracted; original code is recoverable from baseline, not to be reused for AA operation. |
| Remove later | Legacy AA UI strings, developer controls, queries and settings, unused adapters and AA-only dependencies | Delete after compile-time reference audit and successful tests. |

## Acceptance gates

- Legacy mode preferences never select AA; no fallback for older OS. Independent source currently requires Android 13/API 33, so minimum SDK raised for this branch.
- No production AA connector or shadow navigation session creation.
- All existing relevant regression tests run; no publication or merge before validation.
- Follow-up: remove remaining AA-only production types, manifest queries, UI strings, protocol paths and test fixtures after extracting shared components. No production-complete claim from stage 1.
- Vehicle functionality and independent display activation remain unverified. No change to CarLife authentication or existing release assets.

## Stage 3 — transport isolation

- Moved the AAP socket session, its options/statistics, and active loopback probe to JVM test sources. Shared display/input contracts remain in the main source set.
- Removed the obsolete Android Auto certificate provisioning task from the Android app build. TLS fixtures remain test-only; no credential material is copied.
- Stage 1 and stage 2 CI runs 47150146409 and 47150941702 passed. Stage 3 compilation and regression tests are pending.
- Remaining scope: inspect and remove unused production TLS, metadata and settings adapters, references in launcher and UI, and separate useful shared protocol constants from legacy AA types. No field compatibility claim.

## Stage 4 — TLS and framing isolation

- Stage 3 CI run 47152059956 passed both jobs.
- Production reference scan at stage 3 found AAP TLS types used by the obsolete credential loader, but no remaining live session consumer. The loader, its self-test and obsolete certificate-specific error mapping were removed.
- AapTls and AapFraming relocated to JVM regression fixtures. Legacy permissive trust manager is test-only and is not an acceptable security pattern for new engines.
- Generic setup error messages retained; CarLife authentication files unchanged. Shared AapMessages constants and AaPrefs still require separation; no complete retirement claim yet.
- Stage 4 build and tests pending; do not merge to main until verified.

## Stage 5 — message and geometry contract isolation

- Stage 4 build and source jobs passed in CI run 47153249920.
- AapMessages, its protobuf writer and service-discovery serializer retained in JVM test scope, with the original display-geometry adapter moved to a test extension.
- Seven production consumers now depend on SharedMediaInput; existing numerical touch and media identifiers and diagnostic labels are preserved. Three new regression tests cover the shared identifiers.
- Shared geometry and CarLife protocol files are preserved. Legacy metadata parsing and preferences remain in production and need further review; no complete retirement claim.
- Stage 5 validation pending. No production release or main merge.

## Stage 6 — preferences and metadata isolation

- Stage 5 build and source jobs passed in CI run 47153996884.
- Removed obsolete AA certificate selection, AA service-discovery vehicle make setting, legacy AA app catalog UI and its warning preference. Existing CarLife car profiles, geometry, audio, touch and recovery preferences remain intact.
- Moved the legacy AAP metadata wire parser and maneuver mapping to test-only extensions, retaining shared media/navigation types, CarLife maneuver codes, glyph mapping and MetaRelay in production.
- Legacy app catalog retained in test scope for historical regression coverage; not exposed as a production feature.
- Stage 6 compilation and tests pending. Remaining: shared type names, old runtime state/UI diagnostics and references, and final APK audit. No main merge or publication.

## Stage 7a — remove inactive runtime adapters

- Stage 6 source/build jobs passed in run 47154914000.
- Removed inert shadow navigation adapter and all production references in bridge, embedded navigation and launcher. Independent CarAppHost and embedded navigation remain intact.
- Removed inactive server check adapter, its UI polling and manual check action. Preserved generic counters and regression tests. Legacy no-op call removed from test fixture.
- Added APK DEX audit for 13 retired runtime type descriptors; the audit runs after full compilation and unit tests. This is targeted evidence, not proof of complete retirement.
- Remaining stage 7 work: legacy onboarding/home state paths, shared naming and residual protocol-specific code. Stage 7a build pending; do not merge main.

## Stage 7b — independent onboarding and dashboard

- Stage 7a CI run 47155700046 passed source and build jobs. Actual APK scan: 17 DEX files, 13 retired type descriptors absent.
- Removed unreachable AA dashboard renderer, startup instructions and related UI state, retaining independent display status, activation, diagnostics and update display.
- Onboarding always uses independent display setup, even for legacy mode arguments. Existing onboarding regression tests now verify migration and absence of retired steps.
- Removed obsolete external-box AA hint and AA diagnostic action. Legacy enum, historical diagnostic logic, unused step definitions and shared names remain for subsequent review. No change to CarLife authentication.
- Stage 7b validation pending. No main merge or publication.

## Stage 7c — shared contracts (part 1)

- Stage 7b source job passed; build compiled but 1 of 1388 unit tests failed in run 47156733506. The assertion expected the obsolete Android Auto mode for a null onboarding entry. The independent-only contract requires DESKTOP instead. Corrected the assertion and added coverage of every stored mode and entry point; no tests removed.
- Renamed AaVideoSink and AaPeer to DisplayVideoSink and DisplayInputPeer, moved production declarations into DisplayContracts.kt, and updated all source/test Kotlin references found in the stage 7b archive. Signatures and behavior unchanged.
- Removed three unused AA action functions and preserved the transcode self-check. Expanded DEX audit from 13 to 15 types.
- Stage 7c validation pending; other shared type names and legacy diagnostic state remain. No main merge or publication.

## Stage 7d — wireless AA box retirement

- Stage 7c source/build jobs passed in run 47157481140, including the corrected onboarding test and 15-type DEX audit.
- Source inspection found an additional Android Auto wireless handshake in the smartBox connection path. Removed service connector lifecycle and retries; explicitly reject retired BOX and BOX_AUTO commands without falling through to USB or stopping an existing session.
- Removed BoxConnector from production and relocated BoxHandshake to test scope. Existing source history retains the connector for reference. Existing box framing tests remain unchanged.
- Blocked automatic box entry points and new box selection, and disabled firmware launch. Existing BOX preference remains readable for migration; switching to an offered replacement uses existing profile-switch behavior. Other CarLife transports are not removed in this batch. Dormant firmware/UI code and historical policies still require further cleanup.
- Expanded DEX audit to 18 types. Stage 7d compilation and validation pending. No change to CarLife authentication or main release.

## Stage 7e — retired box firmware and settings cleanup

- Stage 7d source/build jobs passed in run 47161197272. APK audit: 17 DEX files, 18 retired types absent.
- Removed SmartBox firmware controls, permission callbacks, progress cards, purchasing link and connection actions from the settings screen. Removed BoxFlasher implementation and moved BoxFlashProto and BoxFw to test-only source; retain chunking and file validation regression tests and historical source.
- Removed unreachable Bluetooth box dispatch and unused box firmware preferences. Legacy BOX mode remains readable solely to prompt an explicit supported replacement, preserving profile-switch behavior. Other CarLife transport modes unchanged.
- Expanded APK audit to 21 type descriptors. Historical WlScreenLogic and WlPolicy still contain legacy branches; a further source audit is needed. Stage 7e compilation and tests pending. No main merge, firmware execution or release publication.

## Stage 7f — connection policy and migration model

- Stage 7e source/build jobs passed in run 47161960053. APK audit: 16 DEX files, 21 retired type descriptors absent.
- Removed box reconnect timers and active ACL dispatch from the production policy. Historical retry algorithms retained in a JVM test fixture with existing regression checks. Production ACL policy returns null for legacy BOX and receiver respects the result.
- Removed box-only screen actions, state types and rendering branches. A stored BOX preference can only display connection choice; all five link stages and sixteen combinations of device/network/Bluetooth/hotspot flags are tested (80 combinations). Retained original screen model and regression tests in test scope for reference. USB/CarLife protocol and authentication untouched.
- BOX enum remains a migration marker, not an active transport. Stage 7f validation pending. Remaining retirement work includes review of residual legacy naming/resources and final verification; no main merge or publication.

## Stage 7g — legacy upgrade screens and independent navigation

- Stage 7f source and build passed in run 47163061227. APK audit: 16 DEX files, 21 retired types absent.
- Removed obsolete 2.6/3.0/4.0 upgrade dialogs, their debug launch routes, three unused preferences, and 15 dedicated string resource files across five locales. Original UI is recoverable from the baseline; pure historical startup decisions and tests remain test-only.
- New StartupPolicy restricts automatic setup to a fresh normal launch, covered by all 16 input combinations. USB startup and restored/debug launches retain existing setup suppression.
- Google Maps continues through the independent embedded-display path; AA-only instrument-cluster hints and server prompt removed. Old hint preferences for unsupported apps are ignored rather than reported as active. Other supported navigator hint paths remain unchanged. Historical shadow decision rule remains test-only.
- Stage 7g build and regression verification pending. Residual historical readiness steps and shared identifiers/resources require review; this is not proof of complete removal or field compatibility. No changes to CarLife authentication or main.

## Stage 7h — remove retired setup steps

- Stage 7g source/build passed in run 47164351942; APK audit reported 16 DEX files and 25 retired types absent.
- Removed AA developer settings, unknown-source setup and legacy head-unit server startup from StepId, Readiness, OnboardingScreen and instructional mock screens. Existing normal Android permission, battery, independent display activation and CarLife profile steps preserved.
- Removed dedicated retired setup resources in five locales. Updated readiness and onboarding tests to assert absence of the three retired keys, all valid steps registered uniquely, and independent path consistency. Original tests and mock screens remain recoverable from stage 7g history.
- Stage 7h validation pending. A migration-only BridgeMode enum, shared historical identifiers and other unused resource strings still exist; no complete retirement or vehicle compatibility claim. Current independent display activation requirements remain unchanged. No main merge or publication.

## Stage 7i — foreground status and server diagnostics retirement

- Stage 7h source/build passed in run 47165550998; APK audit: 16 DEX files, 25 retired types absent. Both source archives passed SHA256 verification on independent extraction.
- Removed legacy AA home-state monitor and notification fallback; foreground service uses independent display and CarLife status from startup. Shared presentation types remain production; historical pure HomeLogic and server-check policies remain test-only, with existing tests preserved.
- Removed obsolete server-worked preference, failure tracker and certificate/self-test diagnostic fields. Test-only AA connector now owns its own failure tracker. Actual independent setup-error and media counters preserved.
- Expanded APK audit from 25 to 32 descriptors. Stage 7i validation pending. Legacy mode enum and other shared historical names remain; no complete retirement or vehicle compatibility claim. No main merge or publication.

## Stage 7j — single independent bridge mode

- Stage 7i source/build passed in run 47166366787; APK audit: 16 DEX files, 32 retired type descriptors absent. Both stage 7i source archives independently verified against supplied SHA256SUMS locally.
- Removed ANDROID_AUTO enum member and unreachable mode-summary fallback. Legacy persisted key `aa` and other unknown keys still parse to DESKTOP; regression test verifies an actual stored legacy key and rewrite to `desktop`. Minimum SDK and activation requirements unchanged.
- Clarified five live resource labels in all five locales: Bluetooth and location hints, automatic media chunk size, audio chunk description, UI scale. Retained resource identifiers and values of actual settings. Removed obsolete manifest comments, not network permissions.
- Added CI source contract guard for single bridge enum mode, absence of production BridgeMode.ANDROID_AUTO references and retired package query. Existing 32-type APK guard remains. Remaining unused resource strings and shared historical names require final review. No claim of complete removal, successful stage 7j build, or vehicle compatibility yet; no main merge or publication.

## Stage 8a — independent acceptance gate

- Stage 7j source/build passed in run 47167270547, including the independent-only mode contract and APK audit of 16 DEX files / 32 retired descriptors.
- Compared baseline V1.0.0-lab and stage 7j archives locally: Protocol.kt, Proto.kt, Handshake.kt, ProtocolHandshake.kt, CarLifeSession.kt, link/CarTransport.kt, link/StreamTransport.kt byte-identical. Added a repeatable SHA-256 guard for these seven paths, 16 retired production file paths, independent mode and manifest package-query checks. No authentication material changed or copied.
- Stage 7j achieves the targeted retirement gates; historical names, unused resources, test fixtures and independent AndroidX Car App host remain. These do not imply a running Android Auto transport; some user-visible text still needs cleanup. Actual phone/vehicle activation and USB display compatibility remain untested. Stage 8a build pending. Do not merge or publish until verified.

## Stage 8b — acceptance evidence and final text cleanup

- Stage 8a passed source/build in run 47168037035. Verified the downloaded JUnit archive directly: 135 XML suites, 1,397 tests, 0 failures, 0 errors, 0 skipped. Source gate confirmed 7 protected baseline files, 16 retired production paths absent, and the single independent bridge mode. APK gate confirmed 32 targeted retired descriptors absent across 16 DEX files.
- Reviewed the stage 8a source archive. Corrected four fallback display status messages and three video setting descriptions in all five locales; removed seven obsolete setting resource keys where source/test reference scan found no references. Shared settings identifiers, historical test fixtures and their resource dependencies were preserved. Existing AndroidX Car App host is not the retired AA transport; its platform compatibility and authorization need separate validation. Independent display activation and physical vehicle tests remain unverified.
- Stage 8b changes require a fresh build and test pass. Acceptance is scoped to removal of the former Android Auto runtime, not absence of every historical string or class name. No field compatibility claim or release publication. Keep main unchanged until latest verification succeeds.
