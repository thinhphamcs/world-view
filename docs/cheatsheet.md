# Developer cheatsheet

Commands used while building world-view, with a short note on why. Unless noted, run them from the repo root. Credentials come from the containers' own environment (`.env`), so nothing secret appears here.

## Git

### Daily workflow

```bash
git switch dev                  # go to dev
git pull                        # fetch + merge origin/dev into the CURRENT branch
git switch -c feature/my-thing  # start a new branch from the fresh dev
git branch --show-current       # which branch am I on?
```

Uncommitted changes don't belong to any branch yet: they move with you on `git switch`. Handy when you started work on `dev` by accident: `git switch -c feature/my-thing` takes the changes along, and `dev` stays clean.

### fetch vs pull

- `git fetch` downloads new commits into `origin/*` (e.g. `origin/dev`) but **does not touch** your local branches or files. Use it to look before merging.
- `git pull` = `git fetch` + merge into the **current** branch. On a feature branch, `git pull` pulls that branch's remote, **not** `dev`.

```bash
git fetch --prune                   # download new commits; --prune drops origin/* copies of branches deleted on GitHub
git status                          # "behind 'origin/dev' by N commits"
git log --oneline dev..origin/dev   # which commits are new ("on origin/dev but not on my dev")
git diff --stat dev..origin/dev     # which files they change, and how many lines
```

What `git status` tells you after a fetch:

| Message | Meaning | Do |
|---|---|---|
| `behind 'origin/dev' by N commits, and can be fast-forwarded` | GitHub has N commits you don't; you have none of your own | `git pull` is safe, no conflicts possible |
| `ahead of 'origin/dev' by N commits` | you have N commits not pushed yet | `git push` |
| `have diverged` | both sides have commits the other doesn't | stop and look (`git log`) before pulling |
| `up to date` | nothing to do | |

### After a PR is merged on GitHub

The merge happened on GitHub, so your local `dev` doesn't have it yet.

```bash
git fetch --prune
git switch dev
git status                          # expect "behind ... can be fast-forwarded"
git log --oneline dev..origin/dev   # your commits + "Merge pull request #N"
git pull
git branch -d feature/my-thing      # delete the local branch
git switch -c chore/next-thing      # start the next one from the fresh dev
```

- If `git switch` refuses ("your local changes would be overwritten"), put them aside first: `git stash` → do the flow → `git stash pop` on the new branch. `git stash list` shows what's stashed.
- `git branch -d` (lowercase) is safe: it **refuses** if the branch has unmerged commits. `-D` (uppercase) forces the delete. Avoid it unless you're sure.
- Also click **"Delete branch"** on the merged PR on GitHub; the next `git fetch --prune` then removes its `origin/` copy too.

### Moving and renaming files

```bash
git mv old/path new/path                       # move/rename and tell git it's the same file
git log --follow -- new/path                   # history including before the move
grep -rl "old\.name" src                       # list files containing a text (look first)
grep -rl "old\.name" src | xargs sed -i '' 's/old\.name/new.name/g'   # replace it in all of them
```

- `git mv` keeps each file's history attached; dragging files in Finder makes git see "deleted + new file" until it guesses otherwise.
- `git mv` won't create missing parent folders: `mkdir -p` them first. `rmdir` removes only **empty** folders (safe for cleanup).
- `sed -i ''`: edit in place, no backup. The `''` is required on macOS. In the pattern, `\.` is a literal dot (`.` alone means "any character").
- After moving Java folders, if VS Code shows red errors while `./mvnw test` is green: Command Palette → "Java: Clean Java Language Server Workspace".

### Small commits, named files

Never `git add .` or `git add -A`: they sweep in files you didn't mean to commit. Stage by name, check, then commit. One concern per commit.

```bash
git status
git add path/to/File.java path/to/FileTest.java
git diff --staged --stat            # only the files you meant?
git diff --staged                   # the actual lines
git commit -m "Feature: short summary" -m "- optional detail lines"
git log --oneline -5
git push -u origin feature/my-thing # first push of a new branch
```

Checking before you commit. Any of these is fine; what matters is looking:

| Command | Shows |
|---|---|
| `git status` | **which** files are staged ("Changes to be committed") and which aren't |
| `git diff --staged --stat` | staged files **plus how many lines** each one changes. A surprise number = wrong file or editor reformatting |
| `git diff --staged` | the actual staged **lines** |

- `git diff <file>`: what changed in a file and isn't staged yet (red `-` = old lines). Handy to recover what a file looked like before your edits.
- `git add -p <file>`: stage only *parts* of a file, hunk by hunk. Useful when one file contains two concerns.

Commit prefixes used in this repo: `Feature:`, `Fix:`, `Chore:`.

## Docker

```bash
docker compose up -d                # start Postgres + Kafka in the background
docker compose up -d postgres       # start only Postgres (enough for direct mode and the tests)
docker compose stop kafka           # stop only Kafka, keep Postgres running
docker compose ps                   # what's running
docker compose logs -f kafka        # follow a container's logs (Ctrl+C to stop)
docker compose stop                 # stop containers, keep data
docker compose down                 # remove containers, keep data (volumes)
```

> ⚠️ `docker compose down -v` also deletes the **volumes**, i.e. all Postgres data and Kafka messages.

`docker compose exec <service> <command>` runs a command **inside** a running container. `<service>` is the name from `docker-compose.yml` (`postgres`, `kafka`).

**Docker Desktop alternative:** Containers → expand `world-view` → click a container name → **Exec** tab gives a shell inside it (then skip the `docker compose exec <service>` part of the commands below). **Logs** and **Files** tabs sit next to it.

## Postgres

Open an interactive `psql` session:

```bash
docker compose exec postgres sh -c 'psql -U "$POSTGRES_USER" -d "$POSTGRES_DB"'
```

The single quotes make the container's shell fill in `$POSTGRES_USER` / `$POSTGRES_DB`. Inside `psql`:

| Command | Does |
|---|---|
| `\dt` | list tables |
| `\d rss_entry` | describe a table (columns, types, nullable, indexes) |
| `SELECT ... ;` | run SQL. Don't forget the `;` or psql waits for more |
| `\q` | quit |

Useful queries:

```sql
SELECT count(*) FROM rss_entry;

SELECT id, left(title, 50) AS title, left(summary, 60) AS summary
FROM rss_entry ORDER BY published_at DESC LIMIT 5;
```

One-off command without the interactive session: add `-c "..."`:

```bash
docker compose exec postgres sh -c 'psql -U "$POSTGRES_USER" -d "$POSTGRES_DB" -c "\d rss_entry"'
```

Wipe the dev table. Drop Flyway's history and the sequence **too**, so the next start runs V1 again on an empty database. Dropping only `rss_entry` leaves Flyway thinking "already at V1": it won't recreate the table and `validate` stops the app.

```bash
docker compose exec postgres sh -c 'psql -U "$POSTGRES_USER" -d "$POSTGRES_DB" -c "DROP TABLE rss_entry, flyway_schema_history; DROP SEQUENCE rss_entry_seq;"'
```

Notes:
- Gaps in `id` are normal: the sequence uses `allocationSize = 50`, so each app start reserves a new block of ids.
- `TEXT` in Postgres has no length limit and costs the same as `VARCHAR`.

### Flyway (schema migrations)

What has Flyway done to this database? (dev database: one `BASELINE` row for version 1)

```bash
docker compose exec postgres sh -c 'psql -U "$POSTGRES_USER" -d "$POSTGRES_DB" -c "SELECT installed_rank, version, description, type, success FROM flyway_schema_history;"'
```

The real shape of a table as SQL (no rows, changes nothing), e.g. to write a migration that matches it. Run from the repo root; `-T` keeps the output clean for the file:

```bash
docker compose exec -T postgres sh -c 'pg_dump -U "$POSTGRES_USER" -d "$POSTGRES_DB" --schema-only -t "rss_entry*"' > backend/target/schema.sql
```

In the output only `CREATE TABLE`, `CREATE SEQUENCE` and the `ADD CONSTRAINT` lines matter; `SET …`, `\restrict`, `OWNER TO` are pg_dump housekeeping.

- **Change the schema:** change the entity **and** add `backend/src/main/resources/db/migration/V<next>__<what>.sql` (capital `V`, **two** underscores). Never edit a file that has already run on prod ([decision 20](decisions.md#20-schema-by-flyway-hibernate-only-validates)).
- **Existing database without Flyway history** (`Found non-empty schema(s) … but no schema history table`): one run with `SPRING_FLYWAY_BASELINE_ON_MIGRATE=true ./run_backend.sh` records "already at V1". Once only, never in a YAML, never in prod.
- In the log on every start: `Current version of schema "public": N` and `Schema "public" is up to date` (or `Migrating schema "public" to version N` when a new file runs).

## Kafka

Kafka's CLI tools live in `/opt/kafka/bin/` inside the container.

```bash
# list topics
docker compose exec kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server localhost:9092 --list

# consumer group: committed offsets and lag ("how far has the app read?")
docker compose exec kafka /opt/kafka/bin/kafka-consumer-groups.sh --bootstrap-server localhost:9092 --describe --group world-view-consumer-group

# read messages: the last 2 in the topic
docker compose exec kafka /opt/kafka/bin/kafka-console-consumer.sh --bootstrap-server localhost:9092 --topic rss-entries --from-beginning --timeout-ms 5000 | tail -n 2
```

- The console consumer uses its own temporary group, so it **doesn't move** the app's offsets.
- It ends with `Processed a total of N messages` and a `TimeoutException`. Both are normal (`--timeout-ms` = stop after 5 s of silence).
- **Offsets:** the app's consumer group remembers how far it has read. On restart it continues after that point, so old messages are not re-read unless the group id changes or offsets are reset.

## Maven (backend)

Run from `backend`. Always `./mvnw` (project-pinned, checksum-verified), never a global `mvn`.

```bash
./mvnw test                               # all tests
./mvnw test -Dtest=RssEntryMapperTest     # one test class
./mvnw test -Dtest='RssEntryDtoTest,RssPollingSchedulerTest'  # several
./mvnw clean test                         # wipe target/ first, then compile + test
./mvnw clean test-compile                 # just check that everything compiles
./run_test.sh -Dtest=RssEntryRepositoryTest   # one class that needs Postgres + .env
```

- `-Dtest` only filters which tests **run**. Maven still **compiles every** test file, so one broken test file blocks all of them.
- Use `clean` when a result looks suspiciously good (e.g. "Nothing to compile" right after changing a constructor): VS Code compiles in the background and its class files can make Maven skip compiling.
- **Updating on purpose:** look each version up on [central.sonatype.com](https://central.sonatype.com) with its date (or the plain folder listing, the same server `./mvnw` downloads from: `https://repo.maven.apache.org/maven2/<group with / instead of .>/<artifact>/`, the date is next to each version); take the newest released **at least two weeks ago**, within the same line (Spring Boot: stay on the current 4.1.x). Change `pom.xml`, then `./mvnw clean` + `./run_test.sh`, then start the app once (Kafka path). Changing the Spring Boot parent also moves Spring, Hibernate, Kafka client, Postgres driver, JUnit, Mockito ([decision 17](decisions.md#17-pre-deploy-dependency-update-two-week-cool-down-on-both-sides-no-major-jumps)).
- `WorldViewApplicationTests` starts the real app with the `test` profile: needs Postgres up (and `.env`, so use `./run_test.sh`), no Kafka. Same for `WorldViewApplicationDirectModeTests` and `WorldViewApplicationProdProfileTests` (`prod` + `test` profiles).
- **Run the backend in direct mode** (no Kafka needed, as in production) without editing `application.yaml`: `WORLDVIEW_MESSAGING_MODE=direct ./run_backend.sh`. A variable in front of a command applies to that one run only. Name rule: `.` → `_`, drop `-`, uppercase ([configuration.md](configuration.md)). To keep the log for Claude to read: add `2>&1 | tee target/run.log`.
- **Run the backend with the prod profile** (all prod settings: direct, no Kafka beans, quiet SQL, prod CORS; still the local database): `SPRING_PROFILES_ACTIVE=prod ./run_backend.sh`. Kafka can be stopped (`docker compose stop kafka`, back with `docker compose start kafka`). Check the log for `The following 1 profile is active: "prod"`. The dev frontend gets CORS errors while it runs like this ([decision 21](decisions.md#21-prod-profile-application-prodyaml-turned-on-by-spring_profiles_activeprod)).
- **VS Code rename:** right-click a name → **Rename Symbol** (or fn+F2) renames it *and every caller*. Typing over the name only changes that one spot. Test method names aren't callers, so rename those by hand.
- Reading a test log: the thread name in `[...]` tells you who logged. `[main]` = the test itself (e.g. unit tests calling `checkForNewEntries()` with mocks); `[scheduling-1]` = the real `@Scheduled` scheduler. Background threads can log **after** a test finishes, so their lines show up in the terminal but not in `target/surefire-reports/`.

```bash
./run_test.sh 2>&1 | grep -E 'profile is active|scheduling-1'   # check the context test stays quiet
```

## npm (frontend)

Run from `frontend/`. Install scripts are off (`frontend/.npmrc`: `ignore-scripts=true`), see [decision 12](decisions.md#12-npm-safety-exact-lockfile-no-install-scripts-freeze-until-deploy).

```bash
npm ci                         # install exactly what package-lock.json says (use this, not npm install)
npm ci --ignore-scripts        # same, if .npmrc is missing: no install-time code runs
npm audit signatures           # packages signed by the registry? (detects tampering); "attestations" = optional extra proof of which CI built it
npm audit                      # installed versions vs known security advisories
npm test -- --watch=false      # run Vitest once (without the flag it watches; q or Ctrl+C to stop)
npm start                      # dev server on http://localhost:4200, rebuilds on every save
npx ng build                   # one-off production build into dist/ (checks everything compiles)
grep -rl "api.worldviewfeed.com" dist/   # after a build: which file has the prod API URL (expect one main-*.js)
npx prettier --write src       # format all files under src/ (2 → 4 spaces, quotes, blank lines)
npx prettier --check src       # only report unformatted files, change nothing
```

- `npx` runs a tool from this project's `node_modules` (the locked version), not a global install.

- **Don't** run `npm audit fix` or a bare `npm update`: both grab the newest versions, which is when hijacked releases are live.
- **Updating on purpose** (before deploying): `npm update --before=YYYY-MM-DD` (a date two weeks ago) → `npm audit` → `git diff package.json package-lock.json` → run tests + `npx ng build` → commit on its own. Fixes offered only via `--force` / a new major (e.g. Angular 22) are out of scope: note them in decisions instead ([decision 17](decisions.md#17-pre-deploy-dependency-update-two-week-cool-down-on-both-sides-no-major-jumps)).
- `npm test -- …`: the `--` passes the flags through npm to `ng test`.
- If a build fails with an esbuild error: `npm rebuild esbuild` (runs that one package's script only).

## GitHub Actions (CI)

Workflows live in `.github/workflows/` ([decision 15](decisions.md#15-ci-with-github-actions-two-workflows-tests-only-locked-down)). Results: the PR's checks, or the repo's **Actions** tab.

```bash
git ls-remote --tags https://github.com/actions/checkout   # every tag of an action with its commit SHA (read-only)
node --version                                             # local Node version (CI reads its major from frontend/.nvmrc)
```

- **Pinning an action:** take the highest full `vX.Y.Z` tag (not `v7`: that one moves). If the tag also has a line ending in `^{}`, use that SHA (the commit; the other is the tag object). Write `uses: actions/<name>@<40-char SHA> # vX.Y.Z`, no quotes.
- **Verify the SHA** a second way: `https://github.com/actions/<name>/commit/vX.Y.Z` opens that tag's commit; the full SHA is in the address bar. Both must match. Take SHAs from the official repo's tags only: GitHub shows fork commits under the original repo's URL too.
- **Check the owner:** `actions/` (GitHub's org, with an s). `action/…` is someone else's account (typosquatting).
- **Compare two files** in VS Code: right-click the first → *Select for Compare*, right-click the second → *Compare with Selected*. Catches copy-paste leftovers.
- **Workflow keys are strict:** an unknown key (`permission`, `use`) makes the whole file invalid; YAML itself won't complain. Most of them are plural: `permissions`, `jobs`, `steps`, `services`, `uses`, `ports`.
- A run needs a trigger: pushing a feature branch alone runs nothing; opening a PR into `dev`/`main` does.

## Calling the API

With the backend running (`./run_backend.sh`):

```bash
curl "http://localhost:8080/api/news"                    # page 0, 20 stories, newest first
curl "http://localhost:8080/api/news?page=1&limit=5"     # second page of 5
curl -i "http://localhost:8080/api/news?limit=30"        # -i shows the status line: 400 (max is 25)
```

**CORS check** (what a browser on that origin would get; `-D file` saves the response headers, `-o /dev/null` drops the body):

```bash
curl -s -o /dev/null -D target/cors.txt -H "Origin: https://worldviewfeed.com" "http://localhost:8080/api/news?limit=1"
cat target/cors.txt    # allowed: 200 + Access-Control-Allow-Origin; not allowed: 403, no such header
```

- Quote the URL: an unquoted `&` makes the shell run the command in the background.
- Pretty-print the JSON with `| python3 -m json.tool` (no extra install needed).
- Rules and reasons: [decision 9](decisions.md#9-rest-api-get-apinews-own-response-records-limit-max-25).

## Coverage report (JaCoCo)

Every `./mvnw test` / `./run_test.sh` also writes a report (JaCoCo's `report` goal is bound to the `test` phase). No report if a test fails: Maven stops first.

```bash
open target/site/jacoco/index.html        # macOS: open in the browser
```

| Colour | Meaning |
|---|---|
| green | the line ran during some test |
| yellow | only some branches of an `if` ran (hover the diamond for "1 of 2 branches missed") |
| red | never ran: no test reaches it |

- Use **red to find gaps**. Green only means the line *ran*, not that a test *checked* its result (`contextLoads` turns every constructor green without asserting anything).
- Expected red, leave it: `WorldViewApplication.main()`, `SchedulingConfig` (off in the test profile).
- `target/` is git-ignored, so the report is never committed.

## Reading test failures

Failure details only appear when a test **fails**: look for `[ERROR] Failures:` in the `Results:` section near the bottom (or `target/surefire-reports/<TestClass>.txt`). A green run prints just `Tests run: N, Failures: 0`.

`expected: <A> but was: <B>`: **A** is what the test asserted, **B** is what the code returned. In `assertEquals(expected, actual)` the expected value always comes first.

Mockito, strict stubs (`MockitoExtension` default): a `when(...)` / `doThrow(...)` that the code never uses fails the test with `UnnecessaryStubbingException`. Usually a copy-paste leftover, or the test is wrong about the code path.
