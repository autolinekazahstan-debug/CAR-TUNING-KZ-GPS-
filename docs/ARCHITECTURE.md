# Architecture

## Product topology

1. **GPS Agent (head unit)** — Android app installed on the car head unit. It obtains a one-shot fix when locally requested in the diagnostic MVP. Later it will accept authenticated remote requests.
2. **Mobile client** — Android app first; iPhone starts as an installable PWA. It displays vehicle status, last position, and map.
3. **Message relay** — required for reliable communication across unrelated mobile networks in the general case. A phone and head unit are commonly behind carrier-grade NAT, so direct inbound connections are not dependable.
4. **Optional history service** — stores trip points only when the owner explicitly enables history mode.

## Important separation of modes

- **Locate now:** one location request, one fix, stop location updates.
- **Find mode:** short, user-initiated session with a bounded update interval and duration.
- **Trip history:** separate opt-in background recording mode. It cannot reconstruct routes from before recording was enabled.

## Connectivity decision

No domain is inherently required for a prototype. A public relay endpoint or reachable self-hosted host is required for dependable remote requests across carrier networks. A home PC behind ordinary NAT is not automatically reachable; port forwarding, a public IP, a VPN overlay, or a relay is needed.

MQTT with Mosquitto is a candidate, not yet a final decision. Before adoption, prototype:
- authenticated per-device topics;
- TLS transport;
- command expiry and unique request IDs;
- signed/authorized pairing;
- reconnect and offline behavior;
- bounded keepalive and battery impact.

Do not use a public anonymous MQTT broker for customer location data.

## GPS implementation

The first Android milestone uses Android `LocationManager` directly. This avoids a mandatory Google Play Services dependency and validates head units with vendor-modified Android builds.

The Traccar Client SDK is a strong candidate for a later opt-in history mode. It is not adopted blindly for the one-shot command path because its primary design is location collection and upload to a compatible HTTP server.

## Maps

MapLibre is the renderer candidate. OpenStreetMap is a data ecosystem, not a promise of unlimited free tile hosting. Production must use a compliant tile provider or self-host tiles and follow attribution, caching, and usage policies.
