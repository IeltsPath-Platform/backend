# Coordinated pull requests

Date: 2026-12-28

Backend coordinator: `IeltsPath-Platform/backend`, branch `chore/centralize-runtime-config`, base `dev`.
All child PRs target `main`. Their commits are pinned together by the backend integration; publication does not merge or deploy them.

| Repository | Pull request | Branch | Commit |
| --- | --- | --- | --- |
| `infra/api-gateway` | [api-gateway](https://github.com/IeltsPath-Platform/api-gateway/pull/2) | `chore/centralize-runtime-config` | `1301333dc703b61720362a0a63fd7d44acb58d4f` |
| `infra/config-server` | [config-server](https://github.com/IeltsPath-Platform/config-server/pull/2) | `chore/centralize-runtime-config` | `3757f788b1fce208a6a60ebf766420b02b65a18a` |
| `infra/eureka-server` | [eureka-server](https://github.com/IeltsPath-Platform/eureka-server/pull/2) | `chore/centralize-runtime-config` | `b86148673d9b844f44cda1815606a5e907bdad8d` |
| `services/access-service` | [access-service](https://github.com/IeltsPath-Platform/access-service/pull/2) | `chore/centralize-runtime-config` | `3992371c9697e4ac2c296265aa1c6b9dd6df6abc` |
| `services/assessment-service` | [assessment-service](https://github.com/IeltsPath-Platform/assessment-service/pull/6) | `chore/centralize-runtime-config` | `98eedf536c26ae568eb9ec51c424e64e6eb71e99` |
| `services/chatbot-service` | [chatbot-service](https://github.com/IeltsPath-Platform/chatbot-service/pull/2) | `feat/deepseek-shared-env` | `601a3e507b68f78d13d5789e2d11523f2f817d29` |
| `services/community-service` | [community-service](https://github.com/IeltsPath-Platform/community-service/pull/2) | `chore/centralize-runtime-config` | `093f4fccf426de637b24ca720aa4d5baa721993b` |
| `services/content-service` | [content-service](https://github.com/IeltsPath-Platform/content-service/pull/2) | `chore/centralize-runtime-config` | `18b0b0b02a721c50117fb42e6923b25ccf13792f` |
| `services/game-service` | [game-service](https://github.com/IeltsPath-Platform/game-service/pull/2) | `chore/centralize-runtime-config` | `e575389d5493aa033c2f1aba26840e28e47cedce` |
| `services/grading-service` | [grading-service](https://github.com/IeltsPath-Platform/grading-service/pull/5) | `chore/centralize-runtime-config` | `eab56daa35b18bfa7bc431c19c5cec732f3b4a80` |
| `services/learning-service` | [learning-service](https://github.com/IeltsPath-Platform/learning-service/pull/7) | `chore/centralize-runtime-config` | `544b21c32db0ede73f7caf8932508a35865583c3` |
| `services/library-service` | [library-service](https://github.com/IeltsPath-Platform/library-service/pull/2) | `chore/centralize-runtime-config` | `a558ad28911f335259babb679e1e19919fb9481c` |
| `services/notification-service` | [notification-service](https://github.com/IeltsPath-Platform/notification-service/pull/3) | `chore/centralize-runtime-config` | `049db608323ba5c5b5396b936f292f522a1e5f31` |
| `services/user-service` | [user-service](https://github.com/IeltsPath-Platform/user-service/pull/3) | `chore/centralize-runtime-config` | `1846a1b8f8e88961cbe48a31da5df19fac599a64` |

Config Server runtime changes must accompany the Java client bootstrap changes. Gateway configuration guards require this coordinated backend frame because the default service CI frame can still pin earlier configuration. Select `frame-ref=chore/centralize-runtime-config` for that coordinated service check.

Local verification and Docker limitations are recorded in [verification.md](verification.md). Child commits were checked for clean working trees and exact HEAD matches before staging the integration gitlinks.
