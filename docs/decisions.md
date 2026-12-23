# Decisions

Why things are the way they are. Newest at the bottom. Each entry: what was decided, why, and what it means for the code.

---

## 1. Single Kafka broker, internal-topic replication factor 1

**Branch:** `feature/kafka-producer` (end-to-end check)

- **Decision:** run one KRaft broker and set the internal-topic replication factor (e.g. `__consumer_offsets`) to 1 in `kafka/server.properties`.
- **Why:** the default of 3 can't be met by a single broker. Consumer groups then fail with `FIND_COORDINATOR` timeouts and nothing gets consumed.
- **Consequence:** fine for local development. Not a production-grade Kafka setup (no redundancy), which matches the plan to run Kafka locally for learning (see [deployment.md](deployment.md)).

## 2. No images

**Branch:** `feature/expand-entity`

- **Decision:** don't store or display images from feeds. The dashboard is text-first: headline, summary, source, time, link back to the original.
- **Why:** feed photos are often licensed from agencies (AP, Getty, Reuters), so the publisher can't pass on rights to them. Hotlinking is a legal gray area (Perfect 10 v. Amazon vs. Goldman v. Breitbart); re-hosting is clearly worse. Images also add nothing for the voice client (decision 3), and they make parsing messier (enclosures, `media:` tags, `<img>` inside HTML).
- **Consequence:** no `imageUrl` field. If a screen-based client ever needs one, it's a single nullable column to add later. A source badge/label can provide visual variety instead.

## 3. Client-agnostic API, plain-text summaries

**Branch:** `feature/expand-entity`

- **Decision:** world-view is a news backend. The Angular dashboard is the first client; a home voice assistant ("what's the news?") is a planned second one. Summaries are stored as **plain text**, with HTML stripped server-side.
- **Why:** text-to-speech would read markup and entities aloud (`<p>`, "amp"). Cleaning once in the backend means every client gets clean text.
- **Consequence:** `RssEntryMapper` runs the description through jsoup (decision 5). The REST API (roadmap step 5) should return clean JSON with paging/limit, not something shaped only for Angular.

## 4. `title` and `summary` are required, stored as `TEXT NOT NULL`

**Branch:** `feature/expand-entity`

- **Decision:** an entry needs **both** a title and a summary; null or blank counts as missing. Both columns are `TEXT NOT NULL`.
- **Why required:** a briefing that is sometimes headline + story and sometimes just a headline is choppy, and a summary without a headline gives the dashboard nothing to show. "Blank" matters because a description containing only `<img>` becomes `""` after HTML stripping.
- **Why `TEXT`:** in Postgres, `TEXT` and `VARCHAR(n)` are stored and perform the same. A length limit would only make `save()` throw on an unusually long value and lose the story. Storage depends on the actual content, not the type.
- **Where it's enforced:** `RssEntryDto.isComplete()` is the single rule. The **scheduler** skips incomplete entries with a warning before they reach Kafka; the **consumer** checks again (old messages from before the change, or any other producer). The `NOT NULL` constraint is only the last safety net. `isComplete()` is `@JsonIgnore`d so Jackson doesn't add a `"complete"` field to the JSON.
- **Consequence:** the existing dev rows had no title, and Postgres can't add a `NOT NULL` column to a table that already has rows, so the dev table was dropped. The poller refills it.

## 5. jsoup for HTML → text

**Branch:** `feature/expand-entity`

- **Decision:** use jsoup's `Jsoup.parse(html).text()` instead of a regex.
- **Why:** a regex like `<[^>]*>` doesn't decode entities (`&amp;` stays) and breaks on tricky HTML. jsoup is the standard Java HTML parser: mature, MIT-licensed, no transitive dependencies. It also collapses whitespace and keeps words apart across block elements.
- **Consequence:** one new dependency (`org.jsoup:jsoup`). `toPlainText` must handle a `null` value itself, because `Jsoup.parse(null)` throws.

## 6. Kafka/direct switch: deliberately not built yet

> **Superseded by [decision 19](#19-kafkadirect-switch-world-viewmessagingmode-default-direct):** the cost review chose Hybrid ([decision 16](#16-production-aws-ec2-ipv6-only-behind-cloudflare-frontend-on-s3--cloudfront-hybrid-54year)), so the switch is now built.

**Branch:** `feature/expand-entity` (discussion)

- **Decision:** don't add a `kafka` vs `direct` feature flag now.
- **Why:** it's only needed if the cost review picks Hybrid or no-Kafka production (see [deployment.md](deployment.md)). Building it now means two code paths to test before there's any benefit (YAGNI). It stays cheap to add later, because only `RssEntryProducer` and `RssEntryConsumer` know about Kafka.
- **Consequence:** when needed: a property like `world-view.messaging: kafka | direct` plus `@ConditionalOnProperty`. The rough refactor plan is in [deployment.md](deployment.md).

## 7. Context test uses a `test` profile (no side effects)

**Branch:** `chore/test-profile`

- **Decision:** keep `WorldViewApplicationTests` (`contextLoads`) and run it with a `test` profile: scheduling off (`world-view.scheduling.enabled: false`, read by `@ConditionalOnProperty` on `SchedulingConfig`), Kafka listener `auto-startup: false`, and `ddl-auto: validate` against the dev Postgres.
- **Why keep the test:** unit tests build classes by hand, so they never catch wiring bugs: a typo in a repository method name, a bad entity mapping, a bean Spring can't create, config that doesn't bind. Only starting the context does.
- **Why the profile:** before, the test ran the real scheduler (polled NPR and sent 10 real Kafka messages), started the consumer, and could change the dev schema (`ddl-auto: update`). The side effects happened on background threads *after* the test passed, so they were easy to miss.
- **Why dev Postgres + `validate`, not H2 or Testcontainers:** zero new dependencies, real Postgres. `validate` only reads the schema, and with the scheduler and listener off nothing writes. H2 is a fake Postgres (the entity uses `columnDefinition = "TEXT"`). Testcontainers is the better tool for real repository tests later, and can be decided then.
- **Consequence:** the test needs Postgres up and `.env` (`./run_test.sh`), and the `rss_entry` table must exist, so on a fresh Docker volume run the backend once first. Kafka isn't needed. As a bonus, an entity change that the dev table doesn't have yet now fails the test instead of silently altering the table. Checked by breaking it on purpose: `enabled: true` brings back a `[scheduling-1]` fetch; renaming a column to `titlex` fails with `Schema validation: missing column`.

## 8. JaCoCo coverage report: a tool, not a target

**Branch:** `chore/jacoco`

- **Decision:** add `jacoco-maven-plugin` (build plugin only, not in the app jar) with two executions: `prepare-agent` (attaches the recorder to the test JVM via Surefire's `argLine`) and `report` bound to the **`test`** phase, so `./mvnw test` writes `target/site/jacoco/index.html`. No minimum-coverage check (`jacoco:check`) that fails the build.
- **Why:** the report is for **finding untested code** (red lines). A target number invites tests written to turn lines green rather than to check behaviour, and green only means "ran", not "asserted". `report` defaults to the `verify` phase, which `./mvnw test` never reaches, hence the explicit phase.
- **Consequence:** the Spring Boot parent doesn't manage JaCoCo, so its version is pinned explicitly in `pom.xml` (verified on Maven Central). The first report found `RssFeedService.fetchLatestEntries` untested; it's now tested without the network by pointing `NprFeedProperties` at the fixture via a `file:` URL. Remaining red is deliberate: `main()` and `SchedulingConfig` (off in the test profile, decision 7). `RssEntry.getId()` was red until the REST API (decision 9) started using it.


## 9. REST API: `GET /api/news`, own response records, `limit` max 25

**Branch:** `feature/rest-api`

- **Decision:** `GET /api/news?page=…&limit=…` returns stories newest first (`publishedAt` desc, then `id` desc). Each item is a `Story` record (`id`, `title`, `summary`, `link`, `sourceName`, `publishedAt`), wrapped in a generic page record of our own (`items`, `page`, `size`, `totalElements`, `totalPages`, `hasNext`). `page` defaults to `0`, `limit` defaults to `20`, max `25`. Out-of-range values (`page < 0`, `limit < 1`, `limit > 25`) get a **400** with a plain message; a page past the end is a 200 with empty `items`.
- **Why our own words:** sources each have their own term (RSS "items", Reddit "posts"). The API describes news, not where it came from, so a new source changes nothing for clients. "News" has no singular, hence `/api/news` for the list and `Story` for one item. The table is still `rss_entry`; that's internal.
- **Why own records instead of the entity, `RssEntryDto` or Spring's `Page`:** the JSON is a contract with every client (Angular now, voice assistant later). The entity ties it to the database, `RssEntryDto` ties it to Kafka, and serializing `Page` as-is ties it to Spring internals that can change on an upgrade (Spring Data logs a warning about it). Spring still does the tedious part (`PageRequest`, `LIMIT/OFFSET`, `COUNT`, `page.map`); our wrapper only copies the values out. Adding a field later is safe for clients; renaming or removing one is not.
- **Why a derived query (`findAllByOrderByPublishedAtDescIdDesc(Pageable)`):** the sort is fixed in the repository, so clients can't sort by arbitrary fields, and Spring checks the method name at startup (`contextLoads` catches a typo). `id` is the tie-breaker: feed items often share a timestamp, and without it rows can repeat or vanish between pages.
- **Why 400, not clamping:** a bad value is almost always a client bug; a clear message fixes it fastest. Not a security measure on its own: `page`/`limit` are `int` (non-numbers are rejected by Spring before our code runs) and values are bound parameters, so SQL injection isn't possible here. Request flooding is handled by rate limiting at deploy time (proxy/Cloudflare), noted for the cost review.
- **Tests:** service unit test (Mockito), controller `@WebMvcTest` (no database), `contextLoads` (wiring), and a `@DataJpaTest` against dev Postgres. That one runs in a rolled-back transaction and saves stories dated in 2100 so they're always newest, whatever real rows exist. It's the only test that catches `Asc` typed instead of `Desc`.
- **Later ideas, not built:** urgent/top stories as a new field (`breaking`) or endpoint (`/api/news/top`); `GET /api/news/{id}`.

## 10. Frontend reaches the API through CORS, not a dev proxy

**Branch:** `feature/frontend-news-list`

- **Decision:** the Angular app calls the API with a full base URL (dev: `http://localhost:8080`), and Spring allows it with CORS: only `/api/**`, only `GET`, allowed origins read from a property (dev: `http://localhost:4200`). No Angular dev proxy.
- **Why the problem exists:** the browser treats `localhost:4200` and `localhost:8080` as different origins (scheme + host + port), so it hides responses from another origin unless the server allows it. The browser enforces this, not the server: curl and the planned voice assistant are never affected. CORS protects users' browsers; it isn't a lock on the API.
- **Why CORS over a proxy:** both work. A dev proxy avoids the problem (every request goes through `:4200`, so there's never a cross-origin request), and it's a fine, common choice. CORS was picked for learning, the same reason Kafka is kept: understand the error, the headers and the fix, instead of only opening the gate with `*`.
- **Why narrow + a property:** `*` lets any website's scripts read the API in a visitor's browser, and browsers refuse it together with credentials anyway. A property means prod only needs a different value, with no code change.
- **Consequence:** the frontend needs a per-environment API base URL. In production, if the page and the API share one origin (a reverse proxy, or Spring serving the built files), the CORS config is simply unused; if the frontend is on another domain, set the allowed origin to that domain. Which setup prod uses is decided at the cost review (see [deployment.md](deployment.md)). Tested with MockMvc: an allowed origin gets `Access-Control-Allow-Origin`, any other origin doesn't.

## 11. Frontend layout and tests: folders by layer, separate files, behaviour-only tests

**Branch:** `feature/frontend-news-list`

- **Decision:** under `src/app/`, group by layer like the backend: `models/` (`story.ts`, `page-response.ts`: TypeScript interfaces matching the API records), `services/` (`news.service.ts`: the HTTP call only), `components/<name>/` (one folder per component). Every component is 4 files: `.ts`, `.html`, `.scss`, `.spec.ts`; no inline `template:`/`styles:`. Files are created by hand, not with `ng g`. Component state lives in signals.
- **Why by layer:** it mirrors `controller/`, `service/`, `dto/` in the backend, so things are where you'd expect while learning Angular. Angular's style guide prefers grouping by feature (`news/`, `weather/`); for an app this size either works, and moving folders later is cheap.
- **Why separate files:** inline HTML and CSS inside the `.ts` file gets hard to read and maintain. Component styles are scoped by Angular, so a component's `.scss` can't leak onto other pages.
- **Why by hand:** standalone components need no registration, so `ng g c` only saves typing and adds placeholder content (`<p>… works!</p>`, a "should create" test) that has to be deleted anyway.
- **Why signals:** Angular 21 apps are zoneless by default; changing a plain field inside an HTTP callback doesn't reliably re-render, a signal does.
- **Types:** `publishedAt` is a `string` (JSON has no date type; Spring sends the `Instant` as ISO-8601), formatted with the `date` pipe in the template. `id` is a `number`.
- **Tests (Vitest):** the service with `provideHttpClientTesting()` + `HttpTestingController` (fake HTTP backend: URL, `GET`, params, response passed through, `verify()`), the component with a fake `NewsService` (`vi.fn()`), asserting on the **rendered DOM**: stories shown, "Load more" only when `hasNext`, next page appended, error message on failure. Same split as the backend (`MockMvc` vs `@MockitoBean`). Not tested: CSS and layout (checked by eye), "should create", snapshots. Call `await fixture.whenStable()` before reading the DOM.

## 12. npm safety: exact lockfile, no install scripts, freeze until deploy

**Branch:** `feature/frontend-news-list`

- **Decision:** install with `npm ci` only (exact `package-lock.json` versions, integrity-checked, lockfile never changed). `frontend/.npmrc` sets `ignore-scripts=true`, so packages can't run code during install. Versions stay frozen while developing locally; **before deploying** (cost review, roadmap 9), dependencies on **both** sides (npm and Maven) are updated on purpose with a cool-down, audited, tested and committed on their own. No `npm audit fix`.
- **Why `ci` and no scripts:** most npm supply-chain attacks (e.g. the 2025 `chalk`/`debug` hijack, the Shai-Hulud worm) steal tokens through install scripts or ride in on a freshly published version that `npm install` picks up from a `^` range. `ci` blocks the second, `ignore-scripts` the first. Angular's packages with install scripts (`esbuild`, `@parcel/watcher`, `lmdb`, `msgpackr-extract`) ship prebuilt binaries and work without them; if one ever doesn't, `npm rebuild <package>` runs just that one.
- **Why freeze now:** the first `npm audit` (2026-11-23, lockfile from 2026-07-14) reported 45 advisories. 39 are in build/test tools that only run on the dev machine, mostly bugs in internet-facing servers (the dev server listens on `localhost`). The 6 in Angular itself need SSR or i18n, neither used. Nothing is deployed, so there are no users to protect yet. `npm audit signatures`: all 468 installed packages have verified registry signatures.
- **Why update before deploy:** a lockfile protects against *new* bad versions but not *known* holes, which are public and pile up (45 in four months). Small deliberate updates beat a big late jump.
- **How to update:** `npm update --before=<date two weeks ago>` resolves versions as of that date (a cool-down: hijacked releases are usually caught within days) and stays within the `package.json` ranges (no major upgrade). Then `npm audit`, review `git diff package.json package-lock.json`, run the tests, commit as `Chore: update frontend dependencies`. Commands in [cheatsheet.md](cheatsheet.md#npm-frontend).
- **Note:** an accidental `npm ci` with scripts on 2026-11-23 was checked afterwards: only those four packages' scripts ran, each just locating its prebuilt binary; lockfile unchanged. Deleting `node_modules` wouldn't undo a script that already ran, so the response is "check what ran", not "reinstall".

## 13. Logo: a text wordmark that links home, no image logo

**Branch:** `feature/frontend-design`

- **Decision:** "World View" in the header is styled text only (a wordmark, no icon: a CSS globe dot was tried and felt like too much), wrapped in a link to `/` (`routerLink`). No image or SVG logo for now.
- **Why text:** fits the text-first direction: sharp at any size, follows dark mode through the colour variables, and screen readers (and later the voice assistant) read it as "World View". System fonts mean no font licence either.
- **Why a link:** "click the logo to go home" is what people expect, and it gives the pointer cursor for a real reason. The text cursor isn't hidden with `user-select: none`, which would change the look without adding any behaviour.
- **Why no image logo:** a real logo needs designing first. Anything taken from the web (image searches, "free logo" sites) carries copyright risk, and a look similar to another brand carries trademark risk. A wordmark we make ourselves has neither. Easy to swap for an SVG later.
- **Note for hosting:** trademarks also cover names, and "World View" / "Worldview" are used by others. Low risk for a personal, non-commercial page. Check the USPTO trademark search before any monetising or branding.

## 14. Header: logo + source tabs, no "All" tab, a 🚧 tab for what's coming

**Branch:** `feature/frontend-design`

- **Decision:** the header is `World View  [NPR]  🚧`. Each news source is a tab and the active one is highlighted. There is no "All" tab: you always view one source. The logo goes to the default (first) source. The last tab is a 🚧 icon on its own: clicking it replaces the list with a short "more sources under construction" panel listing what's planned.
- **Why the logo stays:** the logo is the site's identity and the tabs filter news; home will later hold more than news (weather alerts, trending). Same pattern as most news readers.
- **Why tabs with only one source:** the header gets its final shape now, and adding a source later is just one more tab. Filtering by source (`?source=` on the API) comes with the second source (roadmap 7).
- **Why the 🚧 tab:** shows visitors (and recruiters) the project is actively maintained, with a concrete "what's next". A bare `+` was rejected: it usually means "add your own feed", which would feel like a broken promise. The emoji is a character from the visitor's own system font, not a shipped image, so there's no licence question; it renders slightly differently per OS. Icon-only means it needs an accessible name (`aria-label`) and a tooltip (`title`), since a screen reader would otherwise just say "construction sign".
- **Sources dropped:** Reddit and Spotify, because of their tightened API and content restrictions. Radio is a maybe. More public RSS feeds (e.g. BBC, PBS), weather alerts and trending topics stay planned.
- **Each tab has its own URL:** `/news/npr` and `/soon`; `/` and any unknown address (`**` catch-all) go to `/news/npr`. Visitors still just click tabs: the address bar updates by itself. Why: the browser's Back button works between tabs, links can be shared or bookmarked, and Angular's `routerLinkActive` highlights the active tab from the URL, so there's no "which tab is active" state to keep by hand. `/news/:source` is ready for more sources.
- **Story meta line:** the NPR source pill is removed once the tabs exist (the active tab already says the source; `sourceName` stays in the API). The date is plain grey text in a `<time>` element whose `datetime` attribute carries the raw `publishedAt`, so browsers and screen readers know it's a date. Date shown as `Dec 9, 2026 9:07 PM` (`date` pipe pattern `'MMM d, y h:mm a'`): no seconds. It's NPR's publish time, shown in the visitor's time zone. The voice assistant won't read this text: it gets `publishedAt` from the API and formats it for speech itself.
- **End of the list:** when there's nothing more to load (`hasNext` false) and stories are on screen, the list ends with *"You're all caught up on NPR."* The source name comes from the stories themselves (`stories()[0].sourceName`), so it works per tab without extra routing. Not "come back in 15 minutes": the poll timing is a backend detail and doesn't promise new stories. **When a second source exists,** add a second line pointing to the other tabs (e.g. *"Check out PBS for more news."*); not now, because the only other tab is 🚧 and that would lead nowhere. Getting new stories without a browser reload is the Refresh button's job (open buttons question).

## 15. CI with GitHub Actions: two workflows, tests only, locked down

**Branch:** `chore/ci-pipeline`

- **Decision:** two workflow files, `.github/workflows/backend.yml` and `frontend.yml`, each with one job, `backend-tests` and `frontend-tests`. They run on `pull_request` into `dev`/`main` **and** on `push` to `dev`/`main`, in parallel on separate runners. CI only **tests**; nothing is built for release or deployed (deploy only ever from `main`, decided in the CD chat). Both checks are **required** on `dev` and `main` (ruleset), so a red PR can't be merged and nothing is pushed directly.
- **Why two files:** backend (Java/Maven) and frontend (Node/Angular) share nothing, so each file reads on its own and gets its own check, badge and Actions tab. GitHub's built-in `paths:` filter works per workflow, not per job, so two files also allow "only test what changed" later without a third-party action.
- **Why no path filters yet:** both workflows run in parallel (~3 min, free), so skipping one saves minutes, not waiting time. A required check whose workflow is skipped by a filter stays "waiting" and blocks the merge. Filters come with CD, where "a frontend change doesn't redeploy the backend" is worth it.
- **Why test PRs into `dev` too, not only `main`:** feature branches are for experimenting; `dev` should always work. A break is caught on the PR that caused it, not five PRs later at `dev → main`.
- **Why unique job names:** a ruleset matches a required check by the **job name alone** (the PR page shows `backend / backend-tests`, but only `backend-tests` is matched). With both jobs called `test`, a required `test` could be satisfied by either workflow, so a red frontend could slip through behind a green backend. Job ids are therefore unique across all workflows (`chore/ci-job-names`). The workflow `name` (`backend`, `frontend`) is only a display label; badges use the file name.
- **Why the `push` trigger as well:** tests the branch as it really is after a merge (catches two PRs that pass alone but break together), and badges only read runs on the branch itself (PR runs belong to the PR's branch).
- **Postgres in CI:** a `postgres:16` **service container** inside the backend job (same tag as docker-compose), started before the steps and deleted with the runner. Only `contextLoads` and `RssEntryRepositoryTest` need it; Kafka isn't needed (mocks, listener off in the test profile); the frontend needs no database (faked `NewsService`, `HttpTestingController`).
- **Creating `rss_entry`:** the CI database starts empty, so the `./mvnw test` step sets `SPRING_JPA_HIBERNATE_DDL_AUTO=update` (OS env vars beat `application-test.yaml`). In CI `validate` can't check anything anyway: on an empty database the only source of the schema is the entity. Locally, `validate` keeps catching entity/table drift ([decision 7](#7-context-test-uses-a-test-profile-no-side-effects)). `update`, not `create`: the two tests start two Spring contexts, and `create` would drop and recreate the table for each. A schema.sql was rejected (a second copy of the schema). Flyway is the real answer for prod and is decided in the prep chat; if adopted, this override goes away.
- **Credentials:** fixed, obviously fake values written in `backend.yml` (not the local `.env` values), not GitHub secrets. The database lives for minutes, only inside the runner, and holds only test rows; random-per-run would add YAML (service containers start before steps) for no gain. Same as GitHub's own Postgres example. **A secret is something that grants access to something real**: GitHub secrets are kept for the prod DB password and deploy credentials (CD chat), so that list means "the things that matter".
- **Supply chain:** only GitHub's own actions (`actions/checkout`, `actions/setup-java`, `actions/setup-node`), each **pinned to a full commit SHA** with the version as a comment (tags can be moved, as in the March 2025 `tj-actions/changed-files` hijack); `permissions: contents: read`; `persist-credentials: false` on checkout; `pull_request`, never `pull_request_target`; `npm ci` and `./mvnw` only (`.npmrc`'s `ignore-scripts` applies in CI too); caching through the setup actions' built-in `cache:` option, no extra action. SHA updates are manual, on purpose ([decision 12](#12-npm-safety-exact-lockfile-no-install-scripts-freeze-until-deploy)).
- **Coverage:** the JaCoCo report is generated in CI (decision 8) but **not uploaded**: working solo, the same report is already local, and an upload adds an action to pin. No coverage gate (decision 8 unchanged). No live coverage badge either: Codecov/Coveralls mean a third-party service, action and token; a self-made badge needs write permission or a token. Instead the README states the test counts and coverage in one line, updated by hand with the test counts.
- **Badges:** one per workflow (backend, frontend) for `main`, at the top of the README, for visitors and recruiters. They show "no status" until the first run on `main`.

## 16. Production: AWS EC2 (IPv6 only) behind Cloudflare, frontend on S3 + CloudFront, Hybrid, ~$54/year

**Branch:** `chore/cost-review` (roadmap 9). Full plan, costs and setup notes in [deployment.md](deployment.md).

- **Decision:** the API runs on one **EC2 `t4g.micro`** (1 GB, ARM), with **Docker** running Spring Boot and Postgres side by side, an **8 GB gp3** disk, and **no public IPv4**: the server only has a (free) IPv6 address and sits behind **Cloudflare's proxy** at `api.worldviewfeed.com`. The Angular build lives in a private **S3** bucket behind **CloudFront** at `worldviewfeed.com`. Prod runs **Hybrid** (`direct` mode, no Kafka). Deploys are **pull-based**. Prod starts with an **empty** database. Budget raised from ~$20–30 to **~$54/year for AWS** plus the domain.
- **Why AWS over a cheaper host:** experience with AWS and a signal recruiters recognise. The skills carry over to any Linux server. Azure was checked: about the same price after its first free year, and IPv6-only servers are harder there.
- **Why `t4g.micro`:** Spring Boot + Postgres + Linux + Docker need ~500–750 MB. `t4g.nano` (0.5 GB, ~$37/yr) would run out of memory. ARM is fine: Java, Postgres and Docker all ship ARM images.
- **Why Docker on EC2:** the same setup as local, redeploy = pull a new image, rebuild = new machine + compose file. EC2 is a virtual machine, not a container: Docker runs *on* it.
- **Why Postgres on the same machine, not RDS:** RDS would add ~$140–170/yr for a database that grows ~70 MB a year. Moving to RDS later only means a dump/restore and a new `SPRING_DATASOURCE_URL`. **Dropping Postgres** (asked in the prep chat) saves nothing: it costs $0 on the same machine, and Spring Boot alone doesn't fit a 0.5 GB `t4g.nano`. Stories kept only in memory would vanish on every deploy or restart; a "last 24 hours only" view is the retention rule (deployment.md, *Later*) on top of Postgres.
- **Backups:** a nightly `pg_dump` to a **new private S3 bucket** (never the public website bucket), deleted after 30 days by a lifecycle rule, written by the server through an IAM role (no keys on the server). Cents a year. No EBS snapshots (they cost extra).
- **Why 8 GB:** the smallest allowed (the disk can't be smaller than the Linux image), ~$8/yr. Two automatic clean-ups keep it from filling up: a Docker log size cap and `docker image prune` on every deploy. The stories are never deleted.
- **Why IPv6 only:** AWS charges ~$44/yr for a public IPv4 address (since Feb 2024); IPv6 is free. Cloudflare's proxy (orange cloud) accepts visitors on IPv4 and IPv6 and talks to the server over IPv6. Others run this setup (Prisma, Classmethod, personal blogs). Every address the server must reach has IPv6, checked with `dig AAAA` on 2026-12-14: Docker Hub (`registry-1.docker.io`, `auth.docker.io`, `production.cloudflare.docker.com`), `cdn.amazonlinux.com`, S3 (`s3.dualstack.us-east-1.amazonaws.com`), `feeds.npr.org`. **Fallback** if something unexpected only speaks IPv4: attach an Elastic IP to the same server (+$44/yr).
- **Why pull-based deploys:** GitHub's hosted runners have no IPv6, so they can't reach the server. Instead GitHub Actions builds the image and pushes it to **Docker Hub** (not `ghcr.io`, which has no IPv6), and a timer on the server pulls a new image, restarts and prunes. Plain Docker commands, no extra tool (Watchtower, the well-known tool for this, was archived in Dec 2025). Bonus: no SSH port open to GitHub and no SSH keys in GitHub secrets. Catch: a backend deploy goes live within ~15 minutes, not instantly.
- **Why S3 + CloudFront for the frontend:** it's AWS (the reason AWS was chosen) and $0 (CloudFront's always-free allowance / free flat-rate plan; S3 for a few MB is cents). The bucket is private; only CloudFront reads it. A free AWS certificate gives HTTPS, and a CloudFront error rule answers unknown paths with `index.html` (the fallback from [decision 14](#14-header-logo--source-tabs-no-all-tab-a--tab-for-whats-coming)). It's deployed straight from GitHub Actions (build → upload to S3 → clear CloudFront's cache, live in ~1 minute) with **OIDC** (no stored AWS keys). S3 and CloudFront accept IPv4, so the runner's missing IPv6 doesn't matter here. Cloudflare Pages was the simpler alternative; S3 behind Cloudflare alone was rejected (S3 websites can't do HTTPS, so the last leg would be plain HTTP).
- **Cloudflare vs CloudFront:** two companies doing a similar job. Cloudflare stays the **DNS** for both names; only `api.worldviewfeed.com` is proxied (orange cloud). `worldviewfeed.com` points at CloudFront with the proxy off (grey cloud), so there's only one CDN in front of each.
- **CORS:** page and API are on different origins, the case [decision 10](#10-frontend-reaches-the-api-through-cors-not-a-dev-proxy) planned for: prod sets `world-view.cors.allowed-origins=https://worldviewfeed.com`. No code change. The prod `apiBaseUrl` becomes `https://api.worldviewfeed.com` (it's `''` today, which assumed same origin).
- **HTTPS for the API:** Cloudflare **Full (strict)**: visitor → Cloudflare and Cloudflare → EC2 are both encrypted and verified, using a free **Cloudflare Origin Certificate** that Spring Boot serves itself (no extra nginx container on a 1 GB machine). *Flexible* was rejected: a padlock in the browser while the second leg is plain HTTP. The EC2 security group only accepts Cloudflare's IP ranges.
- **Why Hybrid:** Kafka needs 2–4 GB, which would double or triple the bill (~$100–200/yr) only to *pass* stories along; they live in Postgres either way. Kafka stays on the dev machine, for learning, and never touches AWS. The `direct` switch is built in the prep chat, with tests for **both** paths ([decision 19](#19-kafkadirect-switch-world-viewmessagingmode-default-direct), replacing [decision 6](#6-kafkadirect-switch-deliberately-not-built-yet)).
- **Why a Savings Plan, not on-demand or Spot:** a 1-year EC2 Instance Savings Plan (no upfront, `t4g`, ~$0.0053/h) cuts the machine from ~$74 to ~$46/yr. It's bought **after the first month** on-demand (~$7), once everything works. The catch: the year is paid even if the server stops. Spot (~$20–30/yr) was rejected: AWS can take the machine back with 2 minutes' notice, a wrong setting can delete the disk with the database on it, and Savings Plans don't apply to Spot. Lightsail (1 GB IPv6-only, $60/yr) was close, but has no IAM roles and isn't EC2. The `t4g.small` free trial ends 2026-12-31: too late to matter.
- **Why the prod database starts empty:** local stays local. Prod only ever holds what the deployed app fetched itself (NPR gives the latest ~10–15 at first). No dump/restore of dev data.
- **Cost guard:** one free **AWS Budget** that emails at **$10/month** (expected ~$4.50). It's a smoke detector for mistakes (a forgotten server, an unattached Elastic IP, a wizard-created NAT gateway at ~$32/month, leaked keys used for crypto mining), not a way to lower the normal bill. Plain budgets with email alerts are free; only "action" budgets beyond two cost money.
- **Prices** are from AWS pages and third-party calculators (us-east-1, 2026-12) and are checked again in the console of the chosen region before buying.

## 17. Pre-deploy dependency update: two-week cool-down on both sides, no major jumps

**Branch:** `chore/dependency-update` (prep, 2026-12-20). Carries out the "update before deploy" from [decision 12](#12-npm-safety-exact-lockfile-no-install-scripts-freeze-until-deploy).

- **Decision:** update once, on purpose, before the first deploy. Rules for **both** npm and Maven: only versions released **at least two weeks ago** (cool-down), and **no major (or Spring Boot minor) jumps**: patch/minor updates within the current line only. Each side is committed on its own. Accepted leftovers are written down here instead of forced away.
- **Frontend:** `npm update --before=2026-12-05` (lockfile untouched since `ng new` on 2026-07-14). 139 packages changed (Angular 21.2.18 → 21.2.27, Vitest → 4.1.12, Vite → 7.3.8); only `package-lock.json` changed. `npm audit`: **44 → 16** (5 critical → 0, 16 high → 1). `npm audit signatures`: 469 packages verified (166 also carry attestations, an optional "built by this repo's CI" proof). 13 tests pass, `ng build` succeeds.
- **Accepted (frontend):** the 16 left are all inside `@angular/cli` and `@angular/build` (the `ng` tools on the dev machine; the one high is `tar`, used by the CLI when downloading packages for `ng add`/`ng update`). Nothing ships to the browser. Their fix is Angular 22 (a major jump), out of scope. Revisit with a deliberate Angular 22 upgrade after deploy.
- **Backend** (versions looked up and dated on Maven Central by hand): Spring Boot parent **4.1.0 → 4.1.3** (2026-11-19; 4.1.4 was too new, 4.2.x is a minor jump), jsoup **1.23.2 → 1.24.1**, JaCoCo **0.8.15 → 0.8.16**. The parent also moves everything it manages (Spring, Hibernate, Kafka client, Postgres driver, JUnit, Mockito). 41 tests pass; a real run (NPR → Kafka → Postgres) saved new stories.
- **Held back:** Rome stays on **2.1.0**. 2.1.1 and 2.1.2 were both published on 2026-12-14, after no release since March 2023: probably innocent, but exactly what the cool-down is for. Revisit after deploy.
- **`.nvmrc`:** `frontend/.nvmrc` holds the Node major (`26`), and CI's `setup-node` reads it (`node-version-file: frontend/.nvmrc`), so the version lives in one file. Next to `package.json` because only the frontend uses Node; nvm also finds it from inside `frontend/`. npm's version stays in `package.json` (`packageManager`), Java's in `pom.xml`, Maven's in the wrapper properties: one file per tool.

## 18. Project cleanup: backend in `backend/`, package `com.worldviewfeed`, domain `worldviewfeed.com`

**Branch:** `chore/project-cleanup` (prep, 2026-12-20), done before `feature/direct-messaging` so new classes start in their final place.

- **Decision:** move the Maven project from `backend/world-view/` up to `backend/`, rename the Java package `net.thinhpham.world_view` → `com.worldviewfeed` (Maven `groupId` `com.worldviewfeed`, `artifactId` `worldviewfeed`), and correct the domain in the docs from `world-view.com` to **`worldviewfeed.com`**.
- **Why the folder:** `backend/world-view/` was the Spring Initializr zip unpacked inside `backend/`, so the name appeared three times (`world-view/backend/world-view/.../world_view`). Only one Maven project lives in `backend/`, so the extra level added nothing.
- **Why the package:** a Java package starts with a domain you own, reversed (`facebook.com` → `com.facebook`). `net.thinhpham` came from the Initializr's "Group" field in the first commit and was never chosen on purpose. Nothing checks it (only publishing to Maven Central would), so this is about honesty and readability, not a bug. No extra `world_view` segment: the domain *is* the app, so `com.worldviewfeed.service`, not `com.worldviewfeed.world_view.service`.
- **Why the domain fix:** decision 16 and deployment.md said `world-view.com`, but the domain actually owned (on Cloudflare nameservers) is `worldviewfeed.com`; `world-view.com` is parked at a domain marketplace (Afternic), checked with `dig NS` on 2026-12-20. Decision 16 and deployment.md now say `worldviewfeed.com` / `api.worldviewfeed.com`.
- **How:** `git mv` for every move (history stays attached, `git log --follow`), one `sed` for the package text, checked by comparing the whole diff with the package name swapped (only the three path fixes differed).
- **Unchanged on purpose:** the GitHub repo name (`world-view`), `WorldViewApplication`, `spring.application.name: world-view`, the `world-view.*` settings prefix, and the Kafka consumer group `world-view-consumer-group` (a new group id would make Kafka replay every old message). These are the *app's* name, not the domain.
- **Consequence:** run commands from `backend/` (scripts read `../.env`), CI's `working-directory` is `backend`, the jar is `target/worldviewfeed-0.0.1-SNAPSHOT.jar`. The two Kafka JSON settings in `application.yaml` (`spring.json.value.default.type`, `spring.json.trusted.packages`) follow the package. 41 tests pass after the move. If VS Code shows stale errors after a move like this: "Java: Clean Java Language Server Workspace".

## 19. Kafka/direct switch: `world-view.messaging.mode`, default `direct`

**Branch:** `feature/direct-messaging` (prep, 2026-12-22). Replaces [decision 6](#6-kafkadirect-switch-deliberately-not-built-yet); needed because production is Hybrid ([decision 16](#16-production-aws-ec2-ipv6-only-behind-cloudflare-frontend-on-s3--cloudfront-hybrid-54year)).

- **Decision:** one setting, `world-view.messaging.mode`, with two values: `kafka` (scheduler → `RssEntryProducer` → Kafka → `RssEntryConsumer` → save) and `direct` (scheduler → `DirectRssEntryPublisher` → save). Same code everywhere else; the setting decides which beans Spring creates.
- **How:**
  - `RssEntryPublisher` (interface, `publish(RssEntryDto)`) is what the scheduler depends on. `RssEntryProducer` (renamed `send` → `publish`) and `DirectRssEntryPublisher` implement it.
  - The "skip if incomplete or duplicate, else save" logic moved from the consumer into `RssEntryService.saveIfNew(dto)`. The consumer and the direct publisher both just call it, so the rule lives in one place and both paths save the same way.
  - `@ConditionalOnProperty` on three classes: producer and consumer need `kafka`; the direct publisher needs `direct` with `matchIfMissing = true`.
- **Why default `direct`:** if the setting is missing, the app takes the path that needs nothing extra, instead of reaching for a broker that isn't there. A **misspelled** value (`kafak`) matches no publisher, so the app refuses to start (the scheduler needs an `RssEntryPublisher`): a mistake fails loudly instead of quietly picking a path.
- **Why `application.yaml` says `kafka`:** that file is the local setup (localhost database, localhost Kafka, dev CORS origin), and Kafka runs locally for learning. Writing it out makes the mode visible. Because it's set there, the default only applies when *no* file sets it, so **production gets `direct` from the prod profile** (`chore/prod-config`), not from the default.
- **Kafka auto-configuration in `direct` mode:** Spring Boot still creates its idle Kafka helper beans (`KafkaTemplate`, factories, `KafkaAdmin`), but nothing connects: a connection only happens when something sends (the producer, absent), listens (the consumer, absent) or declares a topic for `KafkaAdmin` (there are none). Checked with a real run with Kafka **stopped**: no Kafka log line at all, not even `Kafka version`. Production will also switch Kafka auto-configuration **off** in the prod profile (`spring.autoconfigure.exclude`), so not even the idle beans exist there; see [deployment.md](deployment.md#refactor-plan-for-direct-mode-prep-chat). Not chosen: turning auto-configuration on/off by the setting's value in code (no clean Spring Boot way; the workarounds cost more clarity than they save).
- **Names kept:** `RssEntryProducer` and `RssEntryConsumer` keep their names (they are the Kafka producer and consumer); the scheduler's log now says `Published N entries` instead of `Sent N entries to Kafka`, true in both modes.
- **Tests (41 → 48):** `RssEntryServiceTest` (4) took over the consumer's 4 logic tests; `RssEntryConsumerTest` is now 1 (passes the entry to `saveIfNew`); `DirectRssEntryPublisherTest` (1, same shape); the scheduler and producer tests mock/rename to the interface. Both paths are tested at the Spring level: `WorldViewApplicationTests` (kafka, from `application.yaml`) checks the publisher is the producer and the consumer exists; `WorldViewApplicationDirectModeTests` (`@SpringBootTest(properties = "world-view.messaging.mode=direct")`) checks the publisher is the direct one and **no** producer or consumer bean exists. Each was broken on purpose and failed as expected. The "setting missing → `direct`" case has no automated test (`application.yaml` always sets it); it is the same mechanism as `SchedulingConfig`'s `matchIfMissing`.
- **Real runs:** `kafka`: 10 entries published, consumed on the Kafka thread, saved. `direct` with Kafka stopped (`WORLDVIEW_MESSAGING_MODE=direct ./run_backend.sh`): 10 entries handled on `[scheduling-1]` (`already exists`), no Kafka activity.
