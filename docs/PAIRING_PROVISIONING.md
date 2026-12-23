# Vehicle pairing and credential provisioning (M2)

Status: implementation contract; not yet a production enrollment service.

## Goals

- Pair one explicitly approved head unit with one owner account/device.
- Issue different, revocable credentials to the head-unit agent and each owner client.
- Keep permanent MQTT passwords out of QR codes, URLs, logs, analytics, and screenshots.
- Make every pairing short-lived, single-use, auditable, and revocable.
- Preserve the current default: remote availability is opt-in; GPS runs only for a valid locate request.

## Trust boundaries

The QR code is a short-lived bootstrap capability, not an identity proof and not a permanent credential. Possession of the QR alone must not silently complete pairing. The head unit must display the vehicle identity and require a clear local approval action before credentials are issued.

The enrollment API must be reachable only over HTTPS with a browser/device-trusted certificate. MQTT owner and agent traffic must use WSS/MQTTS with TLS. The broker must not expose anonymous access.

## Pairing sequence

1. The owner opens **Pair a phone** on the head unit. This is a deliberate local action.
2. The head unit requests an enrollment session from the HTTPS enrollment service using its device bootstrap identity. The service creates a cryptographically random 256-bit one-time token, stores only its hash, and sets a five-minute expiry.
3. The head unit displays a QR payload containing only the protocol version, opaque pairing session ID, one-time token, expiry, and HTTPS enrollment origin. It contains no MQTT username/password.
4. The owner scans the QR in the owner app. The app exchanges the token over HTTPS and shows the vehicle identity plus the requested account/device name.
5. The head unit displays the pending owner and requires local confirmation. Decline, timeout, or cancel invalidates the session.
6. After confirmation, the enrollment service atomically consumes the token and provisions:
   - one agent credential scoped to that vehicle's commands subscription and telemetry/status publication;
   - one owner credential scoped to that vehicle's telemetry/status subscription and commands publication.
7. The head unit retrieves its agent credential over its authenticated enrollment channel and stores it using Android Keystore-backed encryption. The owner app receives its own credential over HTTPS and stores it in platform-protected storage.
8. Both clients connect to the broker over TLS. The service records the pairing, credential IDs, creation time, and revocation state. It never stores plaintext passwords after provisioning.
9. The head unit shows the paired owner and offers **Unpair / revoke**. Revocation disables the owner's broker credential and invalidates pending sessions.

## QR payload contract

The QR contains UTF-8 JSON with these fields only:

- protocol: exact value ctkz-pair-v1.
- sessionId: opaque random identifier, at least 128 bits of entropy.
- token: base64url-encoded 32-byte random token.
- expiresAt: UTC Unix timestamp in seconds.
- enrollmentUrl: HTTPS origin and fixed pairing path.

The client must reject unknown protocol versions, non-HTTPS origins, expired payloads, malformed identifiers, and payloads above 2 KiB. The token must never be placed in a URL query string. Submit it in an HTTPS POST body and redact it from logs.

Example shape (all values are placeholders, not usable credentials):

    {
      "protocol": "ctkz-pair-v1",
      "sessionId": "SESSION_ID_PLACEHOLDER",
      "token": "BASE64URL_TOKEN_PLACEHOLDER",
      "expiresAt": 1798070700,
      "enrollmentUrl": "https://enroll.example.kz/v1/pair"
    }

## MQTT authorization matrix

For vehicle ID {vehicleId}:

| Principal | Publish | Subscribe |
|---|---|---|
| Head-unit agent | vehicles/{vehicleId}/telemetry, vehicles/{vehicleId}/status | vehicles/{vehicleId}/commands |
| Owner client | vehicles/{vehicleId}/commands | vehicles/{vehicleId}/telemetry, vehicles/{vehicleId}/status |

No wildcard access across vehicle IDs. A second owner receives a distinct owner credential. Removing one owner must not rotate or expose the agent credential or another owner's credential.

## Server-side invariants

- Generate tokens and passwords with a cryptographically secure random generator.
- Store only a keyed hash or strong hash of bootstrap tokens; compare in constant time.
- Consume a token atomically exactly once; concurrent claims must yield one winner.
- Expire unclaimed sessions after five minutes.
- Rate-limit session creation and token verification; add abuse monitoring.
- Bind approval to the exact vehicle and owner identity shown on both screens.
- Generate unique MQTT usernames and passwords per vehicle and role/client.
- Apply ACLs before returning credentials; deny by default.
- Never place credentials in source control, QR payloads, telemetry, retained messages, or crash logs.
- Support immediate revocation and credential rotation.
- Audit pairing, approval, denial, expiry, unpair, and revocation without recording secrets.
- Use TLS for enrollment and broker endpoints. Do not downgrade to plaintext.
- Do not claim a device is online based on an old retained status message; include and validate status timestamps.

## Failure handling

- Expired, malformed, replayed, or already-consumed token: reject and require a fresh QR.
- User declines on the head unit: revoke the pending session.
- Network interruption before consume: allow retry until expiry.
- Network interruption after consume: provide an authenticated recovery flow; never make the same token reusable.
- Credential issue partially fails: roll back/revoke any credential already created before reporting failure.
- Owner unpairs: revoke that owner's credential immediately and clear local secrets.
- Device unpairs: revoke all owner credentials for that vehicle and disable its agent credential.

## Implementation stages

1. Enrollment API with atomic one-time session state and audit events.
2. Mosquitto Dynamic Security integration or an equivalent broker-side provisioning adapter.
3. Head-unit QR display, local approval screen, and authenticated credential fetch.
4. Android owner QR scanner, vehicle list, and protected credential storage.
5. iPhone PWA QR scanner and owner credential lifecycle.
6. Integration tests for expiry, replay, simultaneous claims, ACL isolation, revocation, and partial failure.
7. Hardware and two-mobile-network tests before any production release.

## Release gate

This document is a protocol contract, not evidence that pairing is implemented. Do not mark QR pairing complete until the enrollment service, both clients, broker ACL provisioning, revocation, and automated security tests are working together.
