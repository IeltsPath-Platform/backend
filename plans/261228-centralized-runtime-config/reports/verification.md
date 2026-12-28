# Configuration consolidation verification

Date: 2026-12-28
Status: complete

## Result

- All 12 Java Config Server clients now keep only identity, config imports and Config Client connection policy in local application YAML.
- Removed or moved 40 local runtime entries. Runtime ports, database, messaging, security and business settings are owned by Config Repo.
- Removed 11 repeated values from service-specific Config Repo files; those values are inherited from the shared `application.yaml`.
- Config Server retains its own configuration because it cannot fetch configuration from itself.
- Preserved every previously effective runtime value, including the centralized Game database port, Content address and public endpoint allowlist.
- Eureka now explicitly requires Config Server, preventing startup on Boot's default port when centralized configuration is unavailable.

## Unique settings retained

- HTTP ports for all business services.
- Access daily point earn limit.
- Library SRS intervals.
- Learning Redis repository/health settings and RabbitMQ publisher confirms, returns and mandatory delivery.

Offline test resources explicitly retain the configuration their contexts require: RabbitMQ publisher settings for Access/Learning/Notification, storage activation for Community, schema validation for Game and Redis health settings for Learning.

## Verification

| Check | Result |
| --- | --- |
| Strict YAML parsing and comparison with the pre-change effective configuration | Passed for every affected YAML; no duplicate mapping keys |
| Focused configuration contract tests | 14 passed |
| Bootstrap guard in final Gateway test run | Passed; all clients require Config Server and shared values are inherited |
| Eureka offline application-context test | Passed |
| Learning real Redis auto-configuration health regression test | Passed without connecting to Redis |
| Java test results across all 23 reactor modules, plus the new Learning regression | 5,701 reported: 5,696 passed, 5 skipped, 0 failures, 0 errors |
| Production deployment tooling tests | 9 passed |
| Docker Compose configuration validation with placeholder credentials | Passed |
| Independent review | Passed after fixing Eureka's missing fail-fast policy and retaining offline Learning Redis behavior |
| Whitespace checks in root and every initialized submodule | Passed |

The Java totals merge completed per-module summaries from the interrupted initial run, resumed modules and the final Grading run. Repeated shared-module runs are counted once. The additional Learning regression test is counted separately.

## Environment limitation

Docker Desktop's Linux daemon was unavailable. An initial full infrastructure run failed in `ClientRateLimitGatewayFilterFactoryTest` for that reason. The supplemental reactor runs used an ignored, temporary exclusion file with 389 patterns for Docker-dependent test classes and their dependants. Repository test exclusions and CI were not changed. Five other tests retained their existing skip conditions. Database/broker-backed integration behavior remains to be checked on a Docker-capable runner.

Local evidence is stored under `.codex-tmp/config-consolidation/`: the YAML baseline/comparison script, Maven logs, temporary exclusions and `verification-summary.json`. These files contain no dotenv contents and are not tracked.

## Coordinated publication

The backend integration pins the 14 published child commits listed in [pull-requests.md](pull-requests.md). The separate chatbot DeepSeek/shared-environment change passed its earlier 21-test run; no live DeepSeek request was made because an API key was not configured. The integration also adds its blank credential variable and public endpoint/model defaults to `.env.example`.

Gateway's cross-module bootstrap guard must run against this coordinated backend frame. Its default service CI uses backend `dev`, which can still pin the earlier Config Repo. The integration branch is `chore/centralize-runtime-config`; a service CI dispatch can select it with `frame-ref`. CI configuration and repository test exclusions were not changed.
