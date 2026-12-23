# Enrollment API (M3 foundation)

This service implements short-lived QR enrollment sessions and owner MQTT credential provisioning for the existing Mosquitto relay.

## What is implemented

- Device-authenticated creation of five-minute, single-use pairing sessions.
- QR payload contract `ctkz-pair-v1`; only an opaque session ID and one-time bootstrap token are encoded.
- Owner claim using HTTPS POST; the owner label is unverified display text.
- Explicit approval by the authenticated head unit.
- Per-owner random MQTT username/password and vehicle-scoped ACL.
- Password file update with `mosquitto_passwd`, atomic file replacement, and Mosquitto SIGHUP reload.
- Encrypted-at-rest temporary owner password, one-time credential retrieval, and SQLite state.

## Deployment

1. Copy `.env.example` to `server/.env` and generate a Fernet key and a unique random bootstrap secret for each head unit.
2. Set `PUBLIC_ENROLLMENT_URL` to the public HTTPS origin. Do not deploy with an HTTP URL.
3. Ensure the existing Mosquitto password file and ACL exist before enabling enrollment.
4. Start the local stack with `docker compose up -d --build` from `server/`.
5. The API is internal to the Compose network on port 8080. Publish it only through an HTTPS reverse proxy. Never expose port 8080 directly.

## API outline

- `POST /v1/pairing-sessions` (Bearer device bootstrap secret, JSON `device_id`) creates the QR payload.
- `POST /v1/pairing-sessions/{id}/claim` (JSON `token`, `owner_label`) submits an owner claim.
- `GET /v1/device/pairing-sessions/{id}?device_id=...` (Bearer device secret) lets the head unit inspect the pending owner.
- `POST /v1/device/pairing-sessions/{id}/approve` (Bearer device secret, JSON `device_id`) approves and provisions the owner credential.
- `GET /v1/pairing-sessions/{id}/credential?token=...` returns the owner's MQTT credential exactly once after approval.

The credential endpoint uses a query token only for this first implementation; production hardening must move it to a POST body before the owner client ships. Do not log request URLs or query strings. The initial QR token itself is submitted in a POST body and never appears in the QR URL query.

## Security boundaries and known gaps

- The device bootstrap secret is per-device, but initial secret installation/rotation is still an operator task.
- The owner label is not identity verification; the head unit must show it and require local human approval.
- This first API provisions owner MQTT credentials only. It does not yet rotate the head-unit agent's demo credential or integrate the Android QR scanner/UI.
- Credential retrieval is one-time; a lost response requires cancelling and restarting pairing rather than reusing the token.
- Revocation endpoint, rate limiting, audit export, automated integration tests against a real broker, and production deployment are next tasks.
- No location is requested or transmitted during pairing.
