# Architecture

```text
Android UI (Compose)
    |
    v
ViewModel / StateFlow
    |
    v
ChatRepository ----------------------+
    |                                |
    +--> LocalBrain (offline fallback)|
    |                                v
    +--> HTTPS REST API --> FastAPI --> LLM provider
                              |
                              +--> policy / validation / rate limits (production)
                              +--> persistence (planned)
```

## Hybrid routing
- Android tries the API first.
- If network, server, or provider fails, the local fallback replies.
- Source is surfaced as `cloud` or `local`.
- API secrets remain on the backend.

## Production security checklist
- HTTPS only; certificate validation.
- Per-user authentication and short-lived access tokens.
- Rate limits and abuse protection.
- Request size and timeout limits.
- Secrets manager; rotate provider keys.
- Explicit consent and controls for saved memories.
- Encrypt local database and backups.
- Redact sensitive logs.
- Data export and account deletion.
