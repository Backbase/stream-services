# AGENTS.md — Backbase Stream Services

Rules for changing this repo. "Must" and "never" are invariants. Where existing code breaks a rule, do not copy it.

## Platform

- Java / Spring Boot multi-module Maven mono-repo. Versions are root `pom.xml` properties: `java.version`, `ssdk.version` (it sets Spring Boot and Spring Cloud), `backbase-bom.version`, `boat-maven-plugin.version`. Never hardcode them elsewhere.
- Parent POM `com.backbase.buildingblocks:backbase-parent`. BOM `backbase-bom`.

## Reactive Code

- All service calls return `Mono`/`Flux`.
- Never call `.block()` or `.subscribe()` in sagas or services. You can block only at the process edge: bootstrap-task `CommandLineRunner`/`ApplicationRunner` beans and composition event handlers.
- Never create new `Schedulers`. Wrap unavoidable blocking work in `Mono.fromCallable(...).subscribeOn(Schedulers.boundedElastic())` and release the resource in `doFinally`.
- Never use an unbounded `flatMap` over a collection that calls DBS. Use `concatMap` for ordered work, or `flatMap(fn, concurrency)` with `concurrency` from a configuration property.
- Bulk DBS writes: chunk with `Flux.buffer(n)` + `concatMap` to a batch endpoint. Check every item of the batch response with the `BatchResponseUtils.checkBatchResponseItem(...)` bean.
- Retries belong to the unit of work. Retry in code only for transient errors, with `Retry.backoff(...)` and a filter. Never use bare `retry()`.
- Get-or-create: `lookup.switchIfEmpty(Mono.defer(() -> create(...)))`. A `get<X>ByExternalId` lookup must map `WebClientResponseException.NotFound` to `Mono.empty()`.
- DBS lists can be `null`. Guard them with `CollectionUtils.isEmpty`, `StreamUtils.nullableCollectionToStream` or `Objects.requireNonNullElse(x, List.of())`.

## Sagas and Tasks

Framework: `stream-sdk/stream-parent/stream-worker`. Reference saga: `LegalEntitySaga`.

- Task: `<Domain>Task extends StreamTask`. It must call `super(data.getExternalId())`, expose `getData()`, and use `@Data` + `@EqualsAndHashCode(callSuper = true)`.
- Saga: implements `StreamTaskExecutor<T>` and must implement **both** `executeTask(T)` and `rollBack(T)`. `rollBack` returns `Mono.just(task)`, never `null`.
- Each step takes the task and returns `Mono<Task>`. Steps are chained with `.flatMap()`. A step with nothing to do returns `Mono.just(task)`.
- Executor: a thin `<Domain>UnitOfWorkExecutor extends UnitOfWorkExecutor<<Domain>Task>`. Retries, state and threading stay in `UnitOfWorkExecutor`/`StreamWorkerConfiguration`, never in the saga.
- Sub-tasks: merge the child into the parent with `parent.addHistory(child.getHistory())`. If `child.isFailed()`, set the parent to `FAILED`. Never drop the child's history (see `UpdatedServiceAgreementSaga.mergeTaskResult`).

### Task history

- Methods: `info` / `warn` / `error(entity, operation, result, externalId, internalId, message, args...)`, plus `error(..., Throwable, errorMessage, message, args...)`.
- The message is formatted with `String.format`. Use `%s`, never `{}`. Never put unescaped `%` or a response body in the message. Pass the response body as `errorMessage`.
- `error(...)` does not set the task state. If the chain must continue but the task must fail, call `task.setState(StreamTask.State.FAILED)`.
- Never inline entity, operation or result strings. Use `private static final String` constants, or the ones in `HelperProcessor` (legal-entity-core).
- Naming: entities `UPPER_SNAKE` (`LEGAL_ENTITY`), operations kebab-case (`upsert-legal-entity`). Results use the existing lowercase words only: `created`, `updated`, `exists`, `failed`, `rejected`, `skipped`.

### Error handling

- Services: log `e.getResponseBodyAsString()` for `WebClientResponseException`, then `onErrorMap` it to a domain exception.
- Sagas: in `onErrorResume`, record the error with `task.error(...)` and return `Mono.error(new StreamTaskException(...))`:

```java
.onErrorResume(throwable -> {
    if (throwable instanceof WebClientResponseException wce) {
        task.error(ENTITY, OP, FAILED, extId, null, wce, wce.getResponseBodyAsString(), "Unexpected Web Client Exception");
    } else {
        task.error(ENTITY, OP, FAILED, extId, null, throwable, throwable.getMessage(), "Unexpected Error");
    }
    return Mono.error(new StreamTaskException(task, throwable, MESSAGE));
})
```

### Logging

- Use `@Slf4j` with `{}` placeholders. Never concatenate strings into log messages.
- Always log `getResponseBodyAsString()` of a `WebClientResponseException`. The exception message does not include it.
- Log for operators (`log.*`) and record the result for callers (`task.*`): do both.

### Reuse, do not rewrite

- `HelperProcessor` (legal-entity-core): constants, party and customer-profile processing.
- `StreamUtils` (product-core): product id extraction, null-safe streams.
- `FunctionGroupUtils.functionGroupsByName` (access-control-core): resolve job roles by name.
- `BatchResponseUtils` (access-control-core): validate batch responses.

## Spring Wiring

- Library and domain modules: never use `@ComponentScan`, `@Component` or `@Service`. Declare beans as `@Bean` methods in the module's `*Configuration` class. Add that class to the `@Import` list of the aggregator that needs it (for example `LegalEntitySagaConfiguration`).
- Composition service applications are the only modules that use `@ComponentScan("com.backbase.stream")`.
- Register auto-configuration in `META-INF/spring.factories`, never in `AutoConfiguration.imports`.
- Library beans must be `@ConditionalOnMissingBean`. A new in-memory `UnitOfWorkRepository` must use `@ConditionalOnProperty(name = "backbase.stream.persistence", havingValue = "memory", matchIfMissing = true)`.

### Configuration properties

- Prefixes: `backbase.stream.<domain>` (SDK and domain modules), `backbase.stream.compositions.<domain>` (compositions), `backbase.communication.services.<name>` (outbound clients), `bootstrap.*` (bootstrap tasks). Never rename an existing prefix.
- Worker properties extend `StreamWorkerConfiguration`, with `@ConfigurationProperties(prefix = "backbase.stream.<domain>.worker")` + `@Data`. Register them with `@EnableConfigurationProperties`, never with `@Component`.
- Set defaults as field initializers. Initialize nested property objects with `new`.
- Feature toggles are boolean properties, checked with `@ConditionalOnProperty` or a helper method on the properties class.

### DBS clients (`stream-dbs-clients`)

- A client is a `@Configuration` + `@ConfigurationProperties("backbase.communication.services.<name>")` class that extends `CompositeApiClientConfig`. Copy `LimitsClientConfig` (one API) or `PortfolioApiConfiguration` (several APIs).
- It must declare `public static final String <X>_SERVICE_ID` and call `super(<X>_SERVICE_ID)`. The service id is the discovery host name. It is often different from the property segment (`usermanager` vs `user-manager`).
- Build the `ApiClient` with `getWebClient()` and `createBasePath()`. Never build a `WebClient` or base URL by hand, and never forward headers by hand. To change every DBS call, add an `InterServiceWebClientCustomizer` bean.
- To add a client:
  1. Add the spec zip `artifactItem` to the `unpack` execution in `stream-dbs-clients/pom.xml`.
  2. Add a boat `generate-webclient-embedded` execution with `apiPackage` `com.backbase.<svc>.api.service.v<N>`.
  3. Create `<Svc>ClientConfig` in `com.backbase.stream.clients.config`.
  4. Add it to the `@Import` list of `DbsApiClientsAutoConfiguration`.
  5. Add an `ApplicationContextRunner` test.
- Clients for integration, cursor and sibling composition services live in the composition service, in `core/config/<Target>ClientConfiguration`. Their beans are `@Primary`.

## Specs, Models and Generated Code

- Never edit `target/generated-sources/`. Change the spec and rebuild.
- DBS specs are not in the repo: they are Maven zip artifacts. To change a DBS API version, change the artifact version in `pom.xml`.
- Stream model specs: `api/<domain>/openapi.yaml`, generated into `stream-models/*-model`.
- Composition specs: `stream-compositions/api/**/src/main/resources/service-api-v2.yaml`. Validation uses `failOnWarning=true`, so a spec warning breaks the build. Code is generated in each composition service's own `pom.xml`.
- Event schemas: `stream-compositions/events/events/<domain>/*.json`.
- Keep `openapi.generator.maven.plugin.deduplicateSchemas=false` in `stream-compositions/pom.xml`.
- DBS models must never appear in composition API specs or stream models.

### MapStruct

- Annotation processors are configured only in the root `maven-compiler-plugin`. Never add them to a module.
- Mappers are interfaces named `<Thing>Mapper` in a `mapper` package. Put fix-ups in `default` methods annotated `@AfterMapping`.
- Composition services: `@Mapper(componentModel = "spring", injectionStrategy = InjectionStrategy.CONSTRUCTOR)` with constructor injection. Core modules: plain `@Mapper` + `Mappers.getMapper(...)`.

## Composition Services

- Package `com.backbase.stream.compositions.<domain>`: `http/` (thin controllers), `handlers/` (events), `core/{config,mapper,model,service,service/impl}`.
- Controllers only delegate to an `*IngestionService`. Chaining (legal-entity → product → transaction/payment-order) is done only in `*PostIngestionServiceImpl`, driven by the `chains` properties.
- Event publishing is controlled by `events.enableCompleted` / `events.enableFailed` (product-catalog uses flat `enable*Events` flags).
- Every service must have `application.yml` and `application-local.yml`. Register a new module in its aggregator `pom.xml`.

## Testing

- Use JUnit 5 + `@ExtendWith(MockitoExtension.class)` with strict stubs. Never add `lenient()`, `Strictness.LENIENT`, Hamcrest, JUnit 4 or `@MockBean`. Use `@MockitoBean`.
- A `StepVerifier` must end with `.verifyComplete()` or `.expectError(X.class).verify()`. Without one it asserts nothing. Use `.block()` only to trigger a flow before you verify mocks.
- Mock DBS APIs with `@Mock` + `when(...).thenReturn(Mono.just(...))`. Stub DBS failures with `WebClientTestUtils.buildWebResponseExceptionMono` (stream-test-support).
- Unit tests are named `*Test.java` and run with Surefire. Integration tests are named `*IT.java` and run only with Failsafe. Integration tests use `@SpringBootTest` + `@WireMockTest`.
- Golden tests (`ApprovalSagaServiceApiV2GoldenTest`): re-record with `-Dgolden.update=true` only for an intended change.
- Test configuration classes with `ApplicationContextRunner` and no full context:

```java
new ApplicationContextRunner()
    .withBean(DbsWebClientConfiguration.class)
    .withBean(WebClientAutoConfiguration.class)        // org.springframework.boot.webclient.autoconfigure
    .withBean(InterServiceWebClientConfiguration.class)
    .withUserConfiguration(MyClientConfig.class)
    .run(context -> assertThat(context).hasSingleBean(MyApi.class));
```

  Supply missing collaborators with `.withBean(Type.class, () -> mock(Type.class))`. For a load-balanced base path, add a mocked `ReactiveLoadBalancer.Factory`. For `direct-uri`, set it with `.withPropertyValues(...)` and leave out the factory.

## Build

```bash
mvn clean install -Dmaven.test.skip=true                     # no tests, no test compilation
mvn clean install -pl stream-legal-entity/legal-entity-core -am
mvn verify                                                   # what CI runs
mvn verify -Dskip.integration.tests=true                     # or -Dskip.unit.tests=true
```

- `maven.test.failure.ignore=true` is set: failing tests do **not** fail the build. Always read the Surefire/Failsafe output.
- Never hardcode a dependency version in a module pom. Add new versions as root-pom properties (`stream-compositions/pom.xml` for libraries used only by compositions). Use `${project.version}` for dependencies between modules.
- `boat-maven-plugin.version` is set in the root pom **and** in `stream-compositions/pom.xml`. Bump both together.
- Apps inherit `stream-http-starter-parent` or `stream-task-starter-parent`. Never declare again the dependencies these parents provide.

## Versioning, Commits and PRs

- Never edit `<version>` in pom files and never run `set-version.sh`. CI bumps MINOR on merge to `master`/`support/**`, or PATCH when the merge commit message contains `hotfix/`.
- Patch-level changes use `hotfix/` branches. PRs into `support/<major>.<minor>.x` (keep the literal `.x`) must come from `hotfix/` branches.
- Docs- and CI-only changes: put `[skip bump]` in the commit message or use a `nobump/` branch. Changes only to `*.md`, `docs/`, `LICENSE.txt`, `.github/`, `e2e-tests/` or `helm/` do not build or release.
- Commit titles start with the Jira key when there is one: `MAINT-12345: <summary>`.
- Every releasable PR adds a section at the top of `CHANGELOG.md`: `## [X.Y.Z]` (no date), with `### Added|Changed|Fixed|Deprecated|Removed`. Start bullets with the Jira key, and incompatible changes with `**Breaking:**`.
- `X.Y.Z` is the version CI will release when the PR merges. The root pom holds the last released version (it equals the latest tag), so add one to it: a merge to `master` bumps MINOR and resets PATCH (pom `11.11.0` → `## [11.12.0]`), and a `hotfix/` merge bumps PATCH (`11.11.0` → `## [11.11.1]`). CI copies the section with exactly that heading into the GitHub release notes, so a wrong version gives a release with empty notes.
- The PR body must replace the template's description placeholder (CI rejects it). Tick the checklist or mark items `~ N/A`. The SonarCloud Quality Gate must pass.
- GitHub Actions: pin to a full commit SHA with a `# vN` comment, use `persist-credentials: false`, grant least-privilege `permissions:`, and never pass secrets to third-party actions.
