# Distributed Chat Service

[![CI](https://github.com/brodymccoleman/distributed-chat-service/actions/workflows/ci.yml/badge.svg)](https://github.com/brodymccoleman/distributed-chat-service/actions/workflows/ci.yml)

A horizontally scalable, real-time chat backend built with Java 25 and Spring Boot 4. Messages flow over WebSockets, are made durable through Apache Kafka and PostgreSQL, and are fanned out across instances with Redis pub/sub. The system is load tested with k6 at 1,000 concurrent users and failure tested by stopping an instance under load.

## Results

Load tested locally (Docker Desktop, 16 GB laptop) with 3 chat instances behind Nginx. Latency is end to end: client send, through Kafka, PostgreSQL and Redis, back to the client.

| | Baseline | 1 of 3 instances stopped under load |
|---|---|---|
| Concurrent WebSocket users | 1,000 | 1,000 |
| Peak throughput | ~200 messages/sec | ~200 messages/sec |
| Latency p50 / p95 / p99 | 10 / 14 / 17 ms | 11 / 182 / 254 ms |
| Max latency | 82 ms | 2.92 s |
| Messages sent / persisted | 67,487 / 67,487 | 67,158 / 67,152 |
| Users reconnected after failure | n/a | 334 of 334, in ~2.5 s |
| Server errors | 0 | 0 |

**Capacity finding:** at roughly 2,000 concurrent users the Kafka consumers fall behind and latency grows, but no messages were lost (65,560 sent, 65,560 persisted).

## Architecture

```mermaid
flowchart LR
    C[Browser / k6 clients] -->|WebSocket| N[Nginx<br/>least_conn]
    N --> A1[Chat instance 1]
    N --> A2[Chat instance 2]
    N --> A3[Chat instance 3]
    A1 & A2 & A3 -->|produce, key = conversation| K[(Kafka<br/>chat-messages<br/>6 partitions)]
    K -->|consume| A1 & A2 & A3
    A1 & A2 & A3 -->|INSERT ON CONFLICT DO NOTHING| P[(PostgreSQL)]
    A1 & A2 & A3 <-->|pub/sub + presence| R[(Redis)]
    PR[Prometheus] -->|scrape /actuator/prometheus| A1 & A2 & A3
    G[Grafana] --> PR
```

### Life of a message

1. The client sends `{"to":"bob","text":"hi"}` over its WebSocket. Nginx routed the connection to whichever instance had the fewest connections.
2. The instance validates the message, assigns a time-ordered UUIDv7 ID and timestamp, and produces it to Kafka with `acks=all`, keyed by conversation ID so each conversation stays in order.
3. A consumer in the `message-processor` group saves it to PostgreSQL with `INSERT ... ON CONFLICT (id) DO NOTHING`, so a redelivered message is never stored twice.
4. Only after it is stored, the consumer publishes it to the Redis channel `chat.messages`.
5. Every instance receives the Redis message and delivers it to the sender and recipient if they are connected to that instance.
6. A client that was offline calls `GET /api/messages/sync` on reconnect to fetch everything it missed.

## Design decisions

| Decision | Why |
|---|---|
| Kafka between WebSocket and database | Absorbs bursts and keeps messages safe if PostgreSQL is slow or down. Consumers retry every 2 s instead of dropping messages. |
| Partition key = conversation ID | Guarantees message order within a conversation while spreading load across 6 partitions. |
| At-least-once + idempotent insert | Kafka may redeliver after a crash. The primary key plus `ON CONFLICT DO NOTHING` makes processing effectively once. |
| Redis pub/sub for fan-out | Each instance only knows its own connections. Broadcasting lets any instance reach any user without sticky routing. |
| Presence keys with a 60 s TTL | If an instance crashes, its users go offline automatically when their keys expire. |
| UUIDv7 message IDs (monotonic) | Time-ordered IDs make cursor pagination fast and avoid a central ID generator. |
| Cursor pagination | Constant-time paging with an `(conversation_id, id)` index, with no `OFFSET` scans or shifting pages. |
| Nginx `least_conn` + `proxy_connect_timeout 2s` | Balances long-lived connections evenly and fails over from a dead instance in about 2 s instead of the default 60 s. |
| Testcontainers | Integration tests run against real PostgreSQL, Redis and Kafka, locally and in CI. |

## Known limitations and next steps

- **Client to server is at most once.** During the stop test, 6 of 67,158 messages were lost in flight because sends have no acknowledgment. Fix: client-generated message IDs, a server ack after the Kafka write, and client retries (deduplicated by the existing `ON CONFLICT`).
- **Consumer throughput caps capacity around 2,000 users on one laptop.** Next steps: listener concurrency to match the 6 partitions, then batch inserts.
- **Offline sync relies on a browser-stored marker.** A new device has nothing to sync from. Fix: a server-side read cursor per user.
- **Redis pub/sub broadcasts to every instance.** Fine at this scale; at larger scale, route only to the instance that holds the user, using the presence data.

## Tech stack

Java 25, Spring Boot 4, Spring WebSocket, Spring Data JPA, Flyway, PostgreSQL 18, Apache Kafka 4 (KRaft), Redis 8, Nginx, Docker Compose, Micrometer, Prometheus, Grafana, k6, JUnit 5, Mockito, AssertJ, Testcontainers, GitHub Actions.

## Running locally

Requirements: Docker Desktop and Java 25.

```bash
docker compose up -d --build
```

| Service | URL |
|---|---|
| Chat demo page | http://localhost:8080 |
| Grafana dashboards | http://localhost:3000 |
| Prometheus | http://localhost:9090 |

Run the tests (Docker must be running for Testcontainers):

```bash
./mvnw verify
```

Run the load test (requires [k6](https://grafana.com/docs/k6/latest/set-up/install-k6/)):

```bash
k6 run -e RUN=1 --summary-trend-stats "avg,med,p(95),p(99),max" load-test/chat-load.js
```

## API

| Endpoint | Purpose |
|---|---|
| `WS /ws/chat?username={name}` | Connect and send `{"to":"...","text":"..."}` |
| `GET /api/messages?user=&with=&after=&limit=` | Conversation history, cursor paginated |
| `GET /api/messages/sync?user=&after=&limit=` | Messages received since a given message ID |
| `GET /api/presence/{username}` | Whether a user is online |
| `GET /health` | Health check |
