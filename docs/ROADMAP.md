# Roadmap

## M0 — Repository and technical baseline
- [x] Define product scope and constraints.
- [x] Document architecture and technology candidates.
- [x] Add automated Android build workflow.
- [ ] Validate project build on CI.

## M1 — Head-unit GPS diagnostic APK
- [x] Android project skeleton and launcher activity.
- [x] Runtime location permission flow.
- [x] GPS and network provider status.
- [x] One-shot coordinate request initiated by a visible button.
- [x] Display coordinate, accuracy, provider, and timestamp.
- [x] Stop updates after first fix or 25-second timeout.
- [ ] Test on at least one Android head unit and one phone.
- [ ] Produce a debug APK only after CI passes.

## M2 — Remote request prototype
- [ ] Choose relay topology after testing carrier NAT constraints.
- [ ] Implement device identity and explicit QR pairing.
- [ ] Add authenticated request/response with expiry and replay protection.
- [ ] Add connection status and last-contact timestamp.
- [ ] Verify remote request on two different mobile networks.

## M3 — Android phone client
- [ ] Vehicle list and pairing flow.
- [ ] Locate-now screen.
- [ ] Last-known location with stale-data warning.
- [ ] Map integration.

## M4 — iPhone access
- [ ] Installable PWA with matching core interface.
- [ ] Test iOS Safari location/map behavior.
- [ ] Document PWA background limitations.

## M5 — Optional trip history
- [ ] Explicit opt-in and visible tracking status.
- [ ] Configurable sampling and stationary detection.
- [ ] Self-hosted Traccar evaluation or custom storage.
- [ ] Trip and stop timeline.

## Release gates
- No release claim without a successful build.
- No location transmission without authenticated pairing.
- No hidden tracking or misleading "live" status.
- No APK published until hardware tests pass.
