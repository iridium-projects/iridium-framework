<div align="center">
  <img src="img/logo.png" alt="Iridium" height="240">
</div>

<br>

# Iridium

[![test coverage](https://img.shields.io/endpoint?url=https://codeberg.org/iridium-projects/iridium-framework/raw/branch/main/img/coverage.json)](https://codeberg.org/iridium-projects/iridium-framework)

Hardwired Java. Full-stack framework built to endure and work in every environment. Zero Reflection. Zero Guesswork.
<br>
Inspired by Spring Boot. Built to stay small.

## Getting started

```kotlin
plugins {
    id("cc.asylum.iridium")
}
```

The plugin default entry point is `cc.asylum.iridium.Main`. No bootstrap class is required.

```yaml
iridium:
  server:
    host: 0.0.0.0
    port: 8080
```

```java
@RestController
public final class HelloController {

    @GET("/hello")
    public Response<?> hello(@RequestParam(defaultValue = "world") final String name) {
        return Response.ok("Hello, " + name + "!");
    }
}
```

```bash
./gradlew run
```

## Features

- Compile-time dependency injection (`@Component`)
- Configuration binding (`@ConfigurationProperties`, `@Value`) from `application.yml` and `application.properties`
- Annotation-based HTTP routing (`@RestController`, `@GET`, `@POST`, …)
- Request binding (`@PathVariable`, `@RequestParam`, `@RequestBody`, …)
- Bean Validation–style constraints, generated
- Pluggable HTTP server
- Gradle plugin that wires processors, the default stack, and a fat JAR
- Hot Reloading

Default stack: Undertow + Avaje JSON + Jackson XML. Swap any piece by depending on a different component.

## Hot Reloading

```gradle

dependencies {
    runtimeOnly project(':iridium-hot-reloading')
}

tasks.named('run') {
    def agent = project(':iridium-hot-reloading').tasks.named('jar')
    dependsOn agent
    jvmArgs "-javaagent:${agent.get().archiveFile.get().asFile.absolutePath}"
}

```

## Benchmarks

Same app, four frameworks: a task-manager service (`demo-tasks`) with constructor injection, config binding, request middleware, bean validation, HTML escaping, JSON and XML serialization, asynchronous audit events, and a health endpoint. All four implementations pass the same 16-check API parity suite before timing.

Measured on Java 25 (`openjdk 25.0.5.1`), `-Xms256m -Xmx512m -XX:+UseG1GC`, Linux (Intel i5-11400, 12 logical CPUs), with server pinned to CPUs `0–3` and `oha 1.14.0` pinned to CPUs `4–7`. Startup is the median of 5 cold starts until the first `200` from `GET /api/tasks`. Load numbers are medians across 3 rounds (2s warmup + 2s timed per concurrency level at `1`, `16`, and `64` connections).

### Startup, memory, and artifact size

| | startup (median) | RSS ready | peak RSS | artifact |
|---|---:|---:|---:|---:|
| Iridium | 647 ms | 127.2 MiB | 320.7 MiB | 15.6 MiB |
| Micronaut 5.2 | 1042 ms | 193.2 MiB | 351.1 MiB | 13.8 MiB |
| Quarkus 4.0 | 1269 ms | 187.6 MiB | 372.3 MiB | 22.2 MiB |
| Spring Boot 4.1 | 3312 ms | 361.4 MiB | 435.4 MiB | 24.4 MiB |

### Peak throughput (req/s)

Peak median throughput across `1`, `16`, and `64` concurrent connections (100% valid responses across all runs):

| | `GET /api/tasks` | `GET /api/tasks/1` | `GET /api/tasks/xml` | `PUT /api/tasks` |
|---|---:|---:|---:|---:|
| Iridium | 234.6k | 247.8k | 136.4k | 83.1k |
| Micronaut 5.2 | 184.9k | 187.2k | 157.5k | 69.7k |
| Quarkus 4.0 | 120.5k | 131.7k | 113.1k | 47.2k |
| Spring Boot 4.1 | 65.9k | 45.6k | 30.4k | 27.4k |

![Overview](img/bench/overview.png)

![Startup time](img/bench/startup_time.png)

![Memory RSS](img/bench/memory_rss.png)

![Artifact size](img/bench/artifact_size.png)

![GET /api/tasks](img/bench/scenario_list_tasks.png)

![GET /api/tasks/1](img/bench/scenario_get_task.png)

![GET /api/tasks/xml](img/bench/scenario_list_tasks_xml.png)

![PUT /api/tasks](img/bench/scenario_update_task.png)

### Setup

Each framework uses its default idiomatic stack: Iridium on Undertow + Avaje Jsonb + Jackson XML; Micronaut on Netty + Micronaut Serde; Quarkus on Vert.x / RESTEasy Reactive + Jackson; Spring Boot on Tomcat + Jackson. All apps run with `-Xms256m -Xmx512m -XX:+UseG1GC` and logging set to `ERROR`.

- **Startup:** process launch to first `HTTP 200` on `GET /api/tasks`, 5 cold starts in alternating order, median.
- **Memory:** `VmRSS` from `/proc/<pid>/status` right after startup and peak `VmRSS` observed during load.
- **Load:** `oha` closed-loop (`-z 2s -w -r 0`) at concurrency `1`, `16`, and `64` after a 2s discarded warmup on a fresh JVM per app/scenario.
- **Versions:** Iridium `27.0.0`, Micronaut `5.2.10`, Quarkus `4.0.2`, Spring Boot `4.1.1`.

## Requirements

- Java 25
- Gradle 9

## License

Licensed under the [Apache License 2.0](LICENSE.txt).
