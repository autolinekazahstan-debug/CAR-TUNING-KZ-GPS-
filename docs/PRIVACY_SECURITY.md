# Privacy and security requirements

Vehicle location is sensitive data. The product must be transparent and owner-controlled.

## Required rules

- Pairing requires a deliberate action on the head unit and confirmation on the phone.
- Use a random, revocable device credential; never identify a vehicle by a guessable serial number alone.
- Every remote command includes a unique request ID, expiry, and authenticated sender.
- Reject expired, duplicated, or unauthorized commands.
- Use TLS for all remote traffic.
- Scope credentials so one customer cannot read another vehicle's topics or history.
- Provide an obvious disconnect/unpair action.
- Show when history recording is enabled and when the last position was received.
- Default to one-shot location requests. Trip history must be separately enabled with clear explanation.
- Store only the data needed; define retention and deletion behavior before customer release.
- Never provide stealth mode or bypass Android location permissions.

## UI language

Never label an old coordinate as "Live". Show "Последняя точка" / "Соңғы орын" and its timestamp when the device is offline or the position is stale.
