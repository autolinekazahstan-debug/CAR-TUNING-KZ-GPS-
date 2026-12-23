# Self-hosted MQTT relay

This is the remote-command prototype based on Eclipse Mosquitto.

## Local-only startup

Requirements: Docker Engine and Docker Compose plugin. Run commands from the `server/` directory.

1. Create the broker password file. The sample ACL expects two users:
   ```sh
   docker compose run --rm --user root --entrypoint sh mosquitto -c 'mosquitto_passwd -c /mosquitto/config/passwords demo-car-001-agent'
   docker compose run --rm --user root --entrypoint sh mosquitto -c 'mosquitto_passwd /mosquitto/config/passwords demo-car-001-owner'
   ```
2. Start the local broker:
   ```sh
   docker compose up -d
   ```
3. Confirm it:
   ```sh
   docker compose ps
   ```

Ports 1883 and 9001 bind to 127.0.0.1 only. Plaintext MQTT/WebSocket must not be exposed publicly. Passwords, runtime data, and certificates are ignored by Git.

## Topic contract

- `vehicles/{vehicleId}/commands` — owner publishes; head unit subscribes.
- `vehicles/{vehicleId}/telemetry` — head unit publishes; owner subscribes.
- `vehicles/{vehicleId}/status` — head unit publishes; owner subscribes.

Messages are JSON and include a unique `requestId`, `issuedAt`, and `expiresAt`. The agent rejects expired and duplicate requests. A location response includes latitude, longitude, accuracy, provider, and fix timestamp.

## Remote TLS deployment

The optional production overlay exposes:
- MQTT over TLS on port 8883 for the Android head-unit agent (`ssl://host:8883`);
- MQTT over WebSocket behind Caddy TLS on port 443 for the iPhone PWA (`wss://host/mqtt`).

1. Point a DNS name to a publicly reachable host. A free dynamic-DNS subdomain can be used; paid domain registration is not required if you already have a suitable hostname.
2. Obtain a browser/device-trusted certificate and private key from an ACME client. Place the full certificate chain at `mosquitto/certs/server.crt` and the private key at `mosquitto/certs/server.key`. Keep these files out of Git.
3. Copy and edit the Caddy example:
   ```sh
   cp Caddyfile.example Caddyfile
   ```
   Replace `gps.example.kz` with your hostname. Caddy obtains and renews the HTTPS certificate used by the PWA.
4. Start the TLS overlay:
   ```sh
   docker compose -f docker-compose.yml -f docker-compose.tls.yml up -d
   ```
5. Open ports 80, 443, and 8883 on the host firewall. Keep 1883 and 9001 private.

The Android agent must use `ssl://your-hostname:8883`. The PWA must use `wss://your-hostname/mqtt`. The Mosquitto TLS certificate must be trusted by Android; do not disable certificate validation or ship a trust-all client.

The checked-in ACL is a single demo vehicle fixture. Production needs a provisioning process that creates unique credentials and isolated ACL rules for every vehicle and owner. Never reuse demo passwords.

## Enrollment API

The QR enrollment API is in `enrollment/`. It is an internal Compose service and is routed through Caddy at `/v1/*` when the TLS overlay is enabled. Configure `server/.env` from `enrollment/.env.example`; never commit real bootstrap secrets or the Fernet key. See [Enrollment API setup](enrollment/README.md). The API provisions owner credentials only; head-unit UI integration and credential revocation are not complete yet.

## Important limitations

A public endpoint is needed for requests across unrelated mobile networks. A home server behind carrier-grade NAT is not automatically reachable. MQTT cannot wake a powered-off head unit. Android may suspend or kill a background connection, so remote availability uses a visible foreground-service notification; GPS remains idle between valid locate commands.
