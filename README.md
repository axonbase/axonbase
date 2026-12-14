# AxonBase

Multi-model database written in Java 21+, combining document, graph, relational, key-value, full-text, vector, and geospatial models in a single engine with a unified query language (AxonQL), HTTP and WebSocket server, and SDKs in 8 languages.

Release notes (in Portuguese): [1.1.6](docs/notas-1.1.6.md), [1.1.5](docs/notas-1.1.5.md), [1.1.4](docs/notas-1.1.4.md), [1.1.3](docs/notas-1.1.3.md), [1.1.2](docs/notas-1.1.2.md), [1.1.1](docs/notas-1.1.1.md), [1.1.0](docs/notas-1.1.0.md), [1.0.6](docs/notas-1.0.6.md), [1.0.5](docs/notas-1.0.5.md), [1.0.4](docs/notas-1.0.4.md), [1.0.3](docs/notas-1.0.3.md), [1.0.2](docs/notas-1.0.2.md), [1.0.1](docs/notas-1.0.1.md) and [1.0.0](docs/notas-1.0.0.md). Read the [1.1.2 behavior changes](docs/notas-1.1.2.md#mudanças-de-comportamento) before upgrading from 1.1.1, the [1.1.0 behavior changes](docs/notas-1.1.0.md#mudanças-de-comportamento) before upgrading from 1.0.6, the [1.0.6 behavior changes](docs/notas-1.0.6.md#mudanças-de-comportamento) before upgrading from 1.0.5, the [1.0.5 behavior changes](docs/notas-1.0.5.md#mudanças-de-comportamento) before upgrading from 1.0.4, the [1.0.4 behavior changes](docs/notas-1.0.4.md#mudanças-de-comportamento) before upgrading from 1.0.3, the [1.0.3 behavior changes](docs/notas-1.0.3.md#mudanças-de-comportamento) before upgrading from 1.0.2, the [1.0.2 behavior changes](docs/notas-1.0.2.md#mudanças-de-comportamento) before upgrading from 1.0.1, and the [1.0.1 behavior changes](docs/notas-1.0.1.md#mudanças-de-comportamento) when upgrading from 1.0.0. Behavior changes since 0.10.1 are in the [1.0.0-rc2](docs/notas-1.0.0-rc2.md) and [1.0.0-rc1](docs/notas-1.0.0-rc1.md) notes.

## Security limitations and experimental features

Read this before using version 1.1.6 in production.

> **Table `PERMISSIONS` are not a complete isolation boundary.** Version 1.1.6 applies the read condition to reads by record id, `FETCH`, linked record reads, `JOIN` and `LIVE SELECT`, and the write conditions to writes through a variable and to `RELATE` and `UNRELATE`. The cases below remain open.

- An edge table without write `PERMISSIONS` is open to anyone who writes. When a read condition walks the graph, creating an edge grants the read, so declare `FOR create`, `FOR update` and `FOR delete` on every edge table such a condition uses.
- Data rules do not apply to `RELATE` and `UNRELATE`.
- Traversal (`->`), `graph::connected`, `graph::path` and the answer of `UNRELATE` show the ids and links of records the user may not read, without their fields.
- The answer of a write carries the whole record when the write permission allows it, even if the read permission denies it.
- `GET /admin/v1/backups/export` needs a root-scope operator and returns every record, without table permissions or data rules.
- `SHOW SAGA TRANSACTION` shows the previous state of records without `PERMISSIONS`, data rules or masks. Whoever reaches a saga and can write can cancel it, which restores that state even where `PERMISSIONS` would deny the write.
- A saga correlation id (`$saga_corr` or `X-Correlation-Id`) grants no scope check of its own, and a saga opened without a namespace and without steps can be finished by any identity that writes.
- `REEMBED` does not require an administrator and rewrites rows without checking `PERMISSIONS`.
- A database link is visible to the whole namespace and runs with its stored credential for every identity that is not read-only.
- A `database.table` query by a namespace or root identity applies the `PERMISSIONS` and data rules of the session database.
- AI Audit cases and blocked users are not replicated in a cluster (found by reading the code, not reproduced).
- While a node rebuilds its catalog (a replicated definition on a follower, or `CANCEL` after a definition), a query may miss the `PERMISSIONS` of a table (found by reading the code, not reproduced).
- A `SECURITY DEFINER` function swaps the identity on the caller's own session: over a WebSocket connection with a query timeout, the next request may run while it is still running (found by reading the code, not reproduced).
- AI Audit assigned with `AUDITED BY` after login only applies at the next login, and two audited operators can approve each other's `WARNING` cases. Through the Enterprise panel, an audited operator can decide their own case.
- The Raft port has no authentication or encryption, and without TLS (Transport Layer Security) the shard secret travels in clear text between gateway and shards. Keep both on a private network.
- Data rules are not a complete isolation boundary (see [coverage and limits](#data-rules-coverage-and-limits)).
- A WebSocket connection that authenticates again with an identity of another database may keep its earlier `LIVE SELECT` subscriptions on the previous database (found by reading the code, not reproduced).

**Experimental** features pass the functional tests, but their load and failure targets were not measured on separate machines, and their behavior or storage format may change in a 1.x release:

| Experimental feature | Enabled by |
|---|---|
| [Multiple shards](docs/shards.md): `SHARD BY`, gateway and shard backup | gateway and `SHARD BY` |
| [Time partitions](docs/particoes-e-camada-fria.md) | `DEFINE PARTITION` |
| [TTL](docs/particoes-e-camada-fria.md) (Time To Live), record expiration | `DEFINE TTL` |
| [Cold tier](docs/particoes-e-camada-fria.md), never tested against a real S3 (Simple Storage Service) compatible store | `AXON_COLD_DIR` or `AXON_COLD_S3` |
| [Workload priority](docs/operacao-e-resiliencia.md), or QoS (Quality of Service) | `AXON_QOS`, off by default |

## Features

- **Multi-model engine**: documents, graph edges, relational tables, key-value, time series, geospatial (GeoJSON), and vectors in one ACID-compliant engine
- **AxonQL**: SQL-like query language with graph traversal (`->`/`<-`), subqueries, aggregations, 130+ built-in functions, and EXPLAIN/EXPLAIN ANALYZE
- **Native sagas**: `BEGIN SAGA`, `COMMIT SAGA`, `CANCEL SAGA` with correlation IDs, automatic compensation, remote rollback via Database Link, and ledger tracking
- **AI Audit**: LLM-generated security rules classify every query as `SAFE`, `WARNING`, or `DANGER` before execution — no production data reaches the AI provider. An audited user cannot decide their own case or change audits and users, and an audit that is assigned but missing from the current database denies the statement
- **Data Rules**: row-level security with predicate ANDing and automatic masking of top level fields (see [coverage and limits](#data-rules-coverage-and-limits))
- **Search engines**: BM25 full-text with configurable analyzers, HNSW vector search (cosine/Euclidean/Manhattan), geo spatial with an H3 hierarchical hexagonal index, graph traversal, and columnar indexes for direct aggregation (count/sum/avg/min/max)
- **Multi-model indexes**: unique, count, full-text (SEARCH ANALYZER), HNSW vector, GEO spatial, and COLUMNAR analytical
- **MVCC transactions**: snapshot isolation, savepoints, optimistic retry, phantom protection via read ranges, and `VersionConflictException`
- **Raft consensus**: TCP Raft with leader election, quorum, dynamic membership (join/leave as one log entry per change, without joint consensus; run one change at a time), catch-up, snapshots, and consistent hash sharding
- **Authentication**: JWT (HS256) with root/namespace/database scope, certificate-based (ICP-Brasil compatible), mTLS, and Data Rules from JWT claims
- **Protocols**: JSON-RPC over WebSocket and HTTP, REST (`/sql`, `/table`), GraphQL, MCP (Model Context Protocol), and JDBC
- **Observability**: Prometheus metrics (`/metrics`), health/ready/status endpoints, structured JSON logging, S3 backup with AES-256-GCM encryption
- **Configuration**: file-based (`axonbase.conf`), environment variables (`AXON_*`), and CLI flags with precedence chain

## Data Rules coverage and limits

A data rule filters rows in `SELECT` (including `JOIN`), `UPDATE` and `DELETE`, and restricts what `CREATE`, `INSERT` and `UPSERT` can write. It does not apply to `RELATE` and `UNRELATE`. It masks top level fields in query results and write responses, including `SELECT VALUE`, aliases, access by record id and `FETCH`. Access is denied when a rule assigned to the user does not exist in the current database, or when the rule needs a value the session does not have (for example `$auth.tenant` without that claim). A user with a data rule cannot open `LIVE SELECT`, call `/export` or read the `AUDIT_LOG` and `AUDIT_CASES` virtual tables. An `UPSERT` over an existing record that a rule or a permission refuses leaves it untouched.

Table `PERMISSIONS` follow the same principle for token data: a condition that mentions a missing `$auth` or `$token` value denies. The `PERMISSIONS` of an edge table apply to `RELATE` (`FOR create` for a new edge, `FOR update` for an existing one) and to `UNRELATE` (`FOR delete`), and the condition sees `in`, `out` and the edge properties. Their `FOR select` applies to reading edge properties (`->edge.field`). `RELATE` refuses the character `|` in the edge type, table names and record ids. The database export (`GET /export`) requires a database administrator and does not filter records; it carries table permissions and data rules, never users, passwords, tokens, accesses or link credentials.

In an authenticated session, a database administrator is required to drop a table, to declare `PERMISSIONS`, and to change an existing one (`DEFINE`, `CREATE` or `ALTER TABLE`, `DROP INDEX`, partitions and TTL (Time To Live), and replacing a field or index, or adding one to a table with permissions). Creating a new table without permissions, adding fields and indexes to an unprotected table and repeating a definition unchanged stay open to writers.

Expressions that come from a schema or a policy (field `DEFAULT` and `ASSERT`, `CHECK`, `PERMISSIONS`, data rules, event conditions, program parameter defaults and `LIVE SELECT` filters and columns) only read, and only the database of the table. This holds for subqueries and for the programs they call: writes, schema, user, access, saga, `USE`, transaction, `KILL` and `LIVE` statements, `kv::set`, `kv::del`, other databases and database links are refused. Stored definitions still load on restart and fail when evaluated. An AxonPL function only reads, also through subqueries. A `CHECK` or field `ASSERT` reads linked records with the permissions of whoever writes, and refuses the write when one of those reads is denied.

Naming another database of the namespace (`database.table`) requires a namespace or root identity. In an authenticated session, `DEFINE`, `CREATE` and `DROP` of embeddings and analyzers require a database administrator, except repeating the current definition unchanged. The same applies to `CREATE`, `CREATE OR REPLACE` and `DROP` of AxonPL functions, procedures and packages (only an unchanged `CREATE OR REPLACE` stays open to writers). Calling them does not change. Programs stored earlier keep running as the caller, so review them with `INFO FOR DATABASE` and `INFO FOR FUNCTION`, `PROCEDURE` or `PACKAGE`.

A read-only session (the `viewer` role, or a request with the `Axon-Role-Cap: viewer` header) does not create a table, database or namespace by reading its name, cannot use database links, `LIVE SELECT` or `KILL`, and sends only a few short texts, written in the query or held in a variable, to an embedding provider. `INFO FOR ROOT` requires an identity of root scope. The cap is chosen by whoever sends the request: to hand read-only access to a program, give it a user or service token of one database with the `viewer` role.

`$auth` and `$token` hold the claims of the session token (`$auth.id` is the user name). An authenticated session cannot set them.

The following paths are **not** covered, so a data rule is not a complete isolation boundary:

- `WHERE` and `ORDER BY` on a masked field use the real value, which can therefore be inferred
- a write that copies a masked field into another field of the same row (`SET copy = cpf`, `SET extra.copy = cpf`) exposes the value. A `PATCH` list is stricter: `test`, `copy` and `move` are refused on a masked field and on the whole record
- masks do not reach nested fields such as `address.cpf`
- edge properties read through graph traversal are not masked
- a record id stored in a field is read back as text, so a predicate such as `owner.team = 'a'` does not follow it and denies the row. Graph traversal (`->member->team.name`) is followed
- event bodies (`DEFINE EVENT`, which requires an administrator) receive `$before` and `$after` without masks. They run as the writer but only read and write data of the table's database: schema, user, access, saga and link statements are refused, and so is any other database
- functions that read storage directly, such as `kv::`, and queries sent through a database link
- schema statements, as well as `RELATE` and `UNRELATE`, are not restricted by data rules (dropping or changing an existing table requires a database administrator, see below)
- error messages, such as a unique index or primary key violation, can reveal that a hidden value exists
- a program declared `SECURITY DEFINER` runs with the rules of its owner
- backup and management routes, which require an operator or administrator role

## SDKs

All 8 SDKs expose the same public API with feature parity, tested independently:

| Language | Registry | Install |
|---|---|---|
| Java | Maven Central | `mvn dependency:get -Dartifact=com.axondatabase:axonbase-sdk-java:1.1.6` |
| Node.js / TypeScript | npm | `npm install @axonbase/sdk@1.1.6` |
| Python | PyPI | `python -m pip install axonbase-sdk==1.1.6` |
| Go | Go module proxy | `go get github.com/axonbase/axonbase/axonbase-sdk-go@v1.1.6` |
| Rust | crates.io | `cargo add axonbase-sdk@1.1.6` |
| .NET | NuGet | `dotnet add package AxonBase.Sdk --version 1.1.6` |
| PHP | Packagist | `composer require axonbase/sdk:^1.0` |
| Ruby / Rails | RubyGems | `gem install axonbase-sdk -v 1.1.6` |

Every SDK implements: `connect`, `use`, `signin`, `authenticate`, `query`, `select`, `create`, `insert`, `update`, `upsert`, `delete`, `relate`, `begin`/`commit`/`cancel`, `kv_get`/`kv_set`/`kv_del`/`kv_scan`, `live`/`kill`, `certificateBegin`/`certificateComplete`, mTLS, typed RPC errors, Migrator (.axql), and `SagaTransaction`/`SagaParticipantTransaction`.

## What makes AxonBase different

- **Only database with native sagas** — distributed transactions with correlation, compensation, and remote rollback, no Kafka or outbox pattern needed
- **Only database with AI Audit** — LLM-generated rules govern every query, no separate proxy or middleware required
- **Only multi-model database with columnar indexes** — direct aggregation without loading documents, traditionally a separate ClickHouse workload
- **MCP with read-only defaults** — agents discover tables safely via `axon_select` and `axon_info`; arbitrary query (`axon_query`) is not exposed
- **8 SDKs with verified parity** — every SDK passes the same feature matrix across all 8 languages

## Modules

| Module | Package | Role |
|---|---|---|
| `axonbase-common` | `com.axonbase.common` | Utilities, errors, time control, minimal observability |
| `axonbase-value` | `com.axonbase.value` | Value model, JSON codec, total order |
| `axonbase-parser` | `com.axonbase.parser` | AxonQL grammar (recursive descent) and AST |
| `axonbase-core` | `com.axonbase.core` | Engine: storage, catalog, transactions, executor, indexes, functions |
| `axonbase-server` | `com.axonbase.server` | HTTP + WebSocket server, CLI, JWT, authentication |
| `axonbase-sdk-java` | `com.axonbase.sdk` | Java SDK client |
| `axonbase-sdk-php` | `AxonBase` | PHP client |
| `axonbase-sdk-ruby` | `AxonBase` | Ruby client |
| `axonbase-jdbc` | `com.axonbase.jdbc` | JDBC driver over WebSocket |
| `axonbase-spring-data` | `com.axonbase.springdata` | Spring Data integration |
| `axonbase-cli` | `com.axonbase.cli` | Interactive REPL and scripted commands |

## Build and test

```bash
# Full build
mvn install -DskipTests

# Run all Java tests
mvn test

# Run SDK-specific tests
cd axonbase-sdk-nodejs && npm test
cd axonbase-sdk-rust && cargo test
cd axonbase-sdk-go && go test ./...
cd axonbase-sdk-ruby && ruby -Ilib test/client_test.rb
cd axonbase-sdk-python && pip install -e ".[test]" && pytest
docker build --target php-test --file Dockerfile.sdk-tests .
docker build --target dotnet-test --file Dockerfile.sdk-tests .
```

## Quick start

The server refuses to start with the default root password or the default JWT secret when it listens on a non-loopback address (the Docker image binds `0.0.0.0`), so set both. Authentication is on by default: sign in first and send the token.

```bash
# Run with Docker
export AXON_ROOT_PASSWORD='choose-a-strong-password'
export AXON_SECRET="$(openssl rand -hex 32)"
docker run -d --name axonbase -p 8000:8000 \
  -v axonbase-data:/data \
  -e AXON_ROOT_PASSWORD -e AXON_SECRET \
  axonbase/axonbase:1.1.6

# Sign in (returns a JWT valid for 30 minutes)
TOKEN=$(curl -s -X POST http://127.0.0.1:8000/signin \
  -H 'Content-Type: application/json' \
  -d "{\"user\":\"root\",\"pass\":\"$AXON_ROOT_PASSWORD\"}" | jq -r .token)

# Execute AxonQL via HTTP
curl -X POST http://127.0.0.1:8000/sql \
  -H "Authorization: Bearer $TOKEN" \
  -H 'Axon-Ns: test' -H 'Axon-Db: dev' \
  --data "CREATE person CONTENT {name: 'Ana', age: 30}"

curl -X POST http://127.0.0.1:8000/sql \
  -H "Authorization: Bearer $TOKEN" \
  -H 'Axon-Ns: test' -H 'Axon-Db: dev' \
  --data "SELECT * FROM person"
```

```javascript
// Node.js SDK
import { Axon } from '@axonbase/sdk';
const axon = await Axon.connect('ws://127.0.0.1:8000/rpc/ws');
await axon.signin('root', process.env.AXON_ROOT_PASSWORD);
await axon.use('test', 'dev');
await axon.create('person', { name: 'Ana', age: 30 });
const rows = await axon.select('person');
```

For local experiments only, `AXON_ALLOW_INSECURE_DEFAULTS=true` lifts the startup check, and `--no-auth` turns authentication off.

## Certificate revocation

Certificate login (HTTP and RPC) always rejects a revoked certificate. The server asks the issuer through OCSP (Online Certificate Status Protocol) and falls back to the CRL (Certificate Revocation List) named in the certificate. When the status cannot be verified (service down, no network, certificate with no lookup address) the login is rejected. Setting `AXON_CERT_ALLOW_UNKNOWN_REVOCATION=true`, or `cert_allow_unknown_revocation = true` in `axonbase.conf`, accepts that case with a warning in the log. It never accepts a revoked certificate and never relaxes chain, validity or key usage checks. Details, in Portuguese: [certificate revocation](docs/operacao-e-resiliencia.md#revogação-de-certificado-no-login).

## Inspect a table

Use `DESCRIBE <table>` to inspect a table definition. The result is a row set that JDBC clients can display directly. Every row contains the table name, its schema mode, and field metadata.

```sql
DESCRIBE person;
```

For a `SCHEMAFULL` table, `DESCRIBE` returns fields declared with `DEFINE FIELD`. For a `SCHEMALESS` table, it also infers fields and types from stored documents. Declared fields take precedence over inferred metadata.

```text
name    schema      field         type
person  SCHEMALESS  age           int
person  SCHEMALESS  id            string
person  SCHEMALESS  municipio_id  string
person  SCHEMALESS  name          string
```

## Use cases

- **Financial services**: sagas for distributed ledger transactions, Data Rules for PII masking, AI Audit for Bacen/LGPD compliance, ICP-Brasil certificates
- **AI agents**: MCP for agent connectivity, AI Audit for query governance, Data Rules for row-level access control, vector + full-text hybrid search for RAG
- **E-commerce**: BM25 product search, HNSW recommendations, graph traversal for related items, geo for local inventory, live queries for real-time inventory updates
- **Healthcare**: Data Rules for patient PII protection, AI Audit for access governance, full-text search over clinical notes, sagas for distributed care workflows
- **IoT**: columnar indexes for real-time sensor aggregation, geo for fleet tracking, live queries for telemetry streaming, Raft cluster for high availability

## About the author

**Álvaro Brito** is a Backend & AI Engineer with more than 10 years of Java experience, architecting secure, scalable microservices and delivering modern LLM and RAG solutions. He combines deep proficiency in Node.js, TypeScript, Python, Express, and PostgreSQL with infrastructure-grade execution on AWS, Docker, Terraform, and event-driven architectures. He builds observable AI workflows with LangChain and Langfuse, instrumenting LLM evaluations and operational metrics with Prometheus and Grafana to improve quality and reliability. His work turns complex workflows into production-ready platforms through CI/CD automation, real-time orchestration, and high-throughput data flows with FastAPI and Kafka.

LinkedIn: https://www.linkedin.com/in/alvarogomes/

## License

MIT
