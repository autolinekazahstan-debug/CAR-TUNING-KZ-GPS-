# Open-source technology review

Review date: 2026-12-24.

## Adopted

### Android LocationManager
Used by the diagnostic and remote one-shot location paths. No Google Play Services dependency; suitable for modified head-unit Android builds.

### Eclipse Paho Java MQTTv3 client
Repository: https://github.com/eclipse-paho/paho.mqtt.java  
Artifact: `org.eclipse.paho:org.eclipse.paho.client.mqttv3:1.2.5`  
License: EPL-2.0 / EDL-1.0.  
Role: MQTT client inside the Android head-unit foreground service. It supports Android/JVM, TLS, automatic reconnect, and asynchronous operations.

### Eclipse Mosquitto
Repository: https://github.com/eclipse-mosquitto/mosquitto  
License: EPL-2.0 / EDL-1.0.  
Role: self-hosted MQTT relay. Local Compose and optional TLS deployment configurations are in the repository, with password authentication and role-separated demo ACL.

### MQTT.js
Repository: https://github.com/mqttjs/MQTT.js  
License: MIT.  
Role: owner-side MQTT over WebSocket client in the iPhone PWA.

### MapLibre / MapLibre GL JS
Repositories: https://github.com/maplibre/maplibre-native and https://github.com/maplibre/maplibre-gl-js  
Role: map rendering on Android and web. MapLibre does not provide unlimited free tiles; select a compliant provider or self-host.

### GitHub Actions
Builds the Android debug APK and PWA and validates Docker Compose configuration.

## Selected candidates

### Traccar Client SDK
Repository: https://github.com/traccar/traccar-client-sdk  
License: Apache-2.0.  
Role: optional trip-history collection on Android/iOS. It stores positions locally and uploads to a compatible HTTP endpoint. Not integrated yet; first define history retention and backend requirements.

### Traccar Server
Repository: https://github.com/traccar/traccar  
Role: evaluate as a history/device-position backend against a small custom service before deployment.

## Excluded

- Firebase and Google Maps SDK are not required.
- Public anonymous MQTT brokers are prohibited for customer location data.
- Public OpenStreetMap tile servers are not unlimited commercial CDNs.
- Unclear-license or abandoned libraries are excluded pending review.

## Decision

The Android remote agent uses Paho and a self-hosted Mosquitto relay. The iPhone owner client uses MQTT.js over WSS. MapLibre is the renderer candidate; tile hosting is a separate decision. Traccar SDK/Server remain candidates for the separately enabled trip-history feature. Open source does not eliminate hosting, bandwidth, certificate, or maintenance costs.
