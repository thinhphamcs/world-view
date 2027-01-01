# Configuration (`application.yaml`)

File: `backend/src/main/resources/application.yaml`. Database credentials come from `.env` at the repo root (not committed), loaded by `run_backend.sh` / `run_test.sh`.

| Key | Value | Notes |
|-----|-------|-------|
| `spring.datasource.url` | `jdbc:postgresql://localhost:5432/${POSTGRES_DB}` | creds from `.env` |
| `spring.jpa.hibernate.ddl-auto` | `validate` | Hibernate checks that `rss_entry` matches the entity and stops the app if not; it never changes the table. **Flyway** creates and changes it (see *Schema (Flyway)* below, [decision 20](decisions.md#20-schema-by-flyway-hibernate-only-validates)) |
| `spring.kafka.bootstrap-servers` | `localhost:9092` | |
| `spring.kafka.consumer.group-id` | `world-view-consumer-group` | committed offsets are stored per group |
| `spring.kafka.consumer.auto-offset-reset` | `earliest` | a **new** consumer group starts from the oldest message; an existing group continues after its committed offset |
| `spring.kafka.consumer.value-deserializer` | `JacksonJsonDeserializer` | turns JSON messages into `RssEntryDto` |
| `spring.json.value.default.type` | `com.worldviewfeed.dto.RssEntryDto` | fallback type for messages without a type header |
| `spring.json.trusted.packages` | `com.worldviewfeed.dto` | only classes in this package may be deserialized |
| `spring.kafka.producer.value-serializer` | `JacksonJsonSerializer` | turns `RssEntryDto` into JSON before sending |
| `logging.level.org.hibernate.SQL` | `debug` | logs every SQL statement Hibernate runs (with `?` for values, so no data in logs). Uses the normal logger, unlike `spring.jpa.show-sql`. `info` in the prod profile; switch on there with the env var `LOGGING_LEVEL_ORG_HIBERNATE_SQL=DEBUG` (see [deployment.md](deployment.md#later)) |
| `npr.feed.url` | `https://feeds.npr.org/1014/rss.xml` | NPR Politics feed |
| `world-view.scheduling.enabled` | `true` | read by `SchedulingConfig` (`@ConditionalOnProperty`, `matchIfMissing = true`, so leaving it out also means `true`). `false` turns off all `@Scheduled` jobs |
| `world-view.messaging.mode` | `kafka` | `kafka` or `direct`, read by `@ConditionalOnProperty` on `RssEntryProducer`, `RssEntryConsumer` (both `kafka`) and `DirectRssEntryPublisher` (`direct`, `matchIfMissing = true`, so leaving it out means `direct`). Any other value: no publisher bean, the app won't start. Production sets `direct` in the prod profile (see *Prod profile* below). One run in direct mode without editing this file: `WORLDVIEW_MESSAGING_MODE=direct ./run_backend.sh`. See [decision 19](decisions.md#19-kafkadirect-switch-world-viewmessagingmode-default-direct) |
| `world-view.cors.allowed-origins` | `http://localhost:4200` | read by `WebConfig`. Browser origins allowed to call `/api/**` (`GET` only). Comma-separated for several. The prod profile sets `https://worldviewfeed.com`. See [decision 10](decisions.md#10-frontend-reaches-the-api-through-cors-not-a-dev-proxy) |

**Environment variables win over this file.** Spring turns a key into a variable name by replacing `.` with `_`, dropping `-` and uppercasing: `world-view.messaging.mode` → `WORLDVIEW_MESSAGING_MODE`, `logging.level.org.hibernate.SQL` → `LOGGING_LEVEL_ORG_HIBERNATE_SQL`.

Kafka broker settings live in `kafka/server.properties` (KRaft, PLAINTEXT on 9092, controller on 9093, internal-topic replication factor 1). See [decisions.md](decisions.md#1-single-kafka-broker-internal-topic-replication-factor-1).

## Schema (Flyway)

The tables come from SQL files in `backend/src/main/resources/db/migration/` (Flyway's default folder, so no setting is needed), not from the entity. Spring Boot runs Flyway on every startup, **before** Hibernate: it runs each file not yet recorded in its own table `flyway_schema_history`, in number order, once per database. Then Hibernate validates.

| File | Creates |
|---|---|
| `V1__create_rss_entry.sql` | sequence `rss_entry_seq` (increment 50, matches `allocationSize`) and table `rss_entry` (primary key `id`, unique `link`) |

- Name: capital `V`, version, **two** underscores, description. A file that has run is frozen (checksum); change the schema with a new file, together with the entity change.
- `SPRING_FLYWAY_BASELINE_ON_MIGRATE=true` was used **once** on the dev database (its table already existed): it records "already at V1" and skips V1. It's not in any YAML on purpose. Never set it in production.
- No Flyway keys in `application.yaml`: the defaults (folder, `spring.flyway.enabled: true`) are what we want.


## Prod profile (`application-prod.yaml`)

File: `backend/src/main/resources/application-prod.yaml`, turned on by the environment variable **`SPRING_PROFILES_ACTIVE=prod`** (the prod compose file sets it; locally: `SPRING_PROFILES_ACTIVE=prod ./run_backend.sh`). Without that variable the file is ignored. Spring layers it **on top of** `application.yaml`, so it only lists the keys that differ. See [decision 21](decisions.md#21-prod-profile-application-prodyaml-turned-on-by-spring_profiles_activeprod).

| Key | Prod value | Why |
|-----|-----------|-----|
| `world-view.messaging.mode` | `direct` | Hybrid: no Kafka in prod ([decision 19](decisions.md#19-kafkadirect-switch-world-viewmessagingmode-default-direct)). Written out because `application.yaml` says `kafka` |
| `spring.autoconfigure.exclude` | `org.springframework.boot.kafka.autoconfigure.KafkaAutoConfiguration`, `org.springframework.boot.kafka.autoconfigure.metrics.KafkaMetricsAutoConfiguration` | not even idle Kafka beans (`KafkaTemplate`, `KafkaAdmin`) exist. A misspelled class name stops the app |
| `logging.level.org.hibernate.SQL` | `info` | no line per SQL statement. Debug one run with `LOGGING_LEVEL_ORG_HIBERNATE_SQL=DEBUG` |
| `world-view.cors.allowed-origins` | `https://worldviewfeed.com` | the frontend's domain (CloudFront); the API is on `api.worldviewfeed.com`, a different origin ([decision 10](decisions.md#10-frontend-reaches-the-api-through-cors-not-a-dev-proxy)) |

Not in the file: the database settings (environment variables on the server, Docker chat) and scheduling (stays `true`). Checked by `WorldViewApplicationProdProfileTests`, which turns on `prod` **and** `test` (`@ActiveProfiles({"prod", "test"})`): with several profiles the **last one wins**, so the test profile's `scheduling.enabled: false` applies on top of prod.

**Frontend counterpart:** `frontend/src/environments/environment.ts` (the production build, `ng build`) has `apiBaseUrl: 'https://api.worldviewfeed.com'`; `environment.development.ts` (`ng serve`, `ng test`) has `http://localhost:8080`.

## Test profile (`application-test.yaml`)

File: `backend/src/test/resources/application-test.yaml`, turned on by `@ActiveProfiles("test")` on `WorldViewApplicationTests` and `WorldViewApplicationDirectModeTests` (and, together with `prod`, on `WorldViewApplicationProdProfileTests`). Spring layers it **on top of** `application.yaml`, so it only lists the keys that differ. (Don't name it `application.yaml`: in test resources that would replace the main file instead of overriding it.)

| Key | Test value | Why |
|-----|-----------|-----|
| `spring.jpa.hibernate.ddl-auto` | `validate` | Hibernate checks that `rss_entry` matches the entity and never changes it. Fails if a column is missing. Same as `application.yaml` since [decision 20](decisions.md#20-schema-by-flyway-hibernate-only-validates); kept so the tests never change the schema even if the main file changes |
| `spring.kafka.listener.auto-startup` | `false` | the `@KafkaListener` container is created (wiring checked) but never connects |
| `world-view.scheduling.enabled` | `false` | no NPR poll, so nothing is sent to Kafka |

See [decisions.md](decisions.md#7-context-test-uses-a-test-profile-no-side-effects).

The test profile doesn't set `world-view.messaging.mode`, so `WorldViewApplicationTests` inherits `kafka`. `WorldViewApplicationDirectModeTests` uses the same profile plus `@SpringBootTest(properties = "world-view.messaging.mode=direct")`, which overrides the setting for that one class (Spring starts a separate context for it). See [decision 19](decisions.md#19-kafkadirect-switch-world-viewmessagingmode-default-direct).
