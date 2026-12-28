# Centralize service runtime configuration

Status: complete

## Scope

Scan all Java business services, Gateway and Eureka. Keep service identity, Config Server imports and connection policy in local application YAML. Keep runtime settings in the corresponding Config Repo YAML. Config Server owns its own configuration because it cannot fetch configuration from itself.

Preserve the current centralized values where local defaults differ. Move settings that only exist locally before removing them. Preserve unrelated working changes and secrets. The user subsequently authorized feature branches, commits, pushes and pull requests for all session changes; merging and deployment remain outside scope.

## Phases

1. Done: inventory duplicate and unique settings; identify offline test dependencies.
2. Done: move runtime settings into Config Repo and reduce local YAML to bootstrap configuration.
3. Done: provide explicit offline test settings where necessary; add checks preventing local runtime configuration and accidental loss of centralized settings.
4. Done: focused checks, independent review, Compose validation, production-script tests and supplemental Java verification across all reactor modules completed. Docker-backed integration tests remain an environment limitation.

Verification evidence: [reports/verification.md](reports/verification.md).

Coordinated publication: [reports/pull-requests.md](reports/pull-requests.md). The backend integration also includes the previously requested chatbot DeepSeek shared-environment changes and their documentation.

## Acceptance

- No runtime properties remain in application YAML of Config Server clients.
- All previous effective runtime values remain available from Config Repo.
- Config Server bootstrap imports, names and existing retry policies remain intact; Eureka explicitly fails startup when Config Server is unavailable so it cannot silently choose the wrong HTTP port.
- Offline tests supply their dependencies explicitly rather than relying on production defaults.
- Regression checks cover every client and key moved during consolidation.
- Verification results and any environment limitations are recorded accurately.

## Validation

Run configuration contract tests first, then tests for affected RabbitMQ, storage, SRS and security contexts. Validate Compose without emitting resolved secrets. Run wider Maven checks as the available JDK, dependencies and Docker permit.

## Risks and rollback

Removing a unique setting can change runtime behavior; compare a pre-change configuration snapshot with the final effective configuration. Offline tests can lose production defaults; keep deliberate test-only settings in test resources. Roll back by restoring only this task's configuration changes, retaining unrelated chatbot/env changes.
