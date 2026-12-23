# Architecture

## Product topology

1. **GPS Agent (head unit)** — Android/Kotlin app. The diagnostic screen gets one local fix after a visible tap. The remote service can hold an authenticated MQTT connection while explicitly enabled; it requests a location fix only after a valid locate command.
2. **Owner clients** — Android native client is planned; iPhone starts as an installable PWA. The PWA uses MQTT.js over WSS, sends locate requests, and displays matching telemetry responses.
3. **Message relay** — Eclipse Mosquitto is the self-hosted MQTT broker. A relay is normally required across unrelated mobile networks because both devices are commonly behind carrier-grade NAT.
4. **Optional history service** — Traccar Client SDK / Server are candidates for trip history. History is separate from one-shot locate and requires explicit opt-in.

## Important separation of modes

- **Locate now:** one location request, one fix, stop location updates.
- **Find mode:** short, user-initiated session with a bounded update interval and duration.
- **Trip history:** separate opt-in background recording mode. It cannot reconstruct routes from before recording was enabled.

## Connectivity and deployment

The repository contains a local-only Mosquitto Docker Compose setup and an optional TLS deployment overlay:
- local MQTT and WebSocket ports bind to loopback;
- MQTTS is exposed on 8883 when the TLS overlay and a trusted certificate are configured;
- Caddy provides HTTPS/WSS for the PWA at the /mqtt path.

Public traffic must use TLS, unique per-vehicle and per-role credentials, ACL isolation, command expiry, replay protection, and credential revocation. A home PC behind ordinary NAT or carrier-grade NAT is not automatically reachable.

A public domain is unnecessary for local-LAN development. A public PWA needs browser-trusted HTTPS/WSS. A domain or free dynamic-DNS hostname is the simplest way to obtain a trusted certificate; an alternative endpoint must still provide a certificate trusted by iOS Safari and Android.

The checked-in ACL is a demo fixture, not a production multi-tenant provisioning system. Do not use a public anonymous MQTT broker for customer location data.

## Android background behavior

Remote commands can arrive only while the head unit has power, network connectivity, and a live MQTT session. Android may suspend or kill background processes. Remote availability therefore uses a visible, user-authorized foreground service and persistent notification. GPS remains idle between requests. If the head unit is powered off, no software-only design can wake it.

The Android MQTT password is encrypted using an AES-GCM key held by Android Keystore. Remote configuration requires an MQTTS endpoint; certificate validation is not disabled.

## GPS implementation

M1 uses Android `LocationManager` directly. This avoids a mandatory Google Play Services dependency and validates head units with vendor-modified Android builds.

The Traccar Client SDK is an Apache-2.0 candidate for optional history mode. It stores positions locally and uploads to a compatible HTTP endpoint. It is not integrated yet because history collection is a separate product mode and needs a defined upload backend.

## Maps

MapLibre is the renderer. The PWA accepts a MapLibre style URL; the Android map screen is planned. MapLibre does not supply map tiles. OpenStreetMap data can be used with proper attribution, but public OSM tile servers are not an unlimited commercial CDN. Production must use a compliant provider or self-host tiles and follow usage policies.

## Client limitations

The iPhone PWA can work while open and connected. iOS may suspend it and close its WebSocket while backgrounded, so it cannot guarantee silent remote command delivery. Reopen the PWA before requesting a location. Native iOS distribution can be considered later if App Store distribution costs are acceptable.
