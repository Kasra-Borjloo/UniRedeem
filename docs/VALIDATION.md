# Building and validation

## Build

Use JDK 17+ and Maven 3.9:

```sh
mvn -B -ntp clean verify
python3 scripts/check-artifact.py
```

Windows can use `./compile.ps1`. The verified distributable is `uniredeem-universal/target/uniredeem-universal-2.0.0.jar`. Individual platform `*-standalone.jar` files are also generated. Plain platform JARs are thin build inputs, not standalone downloads.

CI runs Java 17 and 25 builds, checks the assembled JAR and uses a MySQL 8.4 service. To run the optional database tests locally, provide an isolated MySQL-compatible test service on localhost:33079 with a disposable root account and run:

```sh
UNIREDEEM_TEST_DB_PASSWORD=your-test-password mvn -B -ntp -Duniredeem.mysqlTests=true clean verify
```

The database tests create and drop only random `uniredeem_it_<uuid>` databases. Override the port with `-Duniredeem.mysqlPort=...`. Never point these tests at production.

## Validation performed on 2026-12-06

- 29 tests passed: legacy SQLite migration, counters/history preservation, repeatable migration, concurrent claims across separate pools, global/player/IP limits, code restrictions, duplicate/revoked codes, ordered reward delivery, crash recovery, offline inboxes, daily rewards, previews/templates/cloning, generation validation, REST authentication/input bounds and update staging/integrity/runtime checks.
- The MySQL storage path was exercised against an isolated **MariaDB 11.4.5** instance, including legacy migration and last-use contention across two independent plugin instances. CI separately exercises **MySQL 8.4**.
- The universal artifact was checked for platform descriptors, version consistency, relocated dependencies, merged JDBC driver services and stale class regressions.
- The PowerShell proxy launcher applied a verified pending file in an isolated launcher fixture.

| Runtime | Checks performed |
| --- | --- |
| Paper 26.3 build 273 / Java 25 | Startup, restart, management commands, existing data, real player claim, actual diamond reward, duplicate rejection, correct remaining count, history, preview, admin menu and code-detail click |
| Folia 26.3 build 30 / Java 25 | Startup, management commands, owning async/global/entity scheduling, real player claim, actual diamond reward, duplicate rejection, history, preview, admin menu and code-detail click |
| Velocity 4.3.1 build 45 / Java 25 | Plugin initialisation, command registration, diagnostics and code generation |
| BungeeCord build 2111 / Java 25 | Plugin initialisation, command registration, diagnostics and code generation |

Player tests used a localhost-only offline dummy account and a 26.1 protocol test client through ViaVersion/ViaBackwards 5.12.3 on the actual 26.3 servers. Those translator plugins are test fixtures and are not UniRedeem dependencies. Inventory menus were opened and interacted with through the protocol client; they were not visually reviewed in a rendered game client.

These are functional smoke/integration checks, not a long-running production-network soak test. Other reward plugins must support the destination server and Folia where applicable. A delivered command means the local dispatcher accepted it; forwarding a `[PROXY]` request does not prove that another plugin completed its external side effect.

## Source recovery

GitHub's original snapshot was 1.0.1-SNAPSHOT while Modrinth had published 1.1.0 (`jMnua0pb`). Missing application classes were recovered from that published, SHA-512-verified JAR using CFR 0.152, then rebuilt against the original source. Database transaction recovery was checked against the bytecode and the original DAO. The restored baseline and version 2 changes are separate commits. Decompiled third-party libraries are not included in source.

Dependency versions are pinned. The Bukkit/Spigot and Velocity APIs remain compatibility baselines; loading and actual behaviour on the newer runtimes above were checked separately.

## Open-source release checks

The project uses GPL-3.0-only for its own source. `scripts/check-artifact.py` verifies that the packaged binary contains the project license and third-party notices. `scripts/package-source.py` packages the exact committed source plus the bundled libraries' corresponding source JARs.

Gitleaks scans commit history in CI. The sole allowlist is scoped to the deterministic public integration-test token in its test file. Existing history and previously published Actions logs were checked in preparation for public release; the scanner reported no real credential findings.
