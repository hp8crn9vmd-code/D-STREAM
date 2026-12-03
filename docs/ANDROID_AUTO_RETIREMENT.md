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
