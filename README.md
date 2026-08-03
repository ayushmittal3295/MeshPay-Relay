# MeshPay Relay — Demo

MeshPay Relay is a Spring Boot backend that demonstrates a mesh-routed, offline payment relay. The server and a small simulator let you inject encrypted payment packets, simulate device-to-device gossip, and exercise bridge uploads and idempotent settlement — all on a single laptop with no Bluetooth hardware.

This repository contains the server, the mesh simulator, and the dashboard UI that powers the demo.

Quick links

- Dashboard UI: [src/main/resources/templates/dashboard.html](D:/UPI_Without_Internet-main/src/main/resources/templates/dashboard.html)
- Main application: [src/main/java/com/demo/upimesh/UpiMeshApplication.java](D:/UPI_Without_Internet-main/src/main/java/com/demo/upimesh/UpiMeshApplication.java)

---

## What this demo proves

1. End-to-end confidentiality: the payment payload is protected from intermediaries using a hybrid RSA-OAEP + AES-256-GCM scheme.
2. Safe deduplication: identical ciphertexts are detected and processed exactly once using an atomic claim on the ciphertext hash (idempotency).
3. Tamper and replay protection: GCM authentication plus a freshness window and per-packet nonces prevent tampering and stale replays.

You can exercise and observe all of the above in the dashboard.

---

## How to run

### Prerequisites

- Java 17+ (JDK) installed and on PATH.

### Start the server (Windows)

Open a terminal in the project root and run:

```cmd
mvnw.cmd spring-boot:run
```

On macOS/Linux:

```bash
./mvnw spring-boot:run
```

After startup open:

http://localhost:8080

The dashboard is served from `/` and uses the project's server endpoints to drive the demo.

Stop the server with Ctrl+C.

Run tests:

```cmd
mvnw.cmd test
```

---

## What changed in the UI (polish added to this repo)

To make the dashboard feel more professional without changing server endpoints, a lightweight enhancement script was injected into the existing Thymeleaf template ([dashboard.html](/D:/UPI_Without_Internet-main/src/main/resources/templates/dashboard.html)). The enhancements are purposely non-invasive and wrap the original client functions. Key additions:

- Theme toggle (dark / light) persisted in localStorage.
- Toast notifications for major demo actions (inject, gossip, bridge flush, reset).
- Transaction ledger: client-side search and Export CSV for the currently visible rows.
- Client-side pagination for the transactions table (configurable page size).
- Device packet chips are copyable (click a chip to copy the ID to clipboard).
- Minor responsive and visual polish: floating theme button, improved transitions.

These changes are implemented purely in the dashboard HTML template; no server-side code was modified.

---

## API reference (server endpoints used by the UI)

| Method | Path | Description |
|---|---|---|
| GET | `/` | Dashboard HTML |
| GET | `/api/server-key` | Server RSA public key (base64) |
| GET | `/api/accounts` | All demo accounts and balances |
| GET | `/api/transactions` | Recent transactions |
| GET | `/api/mesh/state` | Current virtual device state (packets, bridge flags) |
| POST | `/api/demo/send` | Create a demo payment, encrypt it, and inject into the simulator |
| POST | `/api/mesh/gossip` | Run one gossip round across simulated devices |
| POST | `/api/mesh/flush` | Ask bridge devices to upload packets to backend |
| POST | `/api/mesh/reset` | Clear simulator state and idempotency cache |
| POST | `/api/bridge/ingest` | Production-style bridge ingestion endpoint (used by simulator)
| GET | `/h2-console` | H2 in-memory DB console (for debugging)

See `ApiController.java` for server-side request/response shapes.

---

## Key server components (where to look in code)

- `HybridCryptoService.java` — hybrid RSA-OAEP + AES-256-GCM encryption/decryption and ciphertext hashing.
- `IdempotencyService.java` — JVM-local ConcurrentHashMap used to atomically claim packet hashes (production: use Redis SET NX EX).
- `BridgeIngestionService.java` — the ingestion pipeline: hash → claim → decrypt → freshness → settle.
- `MeshSimulatorService.java` — virtual devices, gossip rounds, and bridge upload simulation.
- `DemoService.java` — seeds demo accounts and provides helpers used by the UI.
- `DashboardController.java` — serves the Thymeleaf template at `/`.

Files are under `src/main/java/com/demo/upimesh/`.

---

## Running and exercising the demo (typical sequence)

1. Start server and open the dashboard.
2. Step 1: Compose a payment (select sender/receiver, amount, PIN) and click "Inject packet".
3. Step 2: Click "Run gossip" to propagate packets between virtual devices.
4. Step 3: Click "Upload bridges" to have bridge devices POST held packets to the backend.
5. Observe the Account Balances, Transaction Ledger, and Activity Log.
6. To reset state, click "Reset mesh & cache".

The UI enhancements add search/export and pagination to the ledger and provide quick-toasts and copyable packet IDs for convenience.

---

## Tests

Run full test suite:

```cmd
mvnw.cmd test
```

Important tests:
- `IdempotencyConcurrencyTest` — simulates multiple concurrent bridge uploads for the same ciphertext and asserts exactly one settlement.
- Encryption/decryption and tamper tests.

---

## Troubleshooting

- `java: command not found` — install a JDK 17+ and ensure `java` is on PATH.
- Port 8080 in use — change `server.port` in `src/main/resources/application.properties`.
- H2 console is available at `/h2-console` (JDBC URL: `jdbc:h2:mem:upimesh`, user `sa`, empty password).

---

## Notes for contributors

- The UI is intentionally minimal and implemented with server-side Thymeleaf + a small enhancement script. If you plan to convert to a SPA (React/TS) or add live WebSocket updates, keep API semantics unchanged or version endpoints.
- For productionization: replace the in-memory idempotency map with Redis, move keys to an HSM/KMS, use a persistent DB (Postgres) and add authentication and rate limiting on bridge ingestion.

---

## License

Demo code — no license specified. Use for learning and prototyping.
