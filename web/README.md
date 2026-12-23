# iPhone PWA / web client

Installable Safari web app using MQTT.js for MQTT over WebSocket and MapLibre GL JS for map rendering.

## Local development

```sh
cd web
npm install
npm run dev
```

Production build: `npm run build`.

## Configure

- Deploy behind HTTPS.
- Configure a browser-trusted WSS endpoint for the Mosquitto WebSocket listener.
- Provision a unique owner credential and matching per-vehicle ACL.
- Enter broker URL, vehicle ID, username, and password in the app.
- Optionally enter a hosted MapLibre style URL. The app does not assume the public OpenStreetMap tile server is an unlimited production map CDN.

Credentials are held in memory only and are not written to localStorage. The app disconnects when the page is closed.

## iOS limitations

Install through Safari Share → Add to Home Screen. iOS may suspend the PWA and close its WebSocket while backgrounded. Reopen the app before sending a locate request. A PWA cannot guarantee silent background command delivery.

## Current scope

The client implements the owner-side MQTT connection and locate request/response UI. It requires a compatible broker and a head-unit agent implementing docs/REMOTE_PROTOCOL.md. QR pairing and production credential provisioning are not yet implemented.
