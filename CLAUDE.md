# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Commands

```bash
# Build
./gradlew build

# Run tests
./gradlew test

# Run a single test class
./gradlew test --tests "pl.maciejkopec.offlinemode.ServingModeTests"

# Run a single test method
./gradlew test --tests "pl.maciejkopec.offlinemode.ServingModeTests.someMethodName"

# Generate test coverage report (auto-runs after test)
./gradlew jacocoTestReport
```

## Architecture

This is a Spring Boot auto-configuration starter library (not an application). It enables methods to be intercepted via AOP so their return values can be recorded and replayed without calling the real implementation.

**Three operating modes** (configured via `offline-mode.mode`):
- `LEARNING` — executes the real method, serializes the return value to a JSON file
- `LEARNING_SKIP_EXISTING` — like LEARNING, but reads from an existing file if one already exists
- `SERVING` — reads from a JSON file if it exists; otherwise falls through to the real method

**Request flow:**
1. `@OfflineMode` annotation is placed on a Spring bean method
2. `OfflineModeAspect` intercepts the call via `@Around` advice
3. `KeyGenerator` produces a filename key — either argument-based (`ClassName_methodName_arg1~arg2`, escaped by `FileNameEncoder`; non-simple arguments are hashed from their JSON form) or SpEL-based via `@OfflineMode(key = "#param.id")`. `OfflineKey` also carries the name used up to 3.0.x, which is still read as a fallback
4. `FileHandler` reads/writes JSON files from the configured `offline-mode.path` directory (defaults to `offline/`)
5. `ResponseCaptor` orchestrates the above and handles Jackson deserialization, including Collection, Map, and array return types

**Auto-configuration entry point:** `OfflineModeAutoConfiguration` — activated only when `offline-mode.enabled=true`. It wires `KeyGenerator` → `FileHandler` → `ResponseCaptor` → `OfflineModeAspect`.

**Type handling:** Types are read from the generic return type of the method. `elementClass` and `keyClass` override them and are required only for raw collections and maps. Asynchronous, reactive and stream types are rejected at startup. Maps with complex keys are not supported.

**Validation:** `AnnotationUsageValidation` (a `BeanPostProcessor`) validates correct annotation usage at startup.

## Configuration properties

| Property | Default | Description |
|---|---|---|
| `offline-mode.enabled` | `false` | Master switch |
| `offline-mode.mode` | `SERVING` | Operating mode |
| `offline-mode.path` | `offline` | Directory for JSON files, relative to the working directory (supports `classpath:` and `file:` prefixes) |

## Key dependencies

- Spring Boot 4 / Java 21
- AspectJ annotations with Spring AOP proxies (via `spring-boot-starter-aspectj`), so self-invocations are not intercepted
- Jackson (via `spring-boot-starter-json`) — note: uses `tools.jackson` package (Jackson 3.x)
- Lombok
