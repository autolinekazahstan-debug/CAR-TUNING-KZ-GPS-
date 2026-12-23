# Roadmap

## M0 — Repository and technical baseline
- [x] Define product scope and constraints.
- [x] Document architecture and technology candidates.
- [x] Add automated Android and web build workflows.
- [x] Validate the Android diagnostic APK build on GitHub Actions.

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
- [x] Define command, telemetry, and status topics plus expiry and replay checks.
- [x] Add Android Eclipse Paho MQTT client.
- [x] Add encrypted broker password storage using Android Keystore.
- [x] Add visible remote-availability foreground service; GPS is requested only after a valid command.
- [x] Add optional TLS MQTT and Caddy WSS deployment configuration.
- [x] Specify one-time QR pairing, local approval, per-client credentials, ACL boundaries, revocation, and security acceptance tests.
- [x] Implement HTTPS enrollment API foundation with five-minute one-time sessions, device bootstrap authentication, local approval, and audit-state records.
- [x] Provision unique owner MQTT credentials and vehicle-scoped ACLs through Mosquitto password/ACL reload.
- [ ] Integrate head-unit QR display, pending-owner approval UI, and authenticated agent credential lifecycle.
- [ ] Implement Android owner QR scan and protected credential storage.
- [ ] Add revocation endpoint, rate limiting, and real-broker integration tests before marking enrollment production-ready.
- [ ] Verify remote request against a live TLS broker on two different mobile networks.
- [ ] Verify foreground-service reliability on multiple head-unit firmware versions.

## M3 — Android phone client
- [ ] Vehicle list and pairing flow.
- [ ] Locate-now screen.
- [ ] Last-known location with stale-data warning.
- [ ] MapLibre integration with compliant tile source.

## M4 — iPhone access
- [x] Add installable PWA shell and owner-side MQTT.js request/response UI.
- [x] Build PWA artifact in GitHub Actions.
- [ ] Deploy behind HTTPS/WSS and test against a live broker.
- [ ] Test installation and behavior in iOS Safari; document background limitations.
- [ ] Add QR scan and owner credential lifecycle after enrollment API is ready.

## M5 — Optional trip history
- [ ] Evaluate Traccar Client SDK integration and compatible upload endpoint.
- [ ] Explicit opt-in and visible tracking status.
- [ ] Configurable sampling and stationary detection.
- [ ] Self-hosted Traccar Server evaluation.
- [ ] Trip and stop timeline.

## Release gates
- No release claim without a successful build.
- No production location transmission without authenticated pairing and TLS.
- No anonymous broker or shared customer credentials.
- No hidden tracking or misleading "live" status.
- No APK published as production until hardware tests pass.

## Pairing design references
- [Vehicle pairing and credential provisioning](PAIRING_PROVISIONING.md)
- [Pairing security test plan](PAIRING_SECURITY_TESTS.md)


## Enrollment API implementation
- [Enrollment API setup and endpoint contract](../server/enrollment/README.md)
