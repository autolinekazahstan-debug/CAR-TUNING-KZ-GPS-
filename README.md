# CAR TUNING KZ GPS

Open-source-first vehicle location system for Android head units, Android phones, and iPhone (PWA first).

## Current milestone: GPS Agent diagnostic MVP

The first deliverable is a small Android app for the head unit that:
- requests location permission transparently;
- checks whether the GPS provider is enabled;
- obtains one location fix only after the user presses **Получить координаты**;
- displays latitude, longitude, accuracy, provider, and timestamp;
- stops location updates immediately after the first fix or timeout.

This milestone deliberately does **not** transmit location over the internet. It validates the head unit's GPS hardware and Android location stack before remote messaging is introduced.

## Product principles

- No paid map SDK, paid GPS API, Firebase dependency, or mandatory subscription.
- Location is requested on demand by default; continuous trip history is a separate, explicit opt-in mode.
- The owner must knowingly pair and authorize every phone.
- Never hide tracking, bypass Android permission prompts, or silently enable location.
- Show the timestamp of every position; stale positions must never be presented as live.
- Russian and Kazakh localization are required for the product.

## Planned components

| Component | Initial technology |
|---|---|
| Head-unit GPS Agent | Kotlin, Android LocationManager |
| Android phone client | Kotlin / Jetpack Compose (later milestone) |
| iPhone client | PWA first; native iOS only if distribution funding permits |
| Map renderer | MapLibre |
| Map data | OpenStreetMap-compatible tiles, respecting provider terms |
| Remote messaging | To be selected after connectivity prototype; MQTT/Mosquitto is a candidate |
| Optional history backend | Self-hosted Traccar or a small custom service |

## Build

Open the repository in Android Studio, let Gradle sync, then run the `app` configuration on an Android device or head unit.

The diagnostic app supports Android API 23+ and uses the platform location provider, so Google Play Services are not required.

## Documentation

- [Architecture](docs/ARCHITECTURE.md)
- [Roadmap](docs/ROADMAP.md)
- [Open-source technology review](docs/TECHNOLOGY_REVIEW.md)
- [Privacy and security](docs/PRIVACY_SECURITY.md)
