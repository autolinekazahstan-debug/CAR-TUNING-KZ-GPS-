# CAR TUNING KZ GPS

Open-source-first vehicle location system for Android head units, Android phones, and iPhone (PWA first).

## Current status

- Android GPS diagnostic app: first debug APK builds successfully in GitHub Actions.
- Self-hosted MQTT relay: local-only Mosquitto Docker Compose prototype with password authentication and role-separated demo ACL.
- iPhone PWA: installable web client scaffold using MQTT.js and MapLibre GL JS. It needs a TLS-protected WSS broker and a compatible head-unit agent before live requests can work.

## Product principles

- No paid map SDK, paid GPS API, Firebase dependency, or mandatory subscription.
- Location is requested on demand by default; continuous trip history is a separate, explicit opt-in mode.
- The owner must knowingly pair and authorize every phone.
- Never hide tracking, bypass Android permission prompts, or silently enable location.
- Show the timestamp of every position; stale positions must never be presented as live.
- Russian and Kazakh localization are required for the product.

## Components

| Component | Technology |
|---|---|
| Head-unit GPS Agent | Kotlin, Android LocationManager |
| Remote command relay | Eclipse Mosquitto MQTT |
| Android phone client | Kotlin / Jetpack Compose (planned) |
| iPhone client | PWA, MQTT.js, MapLibre GL JS |
| Map renderer | MapLibre |
| Optional trip history | Traccar Client SDK / Traccar Server evaluation |

## Build

Android: open the repository in Android Studio, sync Gradle, and run the `app` configuration.

iPhone PWA:
```sh
cd web
npm install
npm run dev
```

Self-hosted relay setup: see [server/README.md](server/README.md).

## Documentation

- [Architecture](docs/ARCHITECTURE.md)
- [Remote protocol](docs/REMOTE_PROTOCOL.md)
- [Roadmap](docs/ROADMAP.md)
- [Open-source technology review](docs/TECHNOLOGY_REVIEW.md)
- [Privacy and security](docs/PRIVACY_SECURITY.md)
- [iPhone PWA](web/README.md)
- [MQTT relay](server/README.md)
