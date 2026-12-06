# UniRedeem 2

Open source under [GPL-3.0-only](LICENSE). [Report a bug](https://github.com/Kasra-Borjloo/UniRedeem/issues) · [Contribute](CONTRIBUTING.md) · [Security policy](SECURITY.md).

Redeem codes for Minecraft servers and networks. One universal JAR for Bukkit/Paper, Folia, BungeeCord and Velocity.

## Start here

1. Stop the server and put **one** `uniredeem-universal-2.0.0.jar` in `plugins/`.
2. Keep the existing `plugins/UniRedeem/` folder, database, config and messages.
3. Start the server. Existing 1.0.x and 1.1.0 databases are backed up and migrated automatically.
4. On Bukkit/Paper, run `/uniredeemadmin` to open the management menu. Players keep using `/redeem <code>`.

No database setup is needed: SQLite is the default. Daily rewards, IP restrictions, Discord webhooks and the HTTP API are optional and disabled by default.

A quick example:

```text
/uniredeemadmin generate WELCOME 100 1 86400 none [CONSOLE] give %player_name% diamond 5
/uniredeemadmin describe WELCOME Five diamonds
/redeem preview WELCOME
/redeem WELCOME
```

Admins need `uniredeem.admin`. `uniredeem.update` controls update notifications; Bukkit operators receive both by default.

## What version 2 adds

- A paginated, searchable management menu with code details, pause/resume, expiry extension and revoke confirmation.
- Optional campaigns to group and pause/resume related codes.
- Reusable reward templates, restricted-code cloning, personal UUID codes, scheduled starts and server restrictions.
- A durable reward inbox, claim history and optional daily rewards with UTC daily streaks.
- Safe insert-only code generation and transactional global, player and IP limits across network instances.
- Reward previews that describe rewards without exposing console commands.
- Statistics, CSV code exports, backups and a diagnostics command.
- Modrinth update detection, clickable admin notifications, checksum verification and staged installation.
- The existing REST endpoints plus v2 statistics, history, inbox, templates and pause/resume endpoints.

All 1.1.0 features have been restored to source: batch generation, tab completion, Discord webhooks, IP limits, sounds and titles.

## Updates

The plugin checks compatible **stable** releases on Modrinth. An authorised admin can click the chat notification or use:

```text
/uniredeemadmin update check
/uniredeemadmin update install
```

Files are downloaded only from this project's Modrinth CDN path, checked against SHA-512 and staged after backing up the plugin and database. The running plugin is never hot-swapped.

**Bukkit/Paper/Folia:** restart normally; the server's update directory applies the staged JAR.

**BungeeCord/Velocity:** use the supplied [PowerShell](scripts/start-uniredeem.ps1) or [shell](scripts/start-uniredeem.sh) launcher from the server directory. It applies the verified pending file before starting Java. Set this up once; subsequent updates are staged from chat. Other hosting launchers require replacing the JAR while the proxy is stopped.

## Player commands

| Command | Purpose |
| --- | --- |
| `/redeem <code>` | Claim a code |
| `/redeem preview <code>` | See a description and availability without consuming it |
| `/redeem inbox` | Check and deliver waiting rewards on this server |
| `/redeem history` | See recent claims |
| `/redeem daily` | Claim the optional daily reward |

## Compatibility

The Bukkit adapter retains the 1.13 API baseline and uses Folia owning schedulers when present. Newer server releases use their required Java runtime; Paper 26.x and current Velocity require Java 25. Universal builds use JDK 17+; a newer server can run the lower-bytecode plugin.

See [validation and compatibility](docs/VALIDATION.md) for what has actually been exercised. API compatibility is not a claim that every historical Minecraft/server/JVM combination has been tested.

## Documentation

- [Optional administration, campaigns and templates](docs/COMMANDS.md)
- [Upgrade and recovery](docs/UPGRADING.md)
- [HTTP API](docs/API.md)
- [Building and validation](docs/VALIDATION.md)

Developed by the Univolve team. [Modrinth project](https://modrinth.com/plugin/uniredeem).

## License and source

UniRedeem's own source is licensed under GNU GPL version 3 only (`GPL-3.0-only`). See [LICENSE](LICENSE). Bundled dependencies retain their own terms; see [third-party notices](THIRD_PARTY_NOTICES.md).

Release downloads provide a matching source archive, including build scripts and the exact source JARs of the bundled libraries. The canonical repository is [Kasra-Borjloo/UniRedeem](https://github.com/Kasra-Borjloo/UniRedeem).
