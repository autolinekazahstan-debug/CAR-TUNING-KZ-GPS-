# Pairing security test plan

These are mandatory acceptance tests for the vehicle pairing implementation. They are not marked passed until executed against the real enrollment service and broker.

## Session and token tests

- A fresh QR can be claimed once and only once.
- A second claim returns a generic rejected response and creates no credentials.
- Two simultaneous claims produce exactly one successful claim.
- An expired token is rejected even if its session ID is valid.
- A token with a modified byte is rejected.
- A token for vehicle A cannot pair vehicle B.
- A cancelled or locally declined session cannot be claimed.
- Unknown protocol versions and non-HTTPS enrollment URLs are rejected.
- QR payloads larger than 2 KiB are rejected.
- Tokens never appear in server logs, analytics, crash reports, or MQTT messages.

## Credential and ACL tests

- Agent A can subscribe only to A commands.
- Agent A can publish only A telemetry and A status.
- Owner A can publish only A commands.
- Owner A can subscribe only to A telemetry and A status.
- No principal can access vehicle B topics using vehicle A credentials.
- Owner A1 and owner A2 receive different credentials.
- Revoking A1 does not revoke A2 or the agent unless the vehicle is unpaired.
- Revocation prevents new broker connections and terminates or expires existing sessions within the documented revocation SLA.
- A failed partial provisioning operation leaves no active orphan credential.

## Lifecycle and resilience tests

- A pairing session expires after five minutes.
- Network loss before token consumption permits retry only until expiry.
- Network loss after token consumption uses authenticated recovery, not token reuse.
- Unpair clears credentials from the client and revokes server-side access.
- Device clock skew does not extend server-enforced token expiry.
- All enrollment and MQTT endpoints reject plaintext public traffic.
- No UI reports a pairing as complete before server and broker provisioning both succeed.

## Privacy and UX tests

- The head unit visibly identifies the vehicle and owner before approval.
- The user can decline and cancel pairing.
- Remote availability is visibly enabled/disabled.
- GPS is not requested during pairing.
- No location is transmitted as a side effect of pairing.
