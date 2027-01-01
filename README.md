# world-view

[![backend](https://github.com/thinhphamcs/world-view/actions/workflows/backend.yml/badge.svg?branch=main)](https://github.com/thinhphamcs/world-view/actions/workflows/backend.yml) [![frontend](https://github.com/thinhphamcs/world-view/actions/workflows/frontend.yml/badge.svg?branch=main)](https://github.com/thinhphamcs/world-view/actions/workflows/frontend.yml)

54 backend tests (~98% line coverage, JaCoCo) · 13 frontend tests · run on every PR to `dev` and `main` ([decision 15](docs/decisions.md#15-ci-with-github-actions-two-workflows-tests-only-locked-down))

## 1. What this project is

An ad-free, paywall-free news dashboard. RSS news, weather alerts, and trending topics, plus an audio/radio player, all in one place. The backend is a client-agnostic news API: the Angular dashboard is the first client, a home voice assistant is a planned second one.

## 2. Tech stack

| Layer      | Tech                                                     |
|------------|----------------------------------------------------------|
| Backend    | Spring Boot 4.1, Java 17, Maven                          |
| RSS parse  | Rome 2.1.0                                               |
| HTML→text  | jsoup 1.24.1                                             |
| Messaging  | Apache Kafka 4.3.1 (KRaft mode, single node, no ZooKeeper), local only; `direct` mode without Kafka |
| Database   | PostgreSQL 16 via Spring Data JPA / Hibernate; schema by Flyway 12 |
| Frontend   | Angular 21 (SCSS, no SSR), Vitest for tests, Node 26     |
| Infra      | Docker Compose                                           |

## 3. Data flow

```
 NPR RSS feed
      │  (on startup, then every 15 min)
      ▼
 RssPollingScheduler ──► RssFeedService.fetchLatestEntries()     ✅ done
      │
      ▼
 RssEntryMapper: SyndEntry → RssEntryDto                          ✅ done
      │  (description HTML → plain text; incomplete entries skipped)
      ▼
 RssEntryPublisher: world-view.messaging.mode decides the path   ✅ done
      │
      ├─ kafka:  RssEntryProducer → topic "rss-entries" (key = link)
      │          → RssEntryConsumer (@KafkaListener) ─┐
      └─ direct: DirectRssEntryPublisher ─────────────┤  (production)
                                                      ▼
 RssEntryService.saveIfNew: skip incomplete/duplicate, else save  ✅ done
      │
      ▼
 RssEntryRepository → Postgres table rss_entry                    ✅ done
      │
      ▼
 NewsService → NewsController: GET /api/news (JSON, newest first) ✅ done
      │
      ▼
 Angular news list (CORS allows :4200), Load more, error message  ✅ done
 Header: logo + source tabs (/news/npr, 🚧 /soon)                  ✅ done
```

## 4. Docs

| File | What's in it |
|---|---|
| [docs/cheatsheet.md](docs/cheatsheet.md) | Git, Docker, Postgres, Kafka and Maven commands, with explanations |
| [docs/decisions.md](docs/decisions.md) | Why things are the way they are (no images, `TEXT NOT NULL`, required fields, jsoup, ...) |
| [docs/deployment.md](docs/deployment.md) | Production plan (AWS EC2 + Cloudflare, S3 + CloudFront, Hybrid), costs, what each deploy chat builds |
| [docs/configuration.md](docs/configuration.md) | `application.yaml` keys explained |
| [docs/conventions.md](docs/conventions.md) | Test naming convention |

## 5. Repository layout

```
world-view/
├── README.md                  # this file
├── .github/workflows/         # CI: backend.yml (Postgres service, ./mvnw test), frontend.yml (npm ci, npm test)
├── docker-compose.yml         # postgres + kafka
├── .env                       # NOT committed — POSTGRES_USER / POSTGRES_PASSWORD / POSTGRES_DB
├── kafka/
│   ├── server.properties      # KRaft broker+controller, PLAINTEXT on 9092, controller on 9093,
│   │                          #   internal topic replication factor 1 (single broker)
│   └── kafka-entrypoint.sh    # formats storage on first boot, then starts the broker
├── docs/                      # see section 4
├── backend/
│   ├── pom.xml
│   ├── mvnw, .mvn/wrapper/    # Maven wrapper: downloads a pinned, checksum-verified Maven (no global install needed)
│   ├── run_backend.sh         # loads ../.env then `./mvnw spring-boot:run`
│   ├── run_test.sh            # loads ../.env then `./mvnw test`; extra args are passed on (e.g. -Dtest=...)
│   └── src/
│       ├── main/java/com/worldviewfeed/
│       │   ├── WorldViewApplication.java
│       │   ├── config/
│       │   │   ├── NprFeedProperties.java    # binds npr.feed.url
│       │   │   ├── SchedulingConfig.java     # @EnableScheduling
│       │   │   └── WebConfig.java            # CORS: /api/**, GET only, origins from world-view.cors.allowed-origins
│       │   ├── constant/KafkaTopics.java     # topic names shared by producer and consumer
│       │   ├── controller/NewsController.java  # GET /api/news?page=&limit= (defaults 0/20, max 25, 400 on bad values)
│       │   ├── mapper/RssEntryMapper.java    # SyndEntry → RssEntryDto (date fallback, HTML → plain text)
│       │   ├── service/
│       │   │   ├── RssFeedService.java       # fetch + parse feed with Rome
│       │   │   ├── RssPollingScheduler.java  # @Scheduled every 15 min: fetch, map, skip incomplete, publish
│       │   │   ├── RssEntryPublisher.java    # interface publish(dto): what the scheduler depends on
│       │   │   ├── RssEntryProducer.java     # kafka mode: sends RssEntryDto to rss-entries, key = link
│       │   │   ├── RssEntryConsumer.java     # kafka mode: listens on rss-entries, passes each entry to RssEntryService
│       │   │   ├── DirectRssEntryPublisher.java  # direct mode (default): passes each entry straight to RssEntryService
│       │   │   ├── RssEntryService.java      # saveIfNew: skips incomplete/duplicate, saves new entries
│       │   │   └── NewsService.java          # page of stories newest first → PageResponse<Story>
│       │   ├── dto/
│       │   │   ├── RssEntryDto.java          # Kafka message record: link, title, summary, publishedAt, sourceName + isComplete()
│       │   │   ├── Story.java                # API record for one news item (id, title, summary, link, sourceName, publishedAt)
│       │   │   └── PageResponse.java         # generic API page: items, page, size, totalElements, totalPages, hasNext
│       │   ├── entity/RssEntry.java          # JPA entity, table rss_entry
│       │   └── repository/RssEntryRepository.java  # JpaRepository<RssEntry, Long> + existsByLink + newest-first paged query
│       ├── main/resources/application.yaml   # see docs/configuration.md
│       ├── main/resources/application-prod.yaml  # prod profile: direct, Kafka auto-config off, SQL log off, prod CORS (decision 21)
│       ├── main/resources/db/migration/V1__create_rss_entry.sql  # Flyway: creates rss_entry (decision 20)
│       └── test/
│           ├── java/.../WorldViewApplicationTests.java   # contextLoads + kafka-mode beans + Flyway ran, "test" profile (needs Postgres up)
│           ├── java/.../WorldViewApplicationDirectModeTests.java  # direct-mode beans: no producer/consumer (needs Postgres up)
│           ├── java/.../WorldViewApplicationProdProfileTests.java # prod + test profiles: direct, no Kafka beans, prod CORS + SQL log (needs Postgres up)
│           ├── java/.../config/WebConfigTest.java            # @WebMvcTest: allowed origin gets the CORS header, others 403
│           ├── java/.../controller/NewsControllerTest.java   # @WebMvcTest: JSON shape, defaults, 400s (no database)
│           ├── java/.../dto/RssEntryDtoTest.java
│           ├── java/.../mapper/RssEntryMapperTest.java
│           ├── java/.../repository/RssEntryRepositoryTest.java  # @DataJpaTest on dev Postgres, rolled back (needs Postgres up)
│           ├── java/.../service/NewsServiceTest.java
│           ├── java/.../service/DirectRssEntryPublisherTest.java
│           ├── java/.../service/RssEntryConsumerTest.java
│           ├── java/.../service/RssEntryProducerTest.java
│           ├── java/.../service/RssEntryServiceTest.java
│           ├── java/.../service/RssFeedServiceTest.java
│           ├── java/.../service/RssPollingSchedulerTest.java
│           ├── resources/application-test.yaml           # test profile, see docs/configuration.md
│           └── resources/sample-feed-only-2.xml          # 2-entry NPR fixture
└── frontend/                  # Angular 21, Vitest (see decisions 10–12)
    ├── .npmrc                 # ignore-scripts=true (no install-time code from packages)
    ├── .nvmrc                 # Node major version (26), also read by CI
    └── src/
        ├── environments/      # apiBaseUrl: https://api.worldviewfeed.com (prod build) / http://localhost:8080 (ng serve, ng test)
        └── app/
            ├── app.ts|html|scss       # shell: header (logo + source tabs) + <router-outlet />
            ├── app.routes.ts          # /news/npr → NewsList, /soon → ComingSoon; '' and unknown → /news/npr
            ├── app.config.ts          # provideRouter, provideHttpClient
            ├── models/                # Story, PageResponse<T> (match the API records)
            ├── services/news.service.ts       # GET /api/news?page=&limit= → Observable<PageResponse<Story>>
            └── components/
                ├── news-list/                 # stories in signals, Load more (appends), "caught up" at the end, error message
                └── coming-soon/               # the 🚧 tab: what's planned next
                                               # each component: .ts, .html, .scss (+ .spec.ts where it has behaviour)
```

## 6. Running locally

Prerequisites: Java 17, Docker Desktop (running), Node for the frontend. Maven is **not** required. The scripts use `./mvnw`, which downloads the Maven version pinned in `.mvn/wrapper/maven-wrapper.properties` and verifies its SHA-256.

1. Create `.env` at the repo root:
   ```
   POSTGRES_USER=...
   POSTGRES_PASSWORD=...
   POSTGRES_DB=...
   ```
2. Start the infrastructure from the repo root:
   ```bash
   docker compose up -d
   ```
   Postgres runs on `localhost:5432` and Kafka on `localhost:9092`.
3. Start the backend:
   ```bash
   cd backend
   ./run_backend.sh
   ```
   On startup it polls NPR right away. Look for `Published N entries, skipped M incomplete` and `Processing new entry with link ...` (or `already exists`) in the log.
   `application.yaml` runs the **kafka** path. To run the **direct** path (as in production, no Kafka needed) without editing it:
   ```bash
   WORLDVIEW_MESSAGING_MODE=direct ./run_backend.sh
   ```
   See [decision 19](docs/decisions.md#19-kafkadirect-switch-world-viewmessagingmode-default-direct).
   To run with **all** production settings (the `prod` profile: direct, no Kafka beans, quiet SQL log, CORS only for `https://worldviewfeed.com`), still on your local Postgres:
   ```bash
   SPRING_PROFILES_ACTIVE=prod ./run_backend.sh
   ```
   The dev frontend can't call it while it runs like this (CORS). See [decision 21](docs/decisions.md#21-prod-profile-application-prodyaml-turned-on-by-spring_profiles_activeprod).
4. Run the backend tests. Postgres must be up for `contextLoads` and `RssEntryRepositoryTest` (Kafka isn't needed).
   ```bash
   cd backend
   ./run_test.sh
   ./mvnw test -Dtest=RssEntryMapperTest    # a single test class (no Docker needed for unit tests)
   ```
   Every test run also writes a coverage report: `open target/site/jacoco/index.html` (see [cheatsheet](docs/cheatsheet.md#coverage-report-jacoco)).
   `contextLoads` runs with the `test` profile: no scheduler, no Kafka listener, and Hibernate only **validates** the schema. The table itself comes from Flyway, which runs first, also on a fresh Docker volume. See [decision 7](docs/decisions.md#7-context-test-uses-a-test-profile-no-side-effects) and [decision 20](docs/decisions.md#20-schema-by-flyway-hibernate-only-validates).
5. Start the frontend (with the backend running, so the list has data):
   ```bash
   cd frontend
   npm ci                      # exact lockfile versions; install scripts off via .npmrc
   npm start                   # http://localhost:4200, rebuilds on save
   npm test -- --watch=false   # Vitest, run once
   ```
   The dev build calls `http://localhost:8080`; the backend allows that origin with CORS ([decision 10](docs/decisions.md#10-frontend-reaches-the-api-through-cors-not-a-dev-proxy)). More npm commands in the [cheatsheet](docs/cheatsheet.md#npm-frontend).

**CI:** every PR into `dev` or `main` (and every merge into them) runs both test suites on GitHub Actions, each on a fresh machine: `backend` with its own throwaway Postgres, `frontend` with `npm ci`. Both checks must pass before merging. See [decision 15](docs/decisions.md#15-ci-with-github-actions-two-workflows-tests-only-locked-down) and the [cheatsheet](docs/cheatsheet.md#github-actions-ci).

To check the data in Postgres and Kafka, see [docs/cheatsheet.md](docs/cheatsheet.md). If port 8080 is already in use, find the process with `lsof -nP -iTCP:8080 -sTCP:LISTEN`.

## 7. Roadmap

Rough order. Each item maps to one branch.

1. ✅ **`feature/kafka-consumer`**: listen on `rss-entries`, save new entries, skip duplicate links.
2. ✅ **`feature/kafka-producer`**: mapper (date fallback published → updated → fetch time) and producer (key = link).
3. ✅ **End-to-end check**: rows land in `rss_entry` (needed Kafka replication factor 1, see [decisions](docs/decisions.md#1-single-kafka-broker-internal-topic-replication-factor-1)). A repeat poll logs `Entry with link ... already exists.` for every known story (seen 2026-12-20).
4. ✅ **`feature/expand-entity`**: `title` + `summary` (`TEXT NOT NULL`, both required), HTML stripped with jsoup, incomplete entries skipped in scheduler and consumer. No images. See [decisions 2–5](docs/decisions.md).
   - ✅ **`chore/docs-split`**: cheatsheet; decisions, deployment and configuration moved to `docs/`.
   - ✅ **`chore/test-profile`**: `WorldViewApplicationTests` runs with a `test` profile: no scheduler, no Kafka listener, `ddl-auto: validate`. See [decision 7](docs/decisions.md#7-context-test-uses-a-test-profile-no-side-effects).
   - ✅ **`chore/jacoco`**: coverage report at `target/site/jacoco/index.html` after every test run. It found `RssFeedService.fetchLatestEntries` untested, which now has a test via a `file:` URL. See [decision 8](docs/decisions.md#8-jacoco-coverage-report-a-tool-not-a-target).
5. ✅ **`feature/rest-api`**: `GET /api/news?page=…&limit=…`, newest first, client-agnostic JSON. See [decision 9](docs/decisions.md#9-rest-api-get-apinews-own-response-records-limit-max-25).
6. ✅ **`feature/frontend-news-list`**: Angular news list, text-first (headline linking to the original, summary, source badge, time), newest first, Load more while `hasNext`, error message on failure. Backend allows the dev origin with CORS. See [decisions 10–12](docs/decisions.md#10-frontend-reaches-the-api-through-cors-not-a-dev-proxy).
   - ✅ **`feature/frontend-design`**: header with a text logo linking home and source tabs (`NPR`, `🚧` → a "coming soon" panel), each tab its own URL, active tab highlighted by `routerLinkActive`; source pill removed from stories, date as `Dec 9, 2026 9:07 PM` in a `<time>`, "You're all caught up on NPR." at the end of the list. Reddit and Spotify dropped. See [decisions 13–14](docs/decisions.md#13-logo-a-text-wordmark-that-links-home-no-image-logo).
7. **More sources**: more RSS feeds (make `NprFeedProperties` a list, add `?source=` to the API and `news/:source` in the frontend), then weather alerts, trending topics, maybe a radio player. Possibly topic tags from `entry.getCategories()`.
8. **Later: voice assistant client** that reads news briefings aloud (why summaries are plain text, see [decision 3](docs/decisions.md#3-client-agnostic-api-plain-text-summaries)).
9. **Deploy**. Rough order, about one chat each:
   - ✅ **`chore/ci-pipeline`**: GitHub Actions runs backend and frontend tests on every PR. See [decision 15](docs/decisions.md#15-ci-with-github-actions-two-workflows-tests-only-locked-down).
   - ✅ **`chore/cost-review`**: AWS EC2 `t4g.micro` (IPv6 only, behind Cloudflare) running Spring Boot + Postgres in Docker, frontend on S3 + CloudFront, Hybrid (no Kafka in prod), pull-based deploys, ~$54/year plus the domain. See [decision 16](docs/decisions.md#16-production-aws-ec2-ipv6-only-behind-cloudflare-frontend-on-s3--cloudfront-hybrid-54year) and [docs/deployment.md](docs/deployment.md).
   - ✅ **Prep**, five branches in this order:
     - ✅ **`chore/dependency-update`**: npm and Maven updated with a two-week cool-down, audited, plus `.nvmrc`. See [decision 17](docs/decisions.md#17-pre-deploy-dependency-update-two-week-cool-down-on-both-sides-no-major-jumps).
     - ✅ **`chore/project-cleanup`**: backend moved from `backend/world-view/` to `backend/`, Java package `net.thinhpham.world_view` → `com.worldviewfeed`, docs use the real domain `worldviewfeed.com`. See [decision 18](docs/decisions.md#18-project-cleanup-backend-in-backend-package-comworldviewfeed-domain-worldviewfeedcom).
     - ✅ **`feature/direct-messaging`**: the `kafka` / `direct` switch (`world-view.messaging.mode`, default `direct`), save logic in `RssEntryService`, tests for both paths. See [decision 19](docs/decisions.md#19-kafkadirect-switch-world-viewmessagingmode-default-direct).
     - ✅ **`chore/flyway`**: the schema comes from Flyway SQL files (`V1__create_rss_entry.sql`), Hibernate only validates; CI's `ddl-auto` override removed. See [decision 20](docs/decisions.md#20-schema-by-flyway-hibernate-only-validates).
     - ✅ **`chore/prod-config`**: `application-prod.yaml` (`direct`, Kafka auto-config off, SQL log off, CORS `https://worldviewfeed.com`), turned on by `SPRING_PROFILES_ACTIVE=prod`; prod `apiBaseUrl` `https://api.worldviewfeed.com`. See [decision 21](docs/decisions.md#21-prod-profile-application-prodyaml-turned-on-by-spring_profiles_activeprod).
   - **Docker** (next): backend Dockerfile, prod compose without Kafka.
   - **Deploy + CD**: AWS and Cloudflare setup, GitHub → Docker Hub (backend) and GitHub → S3 (frontend).
