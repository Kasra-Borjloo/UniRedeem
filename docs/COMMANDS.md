# Optional administration

The GUI is the normal Bukkit/Paper management entry point: `/uniredeemadmin`. Use `/uniredeemadmin gui <text>` to filter by code or campaign. Click a code for details. Revoking asks for confirmation; pause/resume keeps the code and history.

All commands below require `uniredeem.admin`. The same commands work on proxies, where inventory menus are unavailable.

## Existing commands

```text
/uniredeemadmin generate <code> <global-limit> <player-limit> <duration-seconds> <permission|none> <commands...>
/uniredeemadmin generatebatch <count> <prefix|none> <global-limit> <player-limit> <duration-seconds> <permission|none> <commands...>
/uniredeemadmin list
/uniredeemadmin revoke <code>
/uniredeemadmin reload
```

Use `0` for an unlimited global/player limit or no expiry. Batch sizes are 1–1000; commands are separated with `;`. Prefixes remain `[CONSOLE]`, `[PLAYER]` and `[PROXY]`. On a proxy, console commands execute on the proxy, not a backend. Backend command execution must be configured on that backend.

Reload updates configuration and the HTTP listener. Storage changes require a restart so active claims never race a replaced connection pool.

## Handy actions

```text
/uniredeemadmin info WELCOME
/uniredeemadmin describe WELCOME Five diamonds
/uniredeemadmin pause WELCOME
/uniredeemadmin resume WELCOME
/uniredeemadmin extend WELCOME 86400
/uniredeemadmin clone WELCOME NEW-WELCOME
/uniredeemadmin stats
/uniredeemadmin export
/uniredeemadmin backup
/uniredeemadmin doctor
```

Extending uses the existing expiry or the current time, whichever is later. Cloning keeps restrictions and the original expiry, with zero uses for the new code. Deleting a code never deletes claim history or rewards already accepted.

## Reusable templates

```text
/uniredeemadmin template save welcome WELCOME
/uniredeemadmin template
/uniredeemadmin create NEWCODE welcome
```

Templates copy reward commands, limits, permission, preview and campaign. A code created from a template starts with zero uses and no expiry; use `extend` if it should expire. Personal UUID/server restrictions are properties of individual codes, not reward templates.

## Campaigns and restrictions

```text
/uniredeemadmin campaign summer assign WELCOME
/uniredeemadmin campaign summer pause
/uniredeemadmin campaign summer resume
/uniredeemadmin schedule WELCOME 2027-01-01T00:00:00Z
/uniredeemadmin scope WELCOME survival
/uniredeemadmin recipient WELCOME <player-uuid>
```

`scope` uses the destination instance's `server-name`. Use `any` to remove server or recipient restrictions. Campaigns group existing codes; each code keeps its own limits. Restrictions are checked in the same transaction that reserves the claim.

## Reward inbox

Claims reserve usage and save individual reward actions atomically. Actions run in order. Disconnected players keep pending actions and can use `/redeem inbox` after returning. In a network, an inbox belongs to the instance that accepted the claim; return to that instance to deliver it.

Arbitrary console commands cannot be made exactly-once across a JVM crash. A command interrupted during execution becomes `UNCERTAIN`; later actions in that claim wait. Staff should inspect the actual reward before using:

```text
/uniredeemadmin history <player-uuid>
/uniredeemadmin retry <delivery-uuid> confirm
```

Retry is deliberately explicit: an uncertain command might already have executed. Automatic replay could duplicate currency or ranks.

## Daily rewards

Optional settings in `config.yml`:

```yaml
daily:
  enabled: true
  commands:
    - "[CONSOLE] give %player_name% diamond 1"
```

Days reset at 00:00 UTC. Each player gets one claim per UTC day. Streaks use saved claim history and survive restarts. Configure daily rewards on the backend if their commands need backend plugins.
