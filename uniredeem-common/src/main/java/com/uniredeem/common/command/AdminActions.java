// SPDX-License-Identifier: GPL-3.0-only
// Copyright (c) 2026 UniRedeem contributors

package com.uniredeem.common.command;

import com.google.gson.Gson;
import com.uniredeem.common.UniRedeemPlugin;
import com.uniredeem.common.database.DatabaseManager;
import com.uniredeem.common.manager.RedeemManager;
import com.uniredeem.common.model.RedeemCode;
import com.uniredeem.common.runtime.PluginRuntime;
import java.time.Instant;
import java.util.*;
import java.util.function.Consumer;

/** Platform-independent management actions. Adapters check permission and marshal replies. */
public final class AdminActions {
  public static final List<String> COMMANDS =
      Collections.unmodifiableList(
          Arrays.asList(
              "describe",
              "info",
              "stats",
              "pause",
              "resume",
              "campaign",
              "template",
              "create",
              "clone",
              "extend",
              "schedule",
              "scope",
              "recipient",
              "export",
              "backup",
              "update",
              "retry",
              "history",
              "doctor"));

  public static boolean handle(UniRedeemPlugin plugin, String[] args, Consumer<String> send) {
    if (args.length == 0 || !COMMANDS.contains(args[0].toLowerCase(Locale.ROOT))) return false;
    plugin.runTaskAsync(
        () -> {
          try {
            execute(plugin, args, send);
          } catch (Exception e) {
            send.accept(
                "&c"
                    + (e instanceof IllegalArgumentException
                        ? e.getMessage()
                        : "Operation failed; check the server log."));
            if (!(e instanceof IllegalArgumentException))
              plugin.getLogger().log(java.util.logging.Level.WARNING, "Admin action failed", e);
          }
        });
    return true;
  }

  private static void need(String[] args, int count, String usage) {
    if (args.length < count) throw new IllegalArgumentException("Usage: /uniredeemadmin " + usage);
  }

  private static RedeemCode code(DatabaseManager db, String value) {
    RedeemCode c = db.getRedeemCode(value);
    if (c == null) throw new IllegalArgumentException("Code not found");
    return c;
  }

  private static String label(String value) {
    if (!value.matches("[A-Za-z0-9_.-]{1,64}"))
      throw new IllegalArgumentException("Use 1-64 letters, digits, dots, underscores or hyphens");
    return value;
  }

  private static void execute(UniRedeemPlugin plugin, String[] a, Consumer<String> send)
      throws Exception {
    DatabaseManager db = plugin.getDatabaseManager();
    RedeemManager manager = plugin.getRedeemManager();
    String action = a[0].toLowerCase(Locale.ROOT);
    switch (action) {
      case "describe":
        need(a, 3, "describe <code> <reward description>");
        code(db, a[1]);
        String description = String.join(" ", Arrays.copyOfRange(a, 2, a.length));
        if (description.length() > 512)
          throw new IllegalArgumentException("Description must be at most 512 characters");
        db.edit(a[1], "preview", description);
        send.accept("&aReward preview saved.");
        return;
      case "info":
        need(a, 2, "info <code>");
        RedeemCode c = code(db, a[1]);
        send.accept(
            "&6"
                + c.getCode()
                + " &7| "
                + c.getCurrentGlobalUses()
                + "/"
                + (c.getMaxGlobalUses() == 0 ? "unlimited" : c.getMaxGlobalUses())
                + " uses | "
                + (c.isPaused() ? "paused" : c.isExpired() ? "expired" : "active"));
        send.accept(
            "&7Campaign: "
                + c.getCampaign()
                + " | Server: "
                + (c.getServerScope().isEmpty() ? "any" : c.getServerScope())
                + " | Reward actions: "
                + c.getCommands().size());
        return;
      case "stats":
        Map<String, Object> stats = db.stats();
        send.accept(
            "&6UniRedeem &7| Codes: &f"
                + stats.get("codes")
                + " &7| Claims: &f"
                + stats.get("logs")
                + " &7| Reward records: &f"
                + stats.get("deliveries"));
        return;
      case "pause":
      case "resume":
        need(a, 2, action + " <code>");
        code(db, a[1]);
        db.setPaused(a[1], action.equals("pause"));
        send.accept("&aCode " + a[1] + " " + (action.equals("pause") ? "paused" : "resumed"));
        return;
      case "campaign":
        need(a, 3, "campaign <name> <pause|resume|assign> [code]");
        label(a[1]);
        if (a[2].equalsIgnoreCase("assign")) {
          need(a, 4, "campaign <name> assign <code>");
          code(db, a[3]);
          db.edit(a[3], "campaign", a[1]);
          send.accept("&aCode added to campaign " + a[1]);
        } else if (a[2].equalsIgnoreCase("pause") || a[2].equalsIgnoreCase("resume"))
          send.accept(
              "&aUpdated "
                  + db.pauseCampaign(a[1], a[2].equalsIgnoreCase("pause"))
                  + " campaign codes.");
        else throw new IllegalArgumentException("Choose pause, resume or assign");
        return;
      case "template":
        if (a.length == 1) {
          send.accept("&6Templates: &f" + String.join(", ", db.templates()));
          return;
        }
        need(a, 4, "template save <name> <existing-code>");
        if (!a[1].equalsIgnoreCase("save"))
          throw new IllegalArgumentException("Use template save <name> <code>");
        if (db.getTemplate(a[2]) != null)
          throw new IllegalArgumentException("Template already exists; choose a different name");
        db.saveTemplate(label(a[2]), code(db, a[3]));
        send.accept("&aTemplate saved. Use /uniredeemadmin create <code> " + a[2]);
        return;
      case "create":
        need(a, 3, "create <code> <template>");
        send.accept(
            manager.fromTemplate(a[2], a[1]) != null
                ? "&aCode created from template"
                : "&cThat code already exists");
        return;
      case "clone":
        need(a, 3, "clone <source-code> <new-code>");
        RedeemCode copy = manager.cloneCode(a[1], a[2]);
        if (copy == null) throw new IllegalArgumentException("That code already exists");
        send.accept("&aCode cloned with a fresh usage count.");
        return;
      case "extend":
        need(a, 3, "extend <code> <seconds>");
        RedeemCode current = code(db, a[1]);
        long seconds = Long.parseLong(a[2]);
        if (seconds <= 0) throw new IllegalArgumentException("Seconds must be positive");
        long expiry =
            Math.addExact(
                Math.max(System.currentTimeMillis(), current.getExpiryTime()),
                Math.multiplyExact(seconds, 1000));
        db.edit(a[1], "expiry_time", expiry);
        send.accept("&aExpiry extended; usage and history preserved.");
        return;
      case "schedule":
        need(a, 3, "schedule <code> <ISO-8601-UTC-time>");
        code(db, a[1]);
        db.edit(a[1], "starts_at", Instant.parse(a[2]).toEpochMilli());
        send.accept("&aStart time saved.");
        return;
      case "scope":
        need(a, 3, "scope <code> <server-name|any>");
        code(db, a[1]);
        db.edit(a[1], "server_scope", a[2].equalsIgnoreCase("any") ? "" : label(a[2]));
        send.accept("&aServer restriction saved.");
        return;
      case "recipient":
        need(a, 3, "recipient <code> <player-uuid|any>");
        code(db, a[1]);
        db.edit(
            a[1],
            "recipient",
            a[2].equalsIgnoreCase("any") ? "" : UUID.fromString(a[2]).toString());
        send.accept("&aRecipient saved.");
        return;
      case "export":
        send.accept("&aSaved exports/" + db.exportCodes().getFileName());
        return;
      case "backup":
        send.accept("&aSaved backups/" + db.backup().getFileName());
        return;
      case "history":
        need(a, 2, "history <player-uuid>");
        send.accept(
            "&6Recent claims: &f" + new Gson().toJson(db.history(UUID.fromString(a[1]), 10)));
        return;
      case "retry":
        need(a, 3, "retry <delivery-uuid> confirm");
        if (!a[2].equals("confirm"))
          throw new IllegalArgumentException(
              "Inspect delivery first: retry can repeat an already executed command. Add confirm to"
                  + " proceed.");
        send.accept(
            db.retryDelivery(UUID.fromString(a[1]).toString())
                ? "&aDelivery queued. Player can use /redeem inbox."
                : "&cDelivery not found or not retryable.");
        return;
      case "doctor":
        send.accept(
            "&aUniRedeem "
                + plugin.getPluginVersion()
                + " | "
                + plugin.getPlatform()
                + " | Java "
                + System.getProperty("java.version"));
        send.accept(
            "&7Database schema: "
                + db.stats().get("schemaVersion")
                + " | Pending and uncertain delivery states are retained on restart.");
        send.accept("&7Updates: " + PluginRuntime.get(plugin).updates().status());
        return;
      case "update":
        String mode = a.length > 1 ? a[1] : "check";
        if (mode.equalsIgnoreCase("check")) {
          PluginRuntime.get(plugin).updates().check();
          send.accept("&6" + PluginRuntime.get(plugin).updates().status());
        } else if (mode.equalsIgnoreCase("install")) {
          send.accept("&7Downloading and verifying the compatible release...");
          send.accept("&a" + PluginRuntime.get(plugin).updates().stage());
        } else throw new IllegalArgumentException("Use update check or update install");
        return;
      default:
        throw new IllegalArgumentException("Unknown action");
    }
  }
}
