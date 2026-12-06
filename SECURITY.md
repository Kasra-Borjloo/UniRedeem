# Security policy

## Supported versions

Security fixes target the latest 2.x release. Users on 1.x should upgrade following [UPGRADING.md](docs/UPGRADING.md).

## Report a vulnerability privately

Use GitHub's [private vulnerability reporting](https://github.com/Kasra-Borjloo/UniRedeem/security/advisories/new). Do not post exploit details, live credentials or private player/server data in public issues or pull requests.

Include the affected release and platform, a minimal reproduction, impact and relevant redacted logs. Use a disposable local server to reproduce the issue; do not test against servers you do not own or have permission to test.

Maintainers will review reports and coordinate a fix and disclosure. No fixed response time is promised.

## Operator guidance

Keep API credentials out of browser JavaScript and query strings. The HTTP API is disabled by default and binds to loopback unless configured otherwise. Use a strong token and HTTPS reverse proxy for remote access.

Treat reward commands and code exports as administrative data. Keep backups private, preserve the per-instance identity file and inspect uncertain rewards before manually retrying them.
