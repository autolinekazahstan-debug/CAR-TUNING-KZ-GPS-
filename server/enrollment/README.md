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
- `POST /v1/pairing-sessions/{id}/credential` (JSON `token`) returns the owner's MQTT credential exactly once after approval.
- `POST /v1/pairing-sessions/{id}/revoke` (JSON `token`) removes the owner from the Mosquitto password file and vehicle ACL, then reloads the broker. The phone can call this while it retains the original pairing token in memory.

The QR token is submitted in POST bodies, never in URL query strings. Configure access logging to redact request bodies and never log Authorization headers.

## Security boundaries and known gaps

- The device bootstrap secret is per-device, but initial secret installation/rotation is still an operator task.
- The owner label is not identity verification; the head unit must show it and require local human approval.
- This first API provisions owner MQTT credentials only. It does not yet rotate the head-unit agent's demo credential or integrate the Android QR scanner/UI.
- Credential retrieval is one-time; a lost response requires cancelling and restarting pairing rather than reusing the token.
- Revocation endpoint, rate limiting, audit export, automated integration tests against a real broker, and production deployment are next tasks.
- No location is requested or transmitted during pairing.


## Abuse controls

Public claim attempts are limited to 5 per pairing session and client address per five-minute window. Owner credential polling is limited to 140 requests per session/address per five minutes to accommodate the PWA's approval wait loop. Owner revocation is limited to 5 attempts per session/address per five-minute window. Limits are persisted in SQLite and rejected requests count toward the limit. A reverse proxy must preserve the real client address safely; do not trust arbitrary client-supplied forwarding headers.
