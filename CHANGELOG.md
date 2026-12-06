# Changelog

## 2.0.0

### Added
- GPL-3.0-only open-source licensing, contribution/security policies, preserved third-party notices and corresponding source archives.
- Simple paginated admin menu with filtering, details, pause/resume, expiry extension and revoke confirmation.
- Campaign grouping, reward templates, personal codes, scheduled starts, server restrictions and restriction-preserving cloning.
- Player reward previews, claim history, a persistent per-instance reward inbox and optional daily rewards with streaks.
- Statistics, CSV exports, backups and diagnostics.
- Stable Modrinth update checks, clickable admin notifications, SHA-512 verification, Java/game checks and staged updates.
- V2 admin API endpoints for health, statistics, campaigns, codes, history, templates, inbox and pause/resume.
- Database migration/concurrency, delivery, API and updater integration tests; CI on Java 17/25 plus MySQL 8.4.

### Fixed
- Reject player-origin plugin messages before any proxy-console execution; stop message forwarding.
- Enforce global/player/IP limits atomically in the database, including across instances.
- Reject duplicate creation instead of resetting usage or replacing rewards.
- Prevent revoked codes from being accepted after a stale read.
- Persist each reward action with explicit pending/running/delivered/uncertain states.
- Disable unsafe default API credentials, remove query tokens, bound request bodies/workers and hide internal errors.
- Replace shared date formatters; avoid synchronous SQL in Bukkit tab completion and code placeholders.
- Use owning player/global/async schedulers for Folia; fix Velocity logger injection.
- Shade the universal artifact once, merge JDBC services and rebuild the thin input on incremental packaging.

### Upgrade notes
Existing 1.0.x and 1.1.0 data is migrated in place after a backup. Configuration/messages are preserved. Restart the whole shared network for the upgrade. API users must supply a strong token through the Authorization header. Proxy auto-installation uses the supplied launcher; Bukkit-family servers use their native update directory.

## 1.1.0 source recovery
The missing features from the published Modrinth 1.1.0 artifact were restored to the repository before implementing version 2. This was a substantive source recovery, not just a version-number change.
