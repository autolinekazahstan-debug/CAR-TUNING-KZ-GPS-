# Roadmap

## M0 — Repository and technical baseline
- [x] Define product scope and constraints.
- [x] Document architecture and technology candidates.
- [x] Add automated Android build workflow.
- [x] Validate Android debug build on GitHub Actions.

## M1 — Head-unit GPS diagnostic APK
- [x] Android project skeleton and launcher activity.
- [x] Runtime location permission flow.
- [x] GPS and network provider status.
- [x] One-shot coordinate request initiated by a visible button.
- [x] Display coordinate, accuracy, provider, and timestamp.
- [x] Stop updates after first fix or 25-second timeout.
- [x] Produce a debug APK artifact after CI passed.
- [ ] Test on at least one Android head unit and one phone.

## M2 — Remote request prototype
- [x] Select MQTT/Mosquitto as the prototype relay.
- [x] Add local-only Docker Compose broker configuration.
- [x] Add password authentication and separate demo agent/owner ACLs.
- [x] Define command, telemetry, and status topics plus request expiry/replay rules.
- [ ] Add per-vehicle credential provisioning and QR pairing.
- [ ] Implement Android MQTT client and authenticated response handling.
- [ ] Implement visible remote-availability foreground service.
- [ ] Add TLS reverse-proxy deployment configuration.
- [ ] Verify remote request on two different mobile networks.

## M3 — Android phone client
- [ ] Vehicle list and pairing flow.
- [ ] Locate-now screen.
- [ ] Last-known location with stale-data warning.
- [ ] MapLibre integration with compliant tile source.

## M4 — iPhone access
- [ ] Installable PWA with matching core interface.
- [ ] MQTT.js connection over WSS after TLS endpoint is ready.
- [ ] Test iOS Safari behavior and document background limitations.

## M5 — Optional trip history
- [ ] Evaluate Traccar Client SDK integration and compatible upload endpoint.
- [ ] Explicit opt-in and visible tracking status.
- [ ] Configurable sampling and stationary detection.
- [ ] Self-hosted Traccar Server evaluation.
- [ ] Trip and stop timeline.

## Release gates
- No release claim without a successful build.
- No location transmission without authenticated pairing and TLS.
- No anonymous broker or shared customer credentials.
- No hidden tracking or misleading "live" status.
- No APK published as production until hardware tests pass.
