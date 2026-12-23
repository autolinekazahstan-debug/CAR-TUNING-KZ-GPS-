# CAR TUNING KZ GPS

Open-source-first vehicle location system for Android head units, Android phones, and iPhone (PWA first).

## Current status

- Android GPS diagnostic and remote-agent code are implemented and build in GitHub Actions.
- The head-unit app can connect to an MQTTS endpoint, listen for authenticated locate commands, request one location fix, and publish a response.
- Broker credentials are encrypted using Android Keystore.
- Mosquitto local and optional TLS/Caddy deployment configurations are included.
- The iPhone PWA has an installable shell, MQTT.js request/response flow, and MapLibre integration. It builds in GitHub Actions.

**Not yet field-tested:** live broker round-trip, Android foreground-service behavior on real head-unit firmware, iOS Safari installation, and two-network remote connectivity. The demo broker ACL is not production customer provisioning.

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
| Head-unit GPS Agent | Kotlin, Android LocationManager, Eclipse Paho |
| Remote command relay | Eclipse Mosquitto MQTT |
| Android phone client | Kotlin / Jetpack Compose (planned) |
| iPhone client | PWA, MQTT.js, MapLibre GL JS |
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
