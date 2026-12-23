# Self-hosted MQTT relay

This is the first remote-command infrastructure prototype. It uses Eclipse Mosquitto, an open-source MQTT broker.

## Local-only startup

Requirements: Docker Engine and Docker Compose plugin. Run commands from the `server/` directory.

1. Create the broker password file. The sample ACL expects two users. The config directory is bind-mounted, so run the password utility as root inside the temporary container:
   ```sh
   docker compose run --rm --user root --entrypoint sh mosquitto -c 'mosquitto_passwd -c /mosquitto/config/passwords demo-car-001-agent'
   docker compose run --rm --user root --entrypoint sh mosquitto -c 'mosquitto_passwd /mosquitto/config/passwords demo-car-001-owner'
   ```
2. Start the broker:
   ```sh
   docker compose up -d
   ```
3. Confirm it is running:
   ```sh
   docker compose ps
   ```

The published ports bind to 127.0.0.1 only. This is intentional: plaintext MQTT/WebSocket must not be exposed to the public Internet. Passwords and runtime data are ignored by Git.

## Topic contract

- `vehicles/{vehicleId}/commands` — owner publishes; head unit subscribes.
- `vehicles/{vehicleId}/telemetry` — head unit publishes; owner subscribes.
- `vehicles/{vehicleId}/status` — head unit publishes; owner subscribes.

Messages must be JSON and include a unique `requestId`, `issuedAt`, and `expiresAt`. The agent rejects expired and duplicate requests. A location response includes latitude, longitude, horizontal accuracy, provider, and fix timestamp.

## Remote deployment

For access across mobile carrier networks, the broker needs a reachable public endpoint. Before public exposure:
- put the WebSocket listener behind a TLS reverse proxy (for example Caddy);
- use WSS/MQTTS only;
- provision unique credentials per vehicle and role;
- generate per-vehicle ACL rules; never reuse the demo credentials;
- enable firewall limits, backups, monitoring, and credential revocation.

A public domain is not needed for local-LAN development. For a public browser PWA, use a browser-trusted HTTPS/WSS endpoint; a domain is the simplest route. A server behind carrier-grade NAT is not automatically reachable.

## Important limitation

MQTT transports commands; it does not wake a powered-off head unit. Android may suspend or kill a background connection. The Android agent will need a visible, user-authorized foreground service while remote availability is enabled. GPS itself remains off until a valid locate command arrives.
