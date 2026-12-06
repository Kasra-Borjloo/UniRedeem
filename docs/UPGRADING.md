# Upgrading and recovery

1. Stop all UniRedeem instances sharing a database. Do not mix 1.x and 2.x claim processors on the same live network.
2. Keep an independent backup of the plugin folder and database. Use your normal database/hosting backup for MySQL if you need full server-level recovery.
3. Replace the old JAR with the new one; keep exactly one UniRedeem JAR per server.
4. Keep `database.db`, `config.yml` and `messages.yml` in place. Start the updated instances.
5. Check `/uniredeemadmin doctor`, an existing code and a sample claim.

Version 2 automatically detects legacy 1.0.x/1.1.0 tables, writes a pre-migration backup and adds columns/tables without resetting counters, codes, UUIDs, commands, expiry or history. Schema changes are repeatable. A newer unsupported schema is rejected. Migration failures stop initialisation rather than silently creating a new empty database.

SQLite backups use `VACUUM INTO` for a consistent complete database snapshot. MySQL backups export UniRedeem rows from one repeatable-read transaction to JSON; these are data exports, not a replacement for a native MySQL server backup. Backups and exported code lists contain private server data and should stay in the plugin data folder.

Configuration and message files are not overwritten. New options have defaults. To enable an optional feature in an existing install, add only that feature's settings from the bundled defaults.

The `instance-id.txt` file identifies a reward inbox. Preserve it when replacing the JAR or moving that server. Give separate server instances separate data folders; do not copy this identity to another active instance.

## HTTP API change

Existing unsafe default tokens no longer enable the API. Supply a unique token of at least 32 characters and use `Authorization: Bearer ...`; query-string authentication was removed. The default bind address is loopback. Keep the API private or place it behind your HTTPS reverse proxy for remote access.

## Recovery

Stop the server/network before restoring data. For SQLite, replace `database.db` with the selected backup while the plugin is stopped. For MySQL, restore the hosting/native database snapshot or import the JSON data export into the matching schema using your database tooling. Restore the matching plugin JAR and configuration backup together.

Downgrading is not the same as a supported forward upgrade. Never run an older JAR against data from a newer release without its matching backup. Pending or uncertain actions should be inspected before retrying to avoid duplicate external rewards.
