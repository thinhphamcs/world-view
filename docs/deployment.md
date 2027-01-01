# Deployment and cost

Nothing is deployed yet. The **cost review** (roadmap 9) is done: this page is the plan, the costs and what each later chat has to build. Why each piece was chosen: [decision 16](decisions.md#16-production-aws-ec2-ipv6-only-behind-cloudflare-frontend-on-s3--cloudfront-hybrid-54year). Prices are rough (us-east-1, checked 2026-12); check them again in the console before buying.

## The plan

```
            visitors (IPv4 or IPv6)
               │                       │
   worldviewfeed.com             api.worldviewfeed.com
   (Cloudflare DNS, grey cloud)  (Cloudflare proxy, orange cloud, Full strict)
               │                       │  IPv6 only
               ▼                       ▼
   CloudFront ─► S3 (private)    ┌──── EC2 t4g.micro (1 GB, ARM, 8 GB gp3) ────┐
   Angular build, HTTPS (ACM)    │  Docker                                      │
                                 │   ├─ Spring Boot (direct mode, HTTPS with    │
                                 │   │   a Cloudflare Origin Certificate)  ─────│──► feeds.npr.org
                                 │   └─ Postgres                                │
                                 │  timer: pull new image, restart, prune  ─────│──► Docker Hub
                                 │  nightly pg_dump  ───────────────────────────│──► S3 (private backups)
                                 └──────────────────────────────────────────────┘

   GitHub Actions ──► Docker Hub (backend image)       never connects to EC2
   GitHub Actions ──► S3 + CloudFront (frontend files, OIDC login)
```

| Piece | Choice |
|---|---|
| Host | AWS EC2 `t4g.micro` (1 GB RAM, ARM) |
| Runs | Docker: Spring Boot + Postgres containers, no Kafka |
| Disk | EBS 8 GB gp3, Docker log cap, `docker image prune` on deploy |
| Address | IPv6 only (free), no public IPv4 |
| API in front | Cloudflare proxy at `api.worldviewfeed.com`, SSL mode **Full (strict)** |
| Frontend | S3 (private) + CloudFront at `worldviewfeed.com` |
| Backend deploys | pull-based: GitHub → Docker Hub, server pulls on a timer |
| Frontend deploys | GitHub → S3 + CloudFront cache clear, OIDC |
| Backups | nightly `pg_dump` → private S3 bucket, 30-day lifecycle |
| Messaging | Hybrid: `direct` in prod, `kafka` only on the dev machine |
| Prod database | starts empty; Flyway creates the table (V1) on the first start |
| Cost guard | AWS Budget email alert at $10/month |

## Cost

| Item | ~Per year |
|---|---|
| EC2 `t4g.micro`, 1-year EC2 Instance Savings Plan (~$0.0053/h, no upfront) | ~$46 |
| EBS 8 GB gp3 | ~$8 |
| Public IPv4 | $0 (IPv6 only) |
| Postgres | $0 (same machine) |
| S3 (backups + frontend files) | cents |
| CloudFront, ACM certificate, Cloudflare proxy, Docker Hub, AWS Budgets | $0 |
| **AWS total** | **~$54** |
| Domain `worldviewfeed.com` (Cloudflare) | already paid, renews yearly |

- **Year one is ~$57:** the first month runs on-demand (~$7) until everything works; **then** buy the Savings Plan (Billing → Savings Plans → EC2 Instance Savings Plan, family `t4g`, region, 1 year, no upfront). The year is paid even if the server stops.
- **Budget:** ~$54/year for AWS plus the domain, raised from ~$20–30 because AWS was chosen on purpose (decision 16).

What it would have cost otherwise (for reference):

| Instead of | It would be | ~Per year |
|---|---|---|
| IPv6 only | an Elastic IP (public IPv4) | +$44 |
| Savings Plan | on-demand | +$28 |
| Postgres on EC2 | RDS | +$140–170 |
| Hybrid | Kafka in prod (`t4g.small`/`medium`, 2–4 GB) | +$75–220 |
| S3 + CloudFront | — | (Cloudflare Pages would also be $0) |

## Watch out: things that add a bill

| Surprise | Cost | Avoid / fix |
|---|---|---|
| Elastic IP not attached to a running server | ~$3.65/month | release it |
| A test server or disk left running | $5–30/month | delete it |
| NAT gateway (some wizards create one by default) | ~$32/month | not needed: delete it |
| EBS snapshots | per GB-month | not used, backups go to S3 |
| CloudWatch log storage | per GB | not used, logs stay in Docker (capped) |
| Bots flooding the API | traffic | Cloudflare rate-limit rule |
| Leaked AWS keys (crypto mining) | hundreds+ in days | OIDC and IAM roles, no long-lived keys; the $10 budget alert catches it within a day |
| Docker Hub pull limits | — | a check every ~15 min should be well within them; a free account raises them. Confirm in the deploy chat |

## Hybrid

Production runs in `direct` mode; Kafka runs only locally in Docker for learning (`kafka` mode). Same code, a flag decides the path.

| | Production | Local (dev machine) |
|---|---|---|
| Flag | `direct` | `kafka` |
| Kafka | not installed | in Docker, when wanted |
| Postgres | production database (starts empty) | separate local database |
| Cost | ~$54/year | free |

Rules:
- **Keep the databases separate.** The dev machine never writes to production, not even a one-time copy.
- **Test both paths.** Production never runs the Kafka path, so tests must keep it working.

## Refactor plan for `direct` mode (prep chat)

✅ Built in `feature/direct-messaging`, see [decision 19](decisions.md#19-kafkadirect-switch-world-viewmessagingmode-default-direct). The setting is `world-view.messaging.mode: kafka | direct` (missing → `direct`; `application.yaml` sets `kafka` for local runs).

```
kafka:  scheduler → RssEntryProducer → Kafka → RssEntryConsumer → RssEntryService.saveIfNew → Postgres
direct: scheduler → DirectRssEntryPublisher ────────────────────→ RssEntryService.saveIfNew → Postgres
```

The scheduler depends on the `RssEntryPublisher` interface; `@ConditionalOnProperty` decides which implementation exists. Unchanged: feed service, mapper, DTO, entity, repository, REST API, frontend.

**Done in `chore/prod-config`** (the prod profile `application-prod.yaml`, [decision 21](decisions.md#21-prod-profile-application-prodyaml-turned-on-by-spring_profiles_activeprod)):

- `world-view.messaging.mode: direct`, written out (`application.yaml` says `kafka`, so the missing-setting default never applies when that file is loaded).
- Switch Kafka auto-configuration off, so not even Kafka's idle helper beans are created in production:
  ```yaml
  spring:
    autoconfigure:
      exclude:
        - org.springframework.boot.kafka.autoconfigure.KafkaAutoConfiguration
        - org.springframework.boot.kafka.autoconfigure.metrics.KafkaMetricsAutoConfiguration
  ```
  (Class names checked in the Spring Boot 4.1.3 jar, `spring-boot-kafka`. With these excluded, `kafka` mode can't start, which is what production wants.) `WorldViewApplicationProdProfileTests` checks that no `KafkaTemplate` or `KafkaAdmin` bean exists; a real run with Kafka stopped logged no Kafka line at all.

**Docker chat:** the production compose file has no Kafka service, and sets `SPRING_PROFILES_ACTIVE=prod` plus the database settings (`SPRING_DATASOURCE_URL` pointing at the Postgres container, user, password) as environment variables.

## What each later chat builds

| Chat | Deployment work |
|---|---|
| **Prep** | ✅ dependency update + audit and ✅ `.nvmrc` ([decision 17](decisions.md#17-pre-deploy-dependency-update-two-week-cool-down-on-both-sides-no-major-jumps)); ✅ the `direct` switch ([decision 19](decisions.md#19-kafkadirect-switch-world-viewmessagingmode-default-direct)); ✅ Flyway ([decision 20](decisions.md#20-schema-by-flyway-hibernate-only-validates)); ✅ prod profile/config (`mode: direct` + Kafka auto-config excluded, see above; SQL log off, CORS origin `https://worldviewfeed.com`, prod `apiBaseUrl` `https://api.worldviewfeed.com`; [decision 21](decisions.md#21-prod-profile-application-prodyaml-turned-on-by-spring_profiles_activeprod)). Branches in that order; then `dev → main` |
| **Docker** | backend Dockerfile (ARM-compatible image), prod compose (Spring + Postgres, no Kafka, `SPRING_PROFILES_ACTIVE=prod`, datasource env vars), Docker log size cap, Spring serving HTTPS from a certificate file |
| **Deploy + CD** | AWS Budget alert first; EC2 in an IPv6-only subnet, security group open to Cloudflare's IP ranges only; Cloudflare DNS (orange `api`, grey apex) + Origin Certificate + Full (strict); a quick check that IPv4 visitors reach the site; GitHub → Docker Hub workflow + the pull timer (pull, restart, prune); S3 + CloudFront (private bucket, ACM certificate, `index.html` error rule) + GitHub → S3 workflow with OIDC; backup bucket + nightly `pg_dump` + IAM role; prod secrets; path filters (decision 15); Savings Plan after a month |

## Later

- **Retention rule:** delete stories older than N days (30/90) to cap storage. Old news isn't useful to the voice assistant anyway. Optional; disk isn't the reason (~70 MB per feed per year).
- **Prod logging:** ✅ the prod profile turns off the per-query SQL log (`logging.level.org.hibernate.SQL: info`, [decision 21](decisions.md#21-prod-profile-application-prodyaml-turned-on-by-spring_profiles_activeprod)). To debug, switch it on temporarily with the env var `LOGGING_LEVEL_ORG_HIBERNATE_SQL=DEBUG` and restart; no code change. Slow queries can be logged by Postgres itself (`log_min_duration_statement`).
- **`spring.jpa.open-in-view`:** every run logs a warning that it's on by default (a database connection stays open while the JSON response is written). Look at it before deploy: setting it to `false` is the usual choice for an API like this, and nothing relies on it today (checked 2027-01-01: `NewsService` turns entities into `Story` records before returning, and `RssEntry` has no lazy relations). One line in `application.yaml`, plus a real run.
- **Rate limiting** for the public API (`/api/news`) with a Cloudflare rule, not in app code. See [decision 9](decisions.md#9-rest-api-get-apinews-own-response-records-limit-max-25).
- **Prod credentials (CD chat):** the prod DB password is **random and long**, generated once (`openssl rand -base64 32` or a password manager), stored on the server, never in the repo. GitHub logs in to AWS with **OIDC** (short-lived tokens, no stored AWS keys); the server reaches S3 through an **IAM role**; the only long-lived secret in GitHub is a Docker Hub access token (push only). No SSH key in GitHub, because GitHub never connects to the server. (CI's test database uses fake values in the workflow instead, see [decision 15](decisions.md#15-ci-with-github-actions-two-workflows-tests-only-locked-down).)
- **Deploy impact on users.** Backend: a **simple restart** (the timer stops the old container and starts the new one). Spring Boot takes ~10–30 s to start; during that gap API calls fail and an open page shows the error message until the backend is back. The page itself keeps loading, because the frontend lives on CloudFront, not on the server. No data is lost: stories live in Postgres and the app polls on startup. **Zero downtime (blue-green/rolling)** would need ~2× RAM for a minute; only if it ever matters. Even then: **API changes stay additive** (old tabs still run the old frontend, see [decision 9](decisions.md#9-rest-api-get-apinews-own-response-records-limit-max-25)), and **schema changes** go through Flyway ([decision 20](decisions.md#20-schema-by-flyway-hibernate-only-validates)): a new `V<n>__….sql` file runs once on startup, before the app takes requests. Keep them additive too while old code may still be running (add a column first, drop the old one in a later deploy).
- **Frontend URLs need an `index.html` fallback.** Pages like `/news/npr` and `/soon` exist only in Angular's router (in the browser), not as files. `ng serve` handles this in development; in production a CloudFront error rule answers missing files with `/index.html` and status 200, or a refresh or shared link on `/news/npr` gives an error. See [decision 14](decisions.md#14-header-logo--source-tabs-no-all-tab-a--tab-for-whats-coming).
- **IPv4 fallback:** if something the server needs turns out to speak IPv4 only, attach an Elastic IP to the same server (+$44/yr). Nothing to rebuild.
- **Later options:** RDS instead of Postgres on EC2 (dump/restore + a new `SPRING_DATASOURCE_URL`); revisit Spot once backups have been tested.
