# Contributing to UniRedeem

Bug fixes, documentation and practical features are welcome. Keep the normal player flow simple: `/redeem <code>`. Advanced features should be optional and preserve existing data.

## Report an issue

Use the bug-report or feature-request form. Include plugin/server/Java versions and a small set of reproduction steps. Remove API keys, database passwords, IP addresses and private player data from logs. Report security issues privately as described in [SECURITY.md](SECURITY.md).

## Build and test

Use JDK 17+ and Maven 3.9:

```sh
mvn -B -ntp clean verify
python3 scripts/check-artifact.py
```

Java 17/25 and a MySQL 8.4 service are checked in CI. See [validation](docs/VALIDATION.md) for optional database tests and the tested server matrix. Never test migrations against a production database.

## Pull requests

1. Branch from `main` and make a focused change.
2. Explain the problem, resulting behaviour and how you checked it.
3. For storage changes, provide a repeatable, non-destructive migration and legacy-data tests.
4. Access player/entity APIs only on the owning scheduler; do database/network work off game threads.
5. Keep dependency versions pinned, preserve notices and update `licenses/dependencies.json` when bundled dependencies change.
6. Add tests for substantive behaviour changes. Documentation-only edits do not need mirrored tests.

Use the existing Java formatting. Do not commit generated JARs, server data, development tools or credentials. Prefer your GitHub no-reply address for public commits if you want to keep your email private.

By contributing, you confirm that you have the right to submit your changes and agree to license your contribution under GPL-3.0-only. Preserve existing copyright and third-party license notices.

Be respectful, assume good faith and keep feedback focused on the project. Maintainers may close requests that add complexity without solving a clear player/admin problem.
