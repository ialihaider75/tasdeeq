# CLAUDE.md — Tasdeeq

Tasdeeq is an open-source, self-hosted phone-number verification service for Pakistani startups.
Its main method is **reverse OTP**: the end user *sends* a code (by SMS to an Android gateway phone,
or by WhatsApp to a business number), and the carrier- or Meta-stamped sender number proves ownership.
A paid outbound SMS OTP exists only as a fallback.

**The full specification is `docs/SPEC.md`. Read it before starting any milestone.** If this file and
the spec disagree, the spec wins; flag the conflict instead of guessing.

## Repository layout

```
tasdeeq/
├── CLAUDE.md
├── docs/
│   ├── SPEC.md              # software specification (source of truth)
│   ├── runbook.md
│   └── adr/                 # one ADR per significant decision
├── openapi.yaml             # API contract; implementation must match it
├── pom.xml                  # Maven parent for the Java modules
├── tasdeeq-server/          # Spring Boot service (Maven)
├── tasdeeq-sim/             # CLI that simulates a gateway device (Maven)
├── tasdeeq-client/          # plain Java 17 client source → Maven Central
├── tasdeeq-spring-boot-starter/ # auto-configuration source → Maven Central
├── tasdeeq-gateway-android/ # Kotlin Android app (Gradle, own wrapper — NOT a Maven module)
├── tasdeeq-web-widget/      # browser widget, plain TypeScript (npm)
├── examples/spring-boot-integration/  # sample startup backend using the starter
├── docker-compose.yml       # server, postgres, redis, caddy
└── .github/workflows/       # path-filtered: a server change doesn't rebuild the APK
```

Open the repo root in IntelliJ for the Java modules; open `tasdeeq-gateway-android/` on its own in
Android Studio.

Folders hold **source only**. Never commit jars, APKs, images or other build outputs; the release
workflow builds and publishes them.

## Publishing

- Maven group `com.intellermatrix` (already verified on Maven Central). Published artifacts:
  `tasdeeq-client` and `tasdeeq-spring-boot-starter` only. `tasdeeq-server` and `tasdeeq-sim` are
  not published (`maven.deploy.skip` / no publishing plugin).
- One version for everything, released together from one git tag `vX.Y.Z`: Maven Central (signed,
  sources + Javadoc jars), jars + SHA-256 checksums attached to the GitHub Release, server image to
  GHCR, APK to the GitHub Release, widget to npm.
- Client libraries keep backward compatibility within a major version.
## Tech stack (do not substitute without an ADR)

- Server: Java 21, Spring Boot 3.x, Spring Modulith, Spring Security, Web MVC, Spring Data JPA (Hibernate),
  PostgreSQL 16 + Flyway, Redis 7, libphonenumber, springdoc-openapi, Maven wrapper.
- Client libraries: **Java 17 baseline** (`maven.compiler.release=17`) so integrators on 17 can use them.
  `tasdeeq-client` has no Spring dependency (JDK `HttpClient` + Jackson); the starter adds
  `spring-boot-autoconfigure` and `tasdeeq.client.*` properties. Test with WireMock.
- Tests: JUnit 5, Mockito, AssertJ, Testcontainers, Cucumber, ArchUnit / Modulith verification.
- Optional events: spring-kafka, auto-configured only when `tasdeeq.events.kafka.*` is set.
- Admin page: Thymeleaf inside `tasdeeq-server`. Web widget: plain TypeScript, no framework, < 15 KB gz.
- Android: Kotlin, minSdk 26, Hilt, WorkManager, Room, DataStore, EncryptedSharedPreferences, OkHttp.
## Commands

```bash
./mvnw test                          # unit tests only (*Test), no Docker needed
./mvnw verify                        # unit + integration tests (*IT, Testcontainers needs Docker)
./mvnw -pl tasdeeq-server verify -Dit.test=VerificationApiIT   # a single IT
./mvnw -pl tasdeeq-server spring-boot:run -Dspring-boot.run.profiles=local
docker compose up -d                 # full local stack
./mvnw -pl tasdeeq-sim exec:java -Dexec.args="pair --token <t>"   # simulated gateway
cd tasdeeq-gateway-android && ./gradlew test connectedCheck
adb emu sms send 03001234567 "TSQ 482193"   # inject SMS into the emulator
```

Keep this section accurate: update it when you add or change a command.

## Architecture rules

- **Package root `com.intellermatrix.tasdeeq`** in every Java module (client:
  `com.intellermatrix.tasdeeq.client`, starter: `com.intellermatrix.tasdeeq.autoconfigure`).
- **Modular monolith.** Server packages under `com.intellermatrix.tasdeeq.server.<module>`: `verification`, `channel`, `gateway`,
  `whatsapp`, `outbound`, `webhook`, `tenant`, `ratelimit`, `alerting`, `shared`.
- Modules communicate **only** via application events or the types in a module's root (API) package.
  Never import another module's `internal` package. `ModularityTests` (`ApplicationModules.verify()`)
  must stay green.
- `verification` is the only module that changes a verification's state.
- **Outbox → inbox at every hop.** Gateway: save to Room first, forward later, delete only on a
  per-message `ACCEPTED`/`DUPLICATE`/`REJECTED` ack (spec §8.3). Server: commit `inbound_message`
  (unique device + message ID) before acking; match codes *after commit* via Spring Modulith's event
  publication registry, never inside the inbound request. Webhooks: `webhook_delivery` is an outbox.
- **Event-sourced status.** Every change is appended to `verification_event`; `verification` is a
  projection. Never update status without appending an event in the same transaction.
- Extension points are SPIs: `VerificationChannel`, `OutboundSmsProvider`, `EventPublisher`
  (webhook default, Kafka optional — same event JSON), `AlertSink`, `NumberPolicy`.
  New providers or channels are new beans selected by config — never `if (provider == "x")` branches.
- Integrators' apps never call Tasdeeq; only their backend does (API key server-side). The API returns
  ready-made deep links (`links` always, `link` when `platform` is sent) — clients must never build links.
- `tasdeeq-web-widget` holds no API key and polls the integrator's own backend, never Tasdeeq.
- Nothing operator-specific is hard-coded (brand, numbers, provider, prefix). Everything goes through
  `tasdeeq.*` config (spec §12.1).
- **Layered `internal` packages.** Inside each module's `internal` package, split by role:
  `entity`, `repository`, `service`, `controller`, `dto`, and (when the module has its own auth
  concerns) `security`, `util`, (when the module has its own `@ConfigurationProperties` class)
  `config`, and (when the module has a `@Scheduled` trigger) `job`. Controllers only extract the
  request, call one service method, and return the result — no repository calls, entity
  construction, or business logic in a controller. A `job` class is the same shape for a clock
  trigger: it extracts nothing, calls one service method, and holds no business logic of its own
  — the logic lives in the service it calls, same as a controller. Apply the split even when a
  role only has one file — a module with just one service and one properties class still gets
  `internal/service/` and `internal/config/`, not two bare files directly under `internal`.
- **A cross-cutting request-time policy decision (e.g. rate limiting, quota checks) is business
  logic, not pure delegation, even when it's just one `if (!decision.allowed()) throw`.** Putting
  it inline in a controller violates the controller-thinness rule above just as much as a
  repository call would. Give it its own service-level class that composes the infra client
  (e.g. `ratelimit.RateLimiter`) and the module's aggregate service, and have the controller call
  that one class instead of the aggregate service directly for that endpoint. Don't fold the
  policy into the aggregate service either — a policy like this is tied to the HTTP request
  itself (e.g. the caller's IP), not part of the aggregate's own domain logic, and adding it there
  would give every method on that service an unrelated infra dependency only one of them needs.
  Example: `verification.internal.service.RateLimitedVerificationCreator` composes `RateLimiter`
  and `VerificationService`; `VerificationController` calls only it for `create`, and
  `VerificationService` itself never depends on `RateLimiter`.
- **A foreign-key column gets a real JPA relationship** (`@ManyToOne`/`@JoinColumn`, fetched
  `LAZY`), never a raw id `String` field — even if nothing currently needs to navigate the
  association, the DB already enforces it as a real FK, and the entity mapping should say so too.
- **Where a security filter/config lives follows what it depends on, not which module it
  "belongs to" conceptually.** If it depends on nothing module-specific (e.g. a static admin key
  check), it lives in `shared`, so every module's own endpoints can reuse it under `/admin/v1/**`
  with zero extra wiring. If it needs a module's own service/data (e.g. resolving a bearer token
  via that module's own repository), it must live in that module instead — putting it in `shared`
  would make `shared` depend on a module, while every module already depends on `shared`, which
  Spring Modulith's `ApplicationModules.verify()` rejects as a cycle.
- **A new `SecurityFilterChain`'s `@Order` must be numerically lower (more specific, evaluated
  earlier) than any catch-all chain's `@Order`.** Chains are tried in ascending order and the first
  matching one wins exclusively; a catch-all with no `securityMatcher` matches everything, so a
  more specific chain added after it in number never runs.
- **A `@Component` that implements `jakarta.servlet.Filter` is auto-registered by Spring Boot as a
  servlet-container-wide filter**, in addition to any explicit Spring Security `addFilterBefore`
  wiring into a specific chain. Pair it with a `FilterRegistrationBean` whose `setEnabled(false)`
  disables that auto-registration, unless the filter is actually meant to apply to every request.
## Coding conventions

- TDD: write the failing test first, then the code. Every FR-x in the spec needs at least one test;
  name the test or scenario after it (e.g. `FR6_rejectsMismatchedSender`).
- Records for DTOs and events; constructor injection; no field injection; no Lombok.
- IDs: prefixed ULIDs (`ver_`, `app_`, `key_`, `dev_`, `evt_`), via `shared.IdGenerator.newId(IdPrefix)`
  — prefixes live once in `shared.IdPrefix`, never as a bare string literal at the call site.
  Time: `Instant` in UTC, inject `Clock`.
- String building: use `String.format(...)`, never `+` concatenation.
- Logging: use SLF4J (`org.slf4j.Logger`/`LoggerFactory`). Add it while writing the code, not as a
  follow-up pass — every security decision (auth accepted/rejected, admin action), state change
  (create/update/delete/revoke), and rejected request gets a log line at the point it happens, so
  it's there from the first commit instead of a gap discovered later. `WARN` for rejections,
  `INFO` for state changes, `DEBUG` for routine successes/no-ops. Never log a secret, key, code, or
  full phone number in the line — see the security rules below for what's always off-limits.
- Phone numbers: always normalise through `shared.PhoneNumbers` to E.164 before compare/store.
  Never infer carrier from prefix (number portability).
- Errors: RFC 9457 problem details with the stable `code` values in spec §8.6.
- Flyway migrations are append-only; never edit a released migration.
- Update `openapi.yaml` in the same change as any API change; the contract test enforces it.
- Naming: never reuse the same word for two different concepts in the codebase — e.g. an
  auth-chain/filter qualifier and a domain entity name. Before naming a class, check whether the
  word is already taken by something unrelated; if so, pick a different one rather than letting a
  reader infer a relationship that doesn't exist. Also avoid a name that implies the wrong security
  posture (e.g. "Public" reads as "no authentication," which is misleading for an authenticated
  integrator-facing chain) — prefer a name tied to spec's own vocabulary for who/what it is.
- Pure, stateless helper classes (hashing, encoding, that kind of thing) go in a `util` package,
  separate from `security`/domain-specific packages, even when their only current callers happen
  to live there.
- **Validating a string against a fixed enum vocabulary (e.g. a request field that must be one of
  a known set of values): the enum owns a `fromValue(String) -> Optional<E>` static factory**
  (`Arrays.stream(values()).filter(v -> v.name().equalsIgnoreCase(value)).findFirst()`), not the
  caller doing `Enum.valueOf(...)` wrapped in a try/catch, and not a generic `Class<E>`-parameterised
  reflection helper in the calling service. The caller just checks `.isEmpty()` and throws
  `TsqApiException(BAD_REQUEST, VALIDATION_FAILED, ...)` — this keeps "is this value one of ours"
  next to the enum it's about, and keeps the calling service's validation code plain and
  non-generic. Example: `verification.internal.dto.Channel.fromValue`.
## Testing conventions (Java modules)

Every behaviour gets **both** unit tests and, where it touches Spring wiring, the database, Redis or
HTTP, an integration test.

| Kind | Class name | Runs with | Uses |
| --- | --- | --- | --- |
| Unit | `*Test` (e.g. `PhoneNumbersTest`) | Surefire, `./mvnw test` | JUnit 5, Mockito, AssertJ; no Spring context, no containers |
| Integration | `*IT` (e.g. `VerificationApiIT`) | Failsafe, `./mvnw verify` | **Must extend `IntegrationTestSupport`**; real Postgres + Redis via Testcontainers |

- Configure `maven-surefire-plugin` for `**/*Test.java` and `maven-failsafe-plugin` for `**/*IT.java`
  (goals `integration-test` + `verify`) in the parent `pom.xml`. `./mvnw verify` must run both.
- `IntegrationTestSupport` lives in `tasdeeq-server/src/test/java/com/intellermatrix/tasdeeq/server/support/`.
  Never start containers in individual IT classes; add any new container to the base class.
- ITs call the API through **RestAssured** (black-box, random port) or **MockMvc** (when inspecting
  Spring MVC details), and check state through `DbOperations`, not through production repositories.
- **An IT's package and name say what kind of test it is — this distinction matters, don't
  default a new IT into the wrong one.** A **black-box HTTP endpoint IT** (RestAssured/MockMvc
  against real requests, covering everything a module's controllers expose) lives directly under
  the module's own test package — never nested under `internal.service`/`internal.controller` —
  named `<Module>ApiIT` (e.g. `tenant.AdminApiIT`, `verification.VerificationApiIT`,
  `gateway.GatewayApiIT`). A **service-level IT** that calls one service method directly
  (`@Autowired`, in-process, no HTTP — typically proving a locking/concurrency guarantee or an
  edge case cheaper to exercise below the HTTP layer) stays under `internal.service`, named after
  what it proves (e.g. `PendingVerificationExpirerIT`, `GatewayNumberSelectorImplIT`,
  `PairingServiceConcurrencyIT`). Found and corrected during M2-T1 review: a `PairingServiceIT`
  had been placed in `gateway.internal.service` while actually driving both of that module's
  endpoints over real HTTP — moved to `gateway.GatewayApiIT` to match the `AdminApiIT`/
  `VerificationApiIT` precedent. Check this placement question *before* naming a new IT, not after.
- Each IT starts from a clean state: `@BeforeEach` truncates all tables (except Flyway history) and
  flushes Redis.
- BDD (Cucumber) scenarios run as ITs on top of the same base class.
- Client libraries (`tasdeeq-client`, starter) have no server: their ITs use WireMock and do not
  extend `IntegrationTestSupport`.
- Use `Clock` injection for time-dependent tests; never `Thread.sleep` (use Awaitility for async).
  Base class template (follow this structure):

```java
package com.intellermatrix.tasdeeq.server.support;
 
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestAsyncConfig.class)                 // runs async/event listeners synchronously in tests
public abstract class IntegrationTestSupport {
 
    // Started once per JVM and shared by every IT class (singleton container pattern).
    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine")
                    .withDatabaseName("tasdeeq").withUsername("tasdeeq").withPassword("tasdeeq");
 
    static final GenericContainer<?> REDIS =
            new GenericContainer<>("redis:7-alpine").withExposedPorts(6379)
                    .waitingFor(Wait.forListeningPort());
 
    static {
        POSTGRES.start();
        REDIS.start();
    }
 
    @DynamicPropertySource
    static void containerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
    }
 
    @Autowired protected MockMvc mockMvc;
    @Autowired protected DbOperations dbOperations;   // test helper: truncate tables, flush Redis, seed data
    @LocalServerPort protected int port;
 
    @BeforeEach
    void resetState() {
        RestAssured.baseURI = "http://localhost";
        RestAssured.port = port;
        dbOperations.clearDatabase();
        dbOperations.flushRedis();
    }
}
```

`DbOperations` template (same package; a test-only `@Component`, no Lombok):

```java
@Component
public class DbOperations {
 
    private final JdbcTemplate jdbc;
    private final StringRedisTemplate redis;
 
    public DbOperations(JdbcTemplate jdbc, StringRedisTemplate redis) {
        this.jdbc = jdbc;
        this.redis = redis;
    }
 
    /** Empties every application table (incl. event_publication); keeps Flyway history. */
    public void clearDatabase() {
        List<String> tables = jdbc.queryForList("""
                SELECT tablename FROM pg_tables
                WHERE schemaname = 'public' AND tablename <> 'flyway_schema_history'
                """, String.class);
        if (!tables.isEmpty()) {
            jdbc.execute("TRUNCATE TABLE " + String.join(", ", tables) + " RESTART IDENTITY CASCADE");
        }
    }
 
    public void flushRedis() {
        redis.execute((RedisCallback<Void>) connection -> {
            connection.serverCommands().flushDb();
            return null;
        });
    }
 
    // Seed and read helpers for ITs go here, written as plain SQL, e.g.
    // insertClientApp(...), countVerificationEvents(String verificationId).
}
```

- Never inject production repositories or entities into `DbOperations`. Use SQL, so test setup
  doesn't depend on any module's internals.
- New tables need no change here: they are found from `pg_tables`.
  Rules for the base class:
- Pin image versions (`postgres:16-alpine`, `redis:7-alpine`), never `latest`.
- Use readiness waits (`PostgreSQLContainer`'s built-in wait, `Wait.forListeningPort()`), not
  `IsRunningStartupCheckStrategy`, which only checks the container is running, not ready.
- No `@DirtiesContext`: one shared Spring context across all ITs keeps the suite fast. Use it only
  on a specific IT that truly changes context state, with a comment explaining why.
- Test credentials are dummy values defined only in the test code; never real passwords.
- When WhatsApp, Kafka or the fallback provider are tested, add their containers or WireMock stubs
  here (e.g. a `KafkaContainer`, started lazily only when needed).
- **Test a new filter/service/security component's own logic directly, at the time it's written —
  never defer it on the assumption that a not-yet-built future endpoint will exercise it.** That
  endpoint can be milestones away; until then a regression in the untested class is invisible.
- **A `catch` block that translates a low-level exception (e.g. `DataIntegrityViolationException`)
  into one specific business error must not be able to misfire on an unrelated cause.** Either add
  validation at the boundary so the ambiguous case can never reach that `catch` (preferred), or
  inspect the underlying cause/constraint name to confirm which failure actually happened. Write
  the test for the unrelated-cause case explicitly, not just the one the code is named after.
- **Every request DTO that accepts external input gets Bean Validation annotations** (`@NotBlank`
  etc.) and the controller parameter is marked `@Valid`. A `List<String>` field gets a container
  element constraint on the type argument itself (e.g. `List<@NotBlank String> channels`), not
  just an annotation on the list field — otherwise a `null`/blank entry inside an otherwise-valid
  list sails through `@Valid` and only fails deeper in, or not at all. When a field is optional
  per spec, don't reach for `@NotBlank` on the field itself (that would wrongly reject the field
  being absent) — a service-layer check (e.g. the enum `fromValue` convention above) still applies
  to an optional field's own content; keep both where one exists purely as a defense-in-depth
  guard for callers that invoke the service directly and so never go through `@Valid` at all. A
  generic `@ExceptionHandler(Exception.class)` catch-all must also exist on the project's shared
  exception handler, so a validation failure (or any other exception nobody named explicitly)
  still comes back in the project's one error shape instead of a framework default body.
## Security and privacy — non-negotiable

- The gateway app forwards **only** SMS on the bound SIM whose body matches the configured pattern.
  Non-matching messages are never stored, logged or transmitted.
- The gateway **never sends SMS**. Outbound SMS only via an `OutboundSmsProvider`.
- Never reply on WhatsApp (service replies are billable since Oct 2026).
- Never log full phone numbers, codes, message bodies, API keys or secrets. Use `PhoneNumbers.mask()`.
- API keys and device credentials are stored hashed (SHA-256), shown once. Codes are stored
  AES-GCM encrypted in Postgres (`TSQ_CODE_KEY`), plain only in Redis with TTL.
- Verify Meta's `X-Hub-Signature-256` before parsing WhatsApp webhooks. Sign outbound webhooks
  with HMAC-SHA256 (`Tasdeeq-Signature: t=…,v1=…`).
- No secrets in the repo. Use `.env` (git-ignored) and provide `.env.example`.
- `.gitignore` must include `local/`, `.env`, `target/`, `build/`, `node_modules/` and IDE folders.
## Development workflow (mandatory for every milestone)

Milestones are in spec §16 (M0 → M7), done strictly in order. This workflow uses the **Superpowers**
skills. Every step marked **⏸ STOP** means: stop, report, and wait for the user's explicit instruction.
Never skip a gate, never combine gates, never assume approval.

### Where documents live

- Design docs: `local/superpowers/specs/<milestone>-design.md` (e.g. `M0-design.md`)
- Plans: `local/superpowers/plans/<milestone>-plan.md`
- `local/` is git-ignored: these are working documents, never committed, never pushed.
  This overrides the Superpowers default location (`docs/superpowers/...`).
### Phase 1 — Design (once per milestone)

1. Read the milestone and the FRs it covers in `docs/SPEC.md`.
2. Use the `superpowers:brainstorming` skill to produce the milestone design doc. It must stay within
   the spec; anything the spec leaves open is listed as a question, not decided silently.
3. **⏸ STOP — design review.** The user reviews and may request changes. Apply them and stop again,
   until the user explicitly approves the design.
### Phase 2 — Plan (once per milestone)

4. Use the `superpowers:writing-plans` skill to split the approved design into **tasks**, each with
   checkbox **steps**. Each task = one feature branch = one PR, small enough to review in one sitting.
   Give every task an ID and a kebab-case name, e.g. `M0-T1 maven-parent`.
5. **⏸ STOP — plan review.** Apply requested changes until the user explicitly approves the plan.
### Phase 3 — Per task (repeat for each task in plan order)

6. Sync and branch: `git checkout main && git pull`, then
   `git checkout -b feature/<task-id>-<task-name>` (e.g. `feature/m0-t1-maven-parent`, lowercase).
7. Implement with the `superpowers:test-driven-development` skill: red → green → refactor for every
   step. Run `./mvnw verify` (and Gradle/npm where relevant) before reporting.
8. **⏸ STOP — code review 1.** When the task's steps are green, summarise the changes and the test
   results. Wait for the user's review and approval.
9. **Commit only when the user explicitly says "commit".** Split the task's accumulated changes
   into several small, logically-coherent commits (e.g. one per component/red-green cycle, in the
   order they were built) — never one commit bundling a whole task's diff. Conventional message per
   commit, e.g. `feat(gateway): add device pairing endpoint [M2-T3]`, with the attribution lines
   required by the session.
10. **⏸ STOP** after committing. Wait for the user to ask for the independent review.
11. When asked, use the `superpowers:requesting-code-review` skill to launch an **independent code
    reviewer subagent** on the branch's diff against `main`. Report its findings in full.
12. Fix the findings using `superpowers:receiving-code-review` (verify each finding; push back with
    reasons on any you believe is wrong instead of blindly applying it). Keep tests green.
13. **⏸ STOP — code review 2.** Wait for the user's review. Commit only on an explicit "commit",
    following the same small-logical-commits pattern as step 9 (a review-fix commit per finding
    fixed is usually the right granularity).
14. **Push only when the user explicitly says "push"**: `git push -u origin <branch>`.
    Never open, merge or close PRs; the user does that on GitHub.
15. **⏸ STOP** until the user says the PR is merged.
16. Then: `git checkout main && git pull`, delete the local feature branch, and update
    `local/superpowers/plans/<milestone>-plan.md`, ticking the task and all of its steps as complete.
17. Move to the next task (back to step 6). After the last task, report that the milestone is
    complete and **⏸ STOP** before starting the next milestone's Phase 1.
### Always

- Never `git commit`, `git push`, merge, rebase onto main, force-push or delete remote branches
  without an explicit instruction for that exact action.
- One task per branch; never mix work from two tasks in one branch.
- Each task's changes also update, where relevant: `openapi.yaml`, README, `docs/runbook.md`,
  `docs/integration-guide.md`, and an ADR in `docs/adr/` for any significant decision.
- If the spec is ambiguous or seems wrong, stop and ask. Do not invent behaviour.
## Out of scope (do not build)

Bulk/marketing SMS, SMPP carrier connections, sending SMS from the gateway SIM, full KYC (CNIC/NADRA),
multi-company hosted SaaS, countries other than Pakistan (but keep `NumberPolicy` open for it).
