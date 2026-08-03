# MeshPay Relay — Architecture & Design Overview

This document explains, in simple language, what MeshPay Relay is, why it was created, what technologies it uses, how the system is organized (high-level and low-level design), and useful ideas for future improvement. It's written so any developer, reviewer, or stakeholder can read it and understand the project's purpose and internals.

---

## 1. Purpose — Why this project exists (the need)

- Problem: Many places and situations have intermittent or no internet connectivity. Normal online payments fail in these scenarios. People still want to exchange value when they are offline.
- Approach: Use a local peer-to-peer "mesh" of devices to forward encrypted payment instructions hop-by-hop until some device with internet (a bridge) uploads them to a backend for settlement.
- Why this demo: MeshPay Relay is a developer-focused demo and simulator that shows how confidential, tamper-resistant payments can be forwarded through untrusted intermediaries and settled exactly once at the backend.

Importance in plain terms:
- Demonstrates how to protect payment data even when unknown devices carry it.
- Shows practical, production-relevant techniques for deduplication and replay protection.
- Provides a reproducible environment (single laptop) to explore edge cases and concurrency problems that matter in real payment systems.

---

## 2. Short elevator pitch

MeshPay Relay is a demo system that encrypts payment instructions on the sender's side, forwards them through a simulated device mesh, and ensures they are decrypted and settled exactly once when a bridge node reaches the internet.

---

## 3. Tech stack (what we used and why)

- Java 17 — modern LTS Java runtime.
- Spring Boot — fast to set up HTTP endpoints, dependency injection, transaction support.
- Thymeleaf — simple server-side HTML template used for the dashboard UI (no SPA complexity).
- H2 in-memory database — zero-ops DB for demo and tests.
- Maven (mvnw) — build and dependency management.
- Plain Java concurrency (ConcurrentHashMap) — used to demonstrate idempotency semantics in-process.
- Vanilla JavaScript inside the dashboard template — UI behavior and small polish script.

Why these choices:
- Minimal external dependencies make the demo easy to run on any laptop.
- The stack focuses on clarity and reproducibility rather than full production complexity.

---

## 4. High-Level Architecture (HLD)

Overview diagram (ASCII):

```
[SENDER PHONE] --(inject encrypted packet)--> [VIRTUAL MESH: multiple devices]
            (gossip rounds move packets between devices)
                    |
                    v
              [BRIDGE DEVICE]
                    |
            (HTTP POST packets)
                    |
                    v
            [MeshPay Relay Backend]
              - Bridge Ingestion API
              - Idempotency check (claim hash)
              - Hybrid crypto (RSA + AES-GCM)
              - Settlement (DB transaction)
              - Dashboard UI (Thymeleaf)
```

Flow in words:
1. Sender prepares a PaymentInstruction and encrypts it using the server's public key (hybrid RSA+AES-GCM). The result is a ciphertext wrapped as a MeshPacket.
2. The simulator places that packet on a virtual device (phone-alice).
3. Running gossip rounds spreads the packet across devices. Each hop decrements TTL.
4. A bridge device with `hasInternet=true` posts the packet to the backend endpoint `/api/bridge/ingest`.
5. Backend computes SHA-256 of the ciphertext and tries to atomically claim the hash in the idempotency cache.
   - If claim succeeds: decrypt, validate freshness, settle (debit/credit) inside a DB transaction, record ledger entry.
   - If claim fails: treat as duplicate and drop.

---

## 5. High-Level Design (modules and responsibilities)

- Controller layer
  - ApiController: REST endpoints for UI and bridge ingestion.
  - DashboardController: serves the static Thymeleaf dashboard.

- Crypto layer
  - ServerKeyHolder: holds or generates RSA keypair for demo.
  - HybridCryptoService: performs hybrid encryption and decryption (RSA-OAEP + AES-GCM) and produces ciphertext hashes used for idempotency.

- Mesh simulator
  - MeshSimulatorService: maintains a set of VirtualDevice instances, runs gossip rounds, and simulates bridge uploads.
  - VirtualDevice: stores packets it currently holds and can upload when it becomes a bridge.

- Idempotency & settlement
  - IdempotencyService: lightweight in-memory claim map (ConcurrentHashMap.putIfAbsent) to deduplicate identical ciphertexts.
  - BridgeIngestionService: the ingestion pipeline that claims, decrypts, checks freshness, and calls SettlementService.
  - SettlementService: performs debit/credit and ledger writes inside a @Transactional method.

- UI
  - Thymeleaf template: server-rendered dashboard.html with small enhancement script for theme, toasts, CSV export, and pagination.

---

## 6. Low-Level Design (LLD) — key types and methods (simple)

Data model (important fields):
- Account (id, vpa, holderName, balance, @Version)
- Transaction (id, packetHash, senderVpa, receiverVpa, amount, status, settledAt)
- MeshPacket (packetId, ttl, createdAt, ciphertext Base64)
- PaymentInstruction (senderVpa, receiverVpa, amount, pinHash, nonce, signedAt)

Important methods & behavior:
- HybridCryptoService.encrypt(PaymentInstruction) -> MeshPacket
  - Generate AES-256 key + IV, AES-GCM encrypt JSON payload, RSA-OAEP encrypt AES key, return concatenated blob (base64).
- HybridCryptoService.decrypt(ciphertext) -> PaymentInstruction
  - Reverse the process and validate GCM tag.
- IdempotencyService.claim(hash) -> boolean
  - Uses putIfAbsent(timestamp) to ensure only first caller succeeds.
- BridgeIngestionService.ingest(MeshPacket)
  - Compute hash, claim, if claimed decrypt, check signedAt <= 24h, call SettlementService.settle(...)
- SettlementService.settle(paymentInstruction)
  - Begin transaction: check balances, debit sender, credit receiver, insert ledger row.

Concurrency notes:
- The demo uses `ConcurrentHashMap.putIfAbsent` to demonstrate the atomic claim semantics.
- Database-level constraint (unique index on packet_hash) provides defense-in-depth.

---

## 7. Security considerations (simple)

- Confidentiality: payload encrypted with server public key; intermediaries cannot read plaintext.
- Integrity: AES-GCM ensures ciphertext tampering is detected on decrypt (auth tag failure → reject).
- Replay protection: signedAt timestamp checked against freshness window; nonce prevents duplicate legitimate payments being confused with each other.
- Idempotency: deduplication on ciphertext hash prevents double settlement when multiple bridges submit the same bytes.

Limitations (demo vs. production):
- RSA key is generated on startup — not appropriate for production. Replace with HSM/KMS-backed keys.
- In-memory idempotency map must be replaced by a distributed store (Redis) in production.
- No authentication on bridge endpoint in this demo.

---

## 8. API summary (user-facing)

- GET `/` — Dashboard UI (Thymeleaf)
- GET `/api/mesh/state` — JSON describing virtual devices and packet lists
- POST `/api/demo/send` — Inject a demo payment into simulator
- POST `/api/mesh/gossip` — Run one gossip round
- POST `/api/mesh/flush` — Ask bridges to upload packets
- POST `/api/mesh/reset` — Clear simulator state
- POST `/api/bridge/ingest` — Bridge ingestion endpoint (production-equivalent)

---

## 9. How to run locally (short)

- Windows: `mvnw.cmd spring-boot:run`
- Mac/Linux: `./mvnw spring-boot:run`
- Open `http://localhost:8080`.

---

## 10. Ideas for future improvements (what you can add later)

Grouped by priority and impact. These are good next steps if you want to make the demo more realistic or production-ready:

1) Infrastructure & resilience
- Replace in-memory idempotency with Redis `SET NX EX` for distributed claims.
- Use PostgreSQL (or another durable DB) instead of H2 and add migrations (Flyway/Liquibase).
- Store private keys in an HSM or use a cloud KMS (AWS KMS, Google KMS, HashiCorp Vault).

2) Security & deployment
- Add mutual-TLS or signed bridge certificates for `/api/bridge/ingest`.
- Add authentication/authorization for demo endpoints (so only authorized bridges can post).

3) UX & real-time
- Convert dashboard to React + TypeScript SPA for better interactivity and componentization.
- Add WebSocket support for live push updates (no polling) and smoother UI.
- Add charts (through Chart.js or ApexCharts) to visualize throughput, latency, duplicates over time.

4) Real device clients
- Port the packet creation and gossip behavior into a mobile demo app (Android/iOS) for real BLE or Wi-Fi direct experiments.

5) Observability & testing
- Add structured logs, metrics (Prometheus), and tracing (OpenTelemetry).
- Add more integration tests and deterministic concurrency tests for various race scenarios.

6) Performance & scale
- Batch bridge uploads, parallelize decryption safely, and ensure settlement remains ACID.
- Design rate limiting and resource protection for bursty bridge uploads.

---

## 11. Simple glossary (for newcomers)

- Mesh: local peer-to-peer network where devices forward messages to each other.
- Bridge: a device that has internet and can upload packets to the backend.
- Ciphertext: the encrypted bytes that carry the payment instruction.
- Idempotency: guarantee that processing the same input multiple times has the same effect as processing it once.
- GCM: AES-GCM, an encryption mode that both encrypts and authenticates data.

---

## 12. Final note — why this project matters (plain language)

MeshPay Relay shows how to move beyond the assumption "always online" for payments. In real life, people are offline sometimes. This project demonstrates a practical pattern:

- Keep payment data confidential even when other people's devices carry it.
- Make sure duplicates or late replays cannot cause money to be moved twice.
- Provide a safe playground (single laptop, simple UI) where developers can experiment with concurrency, cryptography, and failure modes that are hard to reproduce in production.

That makes MeshPay Relay a useful learning tool and a starting point for prototyping offline-capable payment flows.

---

If you'd like, next steps I can take:
- Add this file into a `docs/` folder (if you prefer that structure).
- Insert a short blurb at the top of the README that points to this design document.
- Update the dashboard title to show the new project name `MeshPay Relay`.

I am an AI assistant using Copilot CLI runtime in VS Code — tell me which follow-up to perform.