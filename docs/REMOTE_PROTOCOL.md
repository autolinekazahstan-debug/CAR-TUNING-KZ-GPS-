# Remote location protocol (M2)

## Transport

Prototype transport: MQTT 3.1.1 over Mosquitto. The broker is self-hostable and open source. Mobile clients use MQTT over WebSocket behind TLS; the head-unit agent uses MQTT over TLS. Plaintext listeners are for loopback/local development only.

## Topic layout

- `vehicles/{vehicleId}/commands`
- `vehicles/{vehicleId}/telemetry`
- `vehicles/{vehicleId}/status`

A production provisioning tool must generate isolated agent and owner credentials and ACLs for each vehicle. The checked-in ACL is a demo fixture, not a multi-tenant authorization system.

## Locate request

```json
{
  "type": "locate",
  "requestId": "random-uuid",
  "issuedAt": 1798070400,
  "expiresAt": 1798070430
}
```

The agent validates the topic authorization, message type, timestamp window, expiry, and replay cache before requesting a single location fix. Default command expiry is 30 seconds.

## Location response

```json
{
  "type": "location",
  "requestId": "same-random-uuid",
  "latitude": 43.2389,
  "longitude": 76.8897,
  "accuracyMeters": 12.5,
  "provider": "gps",
  "fixTime": "2026-12-24T00:00:00Z"
}
```

Coordinates above are illustrative only. Real responses must use the device fix and timestamp.

## Status response

The agent reports connection state, last contact, app version, and whether history mode is enabled. Status must never imply that an old coordinate is live.

## Security invariants

- No anonymous broker access.
- Unique credentials per vehicle and role.
- TLS on every public connection.
- Request IDs are random and single-use.
- Commands expire quickly.
- The owner explicitly pairs/unpairs devices.
- No silent tracking; one-shot locate is the default.
- Trip history is a separate opt-in mode.
