# D-STREAM

**Android Auto / STREAM — one shared core, connected to the original car screen through Baidu CarLife.**

D-STREAM is an independent Android project derived from [HeadSwap](https://github.com/YegorkaPomidorka/headswap). Its target architecture combines two operating modes, smart control, shared media and connection components, and wired or wireless CarLife transport.

## Architecture V2.1

The following diagram defines the target architecture. It is a design specification, not a claim that every component is implemented or field-tested.

```mermaid
flowchart TD
    subgraph PHONE["ANDROID PHONE"]
        direction LR
        AA["Android Auto"]
        STREAM["STREAM"]
    end

    subgraph SMART["SMART CONTROL LAYER"]
        direction TB
        subgraph S1[" "]
            direction LR
            SD["Screen Discovery"]
            CA["Capability Analyzer"]
        end
        subgraph S2[" "]
            direction LR
            AC["Auto Configuration"]
            DO["Dynamic Optimization"]
        end
        VS["Verified Settings"]
    end

    subgraph CORE["CORE"]
        direction TB
        subgraph C1[" "]
            direction LR
            VE["Video Engine"]
            BE["Bridge Engine"]
        end
        subgraph C2[" "]
            direction LR
            TE["Touch Engine"]
            AE["Audio Engine"]
        end
        subgraph C3[" "]
            direction LR
            PE["Protocol Engine"]
            SE["Session Engine"]
        end
        subgraph C4[" "]
            direction LR
            DI["Diagnostics"]
            CP["Car Profiles"]
        end
        subgraph C5[" "]
            direction LR
            AD["Adaptive Display"]
            TR["Transport Engine"]
        end
    end

    CL["Baidu CarLife Protocol"]
    subgraph LINK[" "]
        direction LR
        USB["USB AOA"]
        WIFI["Wi-Fi"]
    end
    CAR["ORIGINAL CAR SCREEN"]

    PHONE <--> SMART
    SMART <--> CORE
    CORE <--> CL
    CL <--> USB
    CL <--> WIFI
    USB <--> CAR
    WIFI <--> CAR
```

The smart control layer coordinates policy, discovery and configuration; it does not require media packets to pass through every policy component. The Protocol Engine implements CarLife messaging, while the Transport Engine owns the underlying connection. USB AOA and Wi-Fi are alternative transport paths, subject to receiver compatibility.

## Operating modes

| Mode | Target behavior |
| --- | --- |
| Android Auto | Project an authorized Android Auto session through the shared CarLife bridge. |
| STREAM | Independent application and presentation mode using the shared core, subject to Android permissions and platform capabilities. |

## Smart Control Layer

| Component | Responsibility |
| --- | --- |
| Screen Discovery | Identify the receiver, negotiated resolution, orientation, visible viewport and reported capabilities. |
| Capability Analyzer | Determine the common supported capabilities of phone, transport and receiver; keep unknown capabilities explicit. |
| Auto Configuration | Select a compatible initial configuration and validated fallback. |
| Dynamic Optimization | Adjust supported video quality and resource usage based on measured connection and device conditions, with stability controls. |
| Verified Settings | Track requested, supported, applied and measured values separately; avoid claiming unverified settings are active. |

## Core

| Component | Responsibility |
| --- | --- |
| Video Engine | Capture or receive authorized frames, encode/transcode and deliver video within bounded resource limits. |
| Bridge Engine | Coordinate operating-mode adapters, shared engines, state and events. |
| Touch Engine | Map receiver touch events to the active authorized viewport and input mechanism. |
| Audio Engine | Route supported audio and microphone streams, coordinate interruptions and synchronization. |
| Protocol Engine | Parse, validate and encode Baidu CarLife messages; manage protocol negotiation. |
| Session Engine | Own session lifecycle, cancellation, bounded retries and supported session recovery. |
| Diagnostics | Collect meaningful connection, performance and error evidence without exposing sensitive data. |
| Car Profiles | Maintain local, versioned compatibility profiles based on verified receiver capabilities. |
| Adaptive Display | Adapt portrait, landscape, square, ultrawide and split-screen layouts within the negotiated viewport. |
| Transport Engine | Manage USB AOA and supported Wi-Fi adapters through a common interface, with bounded queues and deterministic cleanup. |

## Architecture summary

| Layer | Count |
| --- | ---: |
| Operating modes | 2 |
| Smart control components | 5 |
| Core components | 10 |
| Total smart control and core components | 15 |
| Transport options | 2 |

## Connection and compatibility

The target is the original car display supporting Baidu CarLife. USB AOA (Android Open Accessory) and compatible Wi-Fi connections are intended transport options. Availability depends on the phone, receiver, protocol negotiation and permissions. Full-panel projection, touch, audio, independent application execution and session recovery are not guaranteed on every vehicle. Preserve OEM functions and platform authorization requirements.

## Development and releases

- [D-STREAM releases](https://github.com/hp8crn9vmd-code/D-STREAM/releases)
- [1.1 Lab Edition](https://github.com/hp8crn9vmd-code/D-STREAM/releases/tag/v1.1-lab) — laboratory prerelease, not a production compatibility claim.
- [1.0.0 Lab Preview](https://github.com/hp8crn9vmd-code/D-STREAM/releases/tag/v1.0.0-lab)
- [Existing architecture documentation](docs/ARCHITECTURE.md) — inherited implementation documentation; distinguish it from the target architecture above.

The repository retains inherited Android code and tooling. The architecture above does not certify that the lab APK implements all 15 components. Each component requires code review, tests and applicable vehicle validation before being marked complete.

## Build from source

The inherited Android build uses Gradle. Consult the checked-in build configuration for the required toolchain and authorized signing configuration.

```sh
cd android
./gradlew assembleDebug
```

## Repository structure

- `android/`: Android application and inherited Kotlin implementation.
- `docs/`: architecture, protocol documentation and engineering references.
- `pc-headunit/`: inherited Python head-unit test tooling.
- `tools/`: development utilities.

## Attribution and license

D-STREAM derives from [HeadSwap by Yegor (YegorkaPomidorka)](https://github.com/YegorkaPomidorka/headswap). Copyright and existing source notices remain applicable. See [LICENSE](LICENSE) (GNU GPL v3.0), the original repository and file-level notices for applicable terms. The inherited `pc-headunit/proto/*.proto` definitions are based on [headunit-revived](https://github.com/andreknieriem/headunit-revived) (AGPL-3.0), as documented by upstream.

The smart control architecture draws on the engineering concepts documented in [DRIVELINK](https://github.com/hp8crn9vmd-code/DRIVELINK); this reference is not a claim that its code has been imported.

[Previous README and retained upstream documentation](https://github.com/hp8crn9vmd-code/D-STREAM/blob/9cf28d27a1264003fa17b1f1e4ec3944464e51d2/README.md) remain available in repository history. Upstream compatibility reports are not D-STREAM test results.

D-STREAM is unofficial and is not affiliated with Google, Baidu or vehicle manufacturers. Respect platform permissions and applicable driving restrictions.
