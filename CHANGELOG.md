# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project uses **Feature-driven Calendar Versioning** (`YY.RELEASE.PATCH`):

- **Releases are driven by completed features** — no fixed release dates or artificial deadlines.
- **Bugfixes can be released independently** by incrementing `PATCH` (`YY.RELEASE.PATCH`).
- **Breaking changes are documented transparently** under `### Changed` or `### Removed` with a `**BREAKING:**` prefix.
- **The release counter resets each calendar year** (e.g., `27.x.y` → `28.0.0`).

## [Unreleased]

### Added

- Initial `27.0.0` baseline and Feature-driven Calendar Versioning (`YY.RELEASE.PATCH`).
- Added `@Sensitive` validation annotation for explicit violation redaction, `@Valid` support on fields/record components/type uses, and container validation/escaping (`T[]`, `Iterable`, `Map`, `Optional`).
- Added `GenericTypes` and generic `java.lang.reflect.Type` deserialization overloads on `ObjectMapper` and `SerializationType`.
- Added multi-value response header APIs (`Response.headerMap()`, `headers(name)`, `withHeader`, `withAddedHeader`, `BodyBuilder.addHeader`, `BodyBuilder.cookie`) and `Response.unsupportedMediaType()`.
- Added `WebSocketHandshake`, `WebSocketHandshakeInterceptor`, `WebSocketHandshakeDecision`, and `iridium.ws.allowed-origins` configuration.
- Added `iridium.event.shutdownTimeoutMs` (default `5000`) and `EventBus.stop(Duration)`.
- Added `@Inject` constructor disambiguation for multi-constructor `@ConfigurationProperties` types.

### Changed

- **BREAKING:** Moved all packages and the Maven group from `cc.asylum` to `io.iridium4j` (`cc.asylum.iridium.*` → `io.iridium4j.*`, `cc.asylum.forgery.*` → `io.iridium4j.forgery.*`). Migration: replace `cc.asylum.iridium` with `io.iridium4j` and `cc.asylum` with `io.iridium4j` in imports, dependency coordinates and `META-INF/services` file names.
- **BREAKING:** Disambiguated generated registrar packages per module (`-Airidium.codegen.module` or origin hash fallback) to eliminate multi-module fat-JAR collisions (`HIGH-05`), and rejected duplicate bean names across modules in `BeanPool.register` (`MED-20`).
- **BREAKING:** `Config.parseBool` now accepts `true`/`yes`/`on`/`1` and `false`/`no`/`off`/`0` and returns `ConfigError` on unrecognized values (`MED-10`); config lists now resolve atomically from the highest-precedence source preserving empty YAML `[]` lists (`MED-11`).
- **BREAKING:** Expanded `WebServerConfig` constructor with configurable header/body/connection limits and parse/read/write/idle/shutdown timeouts (`HIGH-02`, `MED-14`, `LOW-31`); use `WebServerConfig.of(...)` or `WebServerConfig.defaults()` in programmatic tests.
- **BREAKING:** `Router` now matches HTTP methods case-sensitively, percent-decodes and normalizes paths before running middleware, wraps unmatched `404` responses with middleware, and rejects duplicate canonical routes at compile time and startup (`MED-07`, `LOW-35`, `INFO-03`, `INFO-15`).
- **BREAKING:** JSON object `@RequestBody` routes now enforce `application/json` or `application/*+json` `Content-Type` (`415 Unsupported Media Type`), strict boolean parameter literals (`400`), guarded conversions for optional/defaulted parameters, plain-text `UUID`/`java.time.*`/enum/bounded `BigDecimal` parameter parsing, and unannotated body reading (`MED-06`, `LOW-02`, `LOW-33`, `LOW-34`, `INFO-13`, `INFO-21`).
- **BREAKING:** Generated HTTP clients now percent-encode `@PathVariable` segments (refusing `.`/`..`) and transmit `@RequestHeader` and `@CookieValue` as real HTTP headers/cookies (`HIGH-04`, `LOW-24`).
- **BREAKING:** `@EscapeHtml` on non-record classes or non-`String` components now fails compilation (`INFO-01`).
- **BREAKING:** `MigrationRunner.migrate()` / `revert()` now return `Result.err(MigrationException)` carrying `partialResult()` on failed scripts (`INFO-18`), `MigrationBackend` now uses `appliedMigrations()` with checksum & execution-order verification (`INFO-20`), and `Page.totalPages()` now returns `long` (`INFO-23`).

### Deprecated

### Removed

- Removed single-producer `EventLane` in favor of a shared JCTools `MpmcArrayQueue` inside `EventBus`.

### Fixed

- Deferred `InternalUsageProcessor` AST scanning to `TaskEvent.Kind.ANALYZE` so records with compact/canonical constructors compile on JDK 25 (`INFO-12`).
- Recorded `@HttpClient` origin interface supertypes in bean graph metadata (`INFO-14`).
- Emitted validation and serialization targets per-type package with enclosing-qualified names (`INFO-22`).
- Prevented `MigrationSource.classpath` from closing shared JVM JAR handles and failed on missing classpath migration folders (`LOW-18`, `INFO-19`).

### Security

- Upgraded `log4j` to `2.26.1` and `shadow` plugin to `9.6.1` in `gradle/libs.versions.toml`.
- Validated HTTP response header names and values against CRLF, NUL, control characters, and `> 0xFF` code points (`HIGH-01`, `LOW-32`).
- Deferred request body reading behind middleware execution (`HIGH-03`) and discovered all `MiddlewareHandler` beans as single shared `BeanPool` instances with atomic `Router` table swaps (`MED-19`, `MED-21`, `INFO-05`).
- Rejected `NaN`/non-finite numeric bounds, fixed `@Digits` integer overflow, capped `@Email` regex stack depth and length, enforced inherited/member-type/nested/container constraints, and redacted sensitive violation values (`MED-02`, `MED-03`, `LOW-01`, `LOW-03`, `LOW-04`, `LOW-06`).
- Replaced SPSC event lanes with a shared MPMC queue, barriered per-worker wakeup, per-listener `Throwable` isolation, race-free bounded shutdown, and atomic `BeanPool` reload swaps stopping replaced event workers (`MED-09`, `MED-12`, `MED-13`, `LOW-10`, `LOW-11`, `LOW-12`, `LOW-19`, `LOW-20`, `INFO-06`, `INFO-08`, `INFO-11`, `INFO-16`).
- Encoded CR/LF in default Log4j2 layout, logged and rethrew startup failures, registered JVM shutdown hooks before startup, and ordered Log4j2 shutdown after Iridium lifecycle cleanup (`MED-08`, `LOW-17`, `LOW-28`, `LOW-29`).
- Sanitized WebSocket close/error messages, gated broadcasts until `@OnOpen` completes, unconditionally closed sessions rejected by `@OnOpen`, fixed JSON WebSocket error serialization, and added `WebSocketHandshake` + pre-upgrade interceptor and origin controls (`LOW-13`–`LOW-16`, `INFO-07`).
