# Project status — CAR-TUNING-KZ-GPS

Last reviewed: 2026-12-26. Default branch: `main`.

## Реализовано
- Android app, PWA client and server-side MQTT/config foundation.
- CI fixes for the Mosquitto image tag and Caddy validation command.
- Latest observed CI run 51840728541 passed Android APK, PWA and server-config jobs.

## В работе
- QR pairing and live MQTTS round-trip validation.
- Android owner app and iPhone PWA validation on real devices.

## Запланировано
- Opt-in trip history with explicit retention/privacy controls.
- Physical installation and reconnect testing across Wi-Fi/cellular conditions.

## Блокеры
- CI success does not prove GPS accuracy, MQTTS reliability or mobile background behavior on real devices.
- No trip history or continuous location tracking should be enabled without explicit opt-in.
