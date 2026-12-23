# Open-source technology review

Review date: 2026-12-24.

## Adopted

### Android LocationManager
Used by the diagnostic MVP. No Google Play Services dependency; suitable for modified head-unit Android builds. The first APK requests one fix only after a visible user action.

### Eclipse Mosquitto
Repository: https://github.com/eclipse-mosquitto/mosquitto  
License: EPL-2.0 / EDL-1.0.  
Role: self-hosted MQTT relay. The repository includes a local-only Docker Compose configuration, password authentication, role-separated demo ACL, and MQTT/WebSocket listeners. It is not exposed publicly by default.

### GitHub Actions
Build automation for the diagnostic APK. The first successful CI build is recorded in Actions.

## Selected candidates

### Traccar Client SDK
Repository: https://github.com/traccar/traccar-client-sdk  
License: Apache-2.0.  
Role: optional trip-history collection on Android/iOS. It stores positions locally and uploads to a compatible HTTP endpoint; it can also request and upload one position. Not wired into M1 because diagnostics must remain server-independent and remote command delivery is separate.

### Traccar Server
Repository: https://github.com/traccar/traccar  
Role: evaluate as history/device-position backend against a small custom service before deployment.

### MapLibre / MapLibre GL JS
Repositories: https://github.com/maplibre/maplibre-native and https://github.com/maplibre/maplibre-gl-js  
Role: Android and PWA map rendering. MapLibre does not provide unlimited free tiles; select a compliant provider or self-host.

### MQTT.js
Repository: https://github.com/mqttjs/MQTT.js  
License: MIT.  
Role: MQTT over WebSocket for PWA after TLS and per-vehicle authorization are ready.

### Eclipse Paho Android
Repository: https://github.com/eclipse-paho/paho.mqtt.android  
License: EPL-2.0 / EDL-1.0.  
Role: candidate Android MQTT client; verify maintenance and compatibility before adopting. Avoid abandoned forks.

## Excluded

- Firebase and Google Maps SDK are not required.
- Public anonymous MQTT brokers are prohibited for customer location data.
- Public OpenStreetMap tile servers are not unlimited commercial CDNs.
- Unclear-license or abandoned libraries are excluded pending review.

## Decision

Keep the diagnostic APK small. Use Mosquitto for remote-command prototyping, evaluate Traccar SDK/server for optional history, and adopt MapLibre when the map screen is implemented. Open source does not eliminate hosting, bandwidth, domain, or maintenance costs.
