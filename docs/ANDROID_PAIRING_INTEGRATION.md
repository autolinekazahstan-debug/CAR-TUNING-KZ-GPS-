# Android head-unit pairing integration

## Implemented in this stage

- A dedicated pairing screen is opened from Remote Access settings.
- The head unit creates a five-minute session through the HTTPS Enrollment API.
- A QR code contains the versioned `ctkz-pair-v1` payload returned by the API.
- The head unit polls the authenticated device endpoint and displays the phone owner's unverified display label.
- Approval is an explicit local action on the head unit. The API then provisions a separate owner MQTT account.
- The per-device bootstrap secret is encrypted using an AES-GCM key held by Android Keystore.
- Pairing does not request location permission and does not start the GPS service.

## Operator provisioning

Before using the screen, the installer must provision these values for each head unit:

1. HTTPS Enrollment API origin, for example `https://gps.example.kz`.
2. Unique device ID matching the server's `DEVICE_BOOTSTRAP_TOKENS` map.
3. A cryptographically random per-device bootstrap secret, installed into the screen once.

Do not reuse bootstrap secrets between vehicles. Do not put real secrets in source code, build files, QR codes, screenshots, or support logs.

## Current boundary

The PWA now supports QR scanning in browsers with BarcodeDetector and a manual QR-payload fallback. It claims the session, waits for local head-unit approval, and retrieves the owner MQTT credential through the one-time POST endpoint. The credential is placed into the connection form in memory only; it is not written to localStorage. The user still supplies the broker WSS URL. The Android head-unit screen creates the QR, polls the claim, and performs local approval.

The API exposes owner credential revocation. The PWA can revoke the paired MQTT account while it still holds the one-time QR token in memory. Closing the browser or losing that token does not revoke access; operator-side revocation recovery remains a future administrative workflow. The QR claim itself expires after five minutes.

## Hardware acceptance checklist

- [ ] Test on Android 8, 10, 12, 13, and 15 head units.
- [ ] Confirm the QR code scans from a phone at normal dashboard viewing distance.
- [ ] Confirm expired QR sessions cannot be claimed.
- [ ] Confirm a second claim is rejected.
- [ ] Confirm a wrong device bootstrap secret is rejected.
- [ ] Confirm only the correct head unit can see and approve its pending claim.
- [ ] Confirm owner MQTT ACL cannot read or write another vehicle's topics.
- [ ] Confirm pairing does not request or activate GPS.
- [ ] Confirm the owner phone receives and stores its credential exactly once.
