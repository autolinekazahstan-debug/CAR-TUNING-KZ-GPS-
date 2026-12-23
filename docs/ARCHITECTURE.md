# Architecture

## Product topology

1. **GPS Agent (head unit)** — Android app installed on the car head unit. M1 obtains one local fix after a visible button press. M2 will add an explicitly enabled remote-availability service that listens for authenticated MQTT commands; GPS itself starts only for a valid locate request.
2. **Owner clients** — Android native client is planned; iPhone starts as an installable PWA. The current PWA scaffold can connect to a TLS-protected MQTT WebSocket endpoint, publish locate commands, and display matching telemetry responses.
3. **Message relay** — Mosquitto is selected for the remote-command prototype. A relay is normally required across unrelated mobile networks because both devices are commonly behind carrier-grade NAT.
4. **Optional history service** — Traccar Client SDK / Server are candidates for trip history. History is separate from one-shot locate and requires explicit opt-in.

## Important separation of modes

- **Locate now:** one location request, one fix, stop location updates.
- **Find mode:** short, user-initiated session with a bounded update interval and duration.
- **Trip history:** separate opt-in background recording mode. It cannot reconstruct routes from before recording was enabled.

## Connectivity and deployment

The repository contains a local-only Mosquitto Docker Compose setup. The MQTT and WebSocket ports bind to loopback; this prevents accidental exposure of plaintext credentials or location data.

For remote use across mobile carrier networks, the relay needs a reachable public endpoint. Public traffic must use TLS (MQTTS/WSS), unique per-vehicle and per-role credentials, ACL isolation, command expiry, replay protection, and revocation. A home PC behind ordinary NAT or carrier-grade NAT is not automatically reachable.

A public domain is unnecessary for local-LAN development. A public PWA needs browser-trusted HTTPS/WSS. A domain is the simplest way to obtain and renew a trusted certificate; an alternative endpoint must still provide a certificate trusted by iOS Safari.

Do not use a public anonymous MQTT broker for customer location data. The demo ACL in the repository is for development only and is not a production multi-tenant provisioning system.

## Android background behavior

A remote command can arrive only while the head unit has power, network connectivity, and a live MQTT session. Android may suspend or kill background processes. Remote availability therefore needs a visible, user-authorized foreground service and persistent notification. GPS remains idle between requests. If the head unit is powered off, no software-only design can wake it.

## GPS implementation

M1 uses Android `LocationManager` directly. This avoids a mandatory Google Play Services dependency and validates head units with vendor-modified Android builds.

The Traccar Client SDK is an Apache-2.0 candidate for optional history mode. It stores positions locally and uploads to a compatible HTTP endpoint. It is not yet integrated because M1 is intentionally server-independent and MQTT command delivery is a separate concern.

## Maps

MapLibre is the renderer. The PWA currently accepts a MapLibre style URL; the Android map screen is planned. MapLibre does not supply map tiles. OpenStreetMap data can be used with proper attribution, but public OSM tile servers are not an unlimited commercial CDN. Production must use a compliant provider or self-host tiles and follow usage policies.

## Client limitations

The iPhone PWA can work while open and connected. iOS may suspend it and close its WebSocket while backgrounded, so it cannot guarantee silent remote command delivery. Reopen the PWA before requesting a location. Native iOS distribution can be considered later if App Store distribution costs are acceptable.
