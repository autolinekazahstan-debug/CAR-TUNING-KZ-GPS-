# Open-source technology review

Review date: 2026-12-24.

## Traccar Client SDK — candidate for history mode

Repository: https://github.com/traccar/traccar-client-sdk  
License: Apache-2.0.

The SDK is Kotlin Multiplatform and supports Android, iOS, Flutter, and React Native. It persists positions locally, retries uploads, and supports stationary detection. It can also request a single position, but the documented upload path expects a Traccar-compatible HTTP endpoint. Evaluate it for optional trip history and compare its single-fix behavior against the product's remote command flow.

## Traccar Server — candidate for optional self-hosted history

Repository: https://github.com/traccar/traccar  
License and deployment details must be checked against the exact release before packaging. It is a mature GPS tracking platform with device management, history, and APIs. It may be more functionality than the first MVP needs.

## Mosquitto — candidate for command relay

Repository: https://github.com/eclipse-mosquitto/mosquitto  
License: EPL-2.0 / EDL-1.0.

A lightweight MQTT broker suitable for a self-hosted command relay. Requires authentication, TLS, per-device authorization, and a reachable network endpoint. It does not eliminate the need for network reachability.

## MapLibre — map renderer candidate

Repository: https://github.com/maplibre/maplibre-native  
Open-source map rendering. MapLibre does not itself provide unlimited free map tiles. Production tile hosting and OpenStreetMap attribution/usage requirements must be handled separately.

## OpenStreetMap

Open map data can be used with compliant attribution. The public OSM tile servers are not a free unlimited production CDN. Select a provider with suitable terms or self-host tiles before a commercial release.

## Android platform location

Use Android LocationManager in the first diagnostic build to avoid requiring Google Play Services. A visible foreground UI requests a single fix; a future background mode must comply with foreground-service and background-location restrictions on modern Android.

## Decision

Do not integrate all candidates at once. M1 stays deliberately small: validate the head unit GPS locally. Adopt remote messaging only after a two-network connectivity prototype. Adopt history collection only as a separate opt-in feature.
