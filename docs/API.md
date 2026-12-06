# HTTP API

The optional API is disabled by default. It requires `api.secret-token` with at least 32 characters; all endpoints require `Authorization: Bearer <token>`. Never send tokens in query strings.

```yaml
api:
  enabled: true
  bind: "127.0.0.1"
  port: 8080
  secret-token: "<your-own-random-token-at-least-32-characters>"
```

Generate tokens outside the repository. API credentials grant code-management and command-reward creation privileges. Use an HTTPS reverse proxy when exposing it beyond localhost.

## Existing endpoints

- `POST /api/generate`: `{ "code": "WELCOME", "maxGlobalUses": 100, "maxUsesPerPlayer": 1, "durationSeconds": 86400, "permission": "", "commands": ["[CONSOLE] give %player_name% diamond 5"] }`
- `GET /api/status/{code}`
- `DELETE /api/revoke/{code}`

Create returns `201`. Duplicate code names return `409` and never overwrite an existing code. Invalid input returns `400`; request bodies over 64 KiB return `413`. Worker counts and queued requests are bounded. Internal errors are logged to the server, not returned with database details.

## Version 2 endpoints

| Method | Path | Purpose |
| --- | --- | --- |
| GET | `/api/v2/health` | Version and database health |
| GET | `/api/v2/stats` | Totals and campaign summaries |
| GET | `/api/v2/campaigns` | Totals including grouped campaigns |
| GET | `/api/v2/codes?page=0` | Code list, 50 per page |
| GET | `/api/v2/templates` | Template names |
| GET | `/api/v2/history/{uuid}` | Latest 50 claims |
| GET | `/api/v2/inbox/{uuid}` | This instance's latest 100 reward records |
| POST | `/api/v2/codes/{code}/pause` | Pause a code |
| POST | `/api/v2/codes/{code}/resume` | Resume a code |

These are admin endpoints, not anonymous player-facing endpoints. Authenticate your website/bot backend; do not put the API token in browser JavaScript.
