// SPDX-License-Identifier: GPL-3.0-only
// Copyright (c) 2026 UniRedeem contributors

package com.uniredeem.bungee.command;

import com.uniredeem.bungee.BungeeUniRedeem;
import com.uniredeem.common.model.RedeemCode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.stream.Collectors;
import net.md_5.bungee.api.CommandSender;
import net.md_5.bungee.api.plugin.Command;
import net.md_5.bungee.api.plugin.TabExecutor;

public class BungeeUniRedeemAdminCommand extends Command implements TabExecutor {
  private final BungeeUniRedeem plugin;

  public BungeeUniRedeemAdminCommand(BungeeUniRedeem plugin) {
    super("uniredeemadmin", "uniredeem.admin", new String[0]);
    this.plugin = plugin;
  }

  public void execute(CommandSender sender, String[] args) {
    if (com.uniredeem.common.command.AdminActions.handle(
        plugin, args, text -> sender.sendMessage(plugin.colorize(text)))) return;
    String prefix = this.plugin.colorize(this.plugin.getMessage("prefix", ""));
    if (args.length == 0 || args[0].equalsIgnoreCase("help")) {
      sender.sendMessage(this.plugin.colorize("&e&l=== UniRedeem Admin Commands ==="));
      sender.sendMessage(
          this.plugin.colorize("&6/uniredeemadmin list &7- List all registered codes."));
      sender.sendMessage(
          this.plugin.colorize(
              "&6/uniredeemadmin generate &e<code> <maxGlobal> <maxPerPlayer> <durationSec>"
                  + " <perm|none> <commands...>"));
      sender.sendMessage(
          this.plugin.colorize(
              "&6/uniredeemadmin generatebatch &e<count> <prefix|none> <maxGlobal> <maxPerPlayer>"
                  + " <durationSec> <perm|none> <commands...>"));
      sender.sendMessage(
          this.plugin.colorize("&6/uniredeemadmin revoke &e<code> &7- Revoke an existing code."));
      sender.sendMessage(
          this.plugin.colorize(
              "&6/uniredeemadmin reload &7- Reload config and database connection."));
      return;
    }
    String sub = args[0].toLowerCase();
    if (sub.equals("list")) {
      this.plugin.runTaskAsync(
          () -> {
            List<RedeemCode> codes = this.plugin.getDatabaseManager().getAllCodes();
            sender.sendMessage(
                this.plugin.colorize("&6&l=== Active Redeem Codes (" + codes.size() + ") ==="));
            if (codes.isEmpty()) {
              sender.sendMessage(this.plugin.colorize("&7No codes registered in database."));
              return;
            }
            for (RedeemCode c : codes) {
              String expiryStr =
                  c.getExpiryTime() == -1L ? "Never" : new Date(c.getExpiryTime()).toString();
              sender.sendMessage(
                  this.plugin.colorize(
                      "&e- &b"
                          + c.getCode()
                          + " &7(Uses: &f"
                          + c.getCurrentGlobalUses()
                          + "/"
                          + (c.getMaxGlobalUses() <= 0
                              ? "\u221e"
                              : Integer.valueOf(c.getMaxGlobalUses()))
                          + "&7, Exp: &f"
                          + expiryStr
                          + "&7)"));
            }
          });
      return;
    }
    if (sub.equals("reload")) {
      this.plugin.runTaskAsync(
          () -> {
            try {
              this.plugin.reloadServices();
              sender.sendMessage(
                  prefix
                      + this.plugin.colorize(
                          this.plugin.getMessage(
                              "reload-success",
                              "&aPlugin configuration and database connection reloaded"
                                  + " successfully!")));
            } catch (Exception e) {
              sender.sendMessage(
                  prefix + this.plugin.colorize("&cError reloading plugin: " + e.getMessage()));
            }
          });
      return;
    }
    if (sub.equals("revoke")) {
      if (args.length < 2) {
        sender.sendMessage(prefix + this.plugin.colorize("&cUsage: /uniredeemadmin revoke <code>"));
        return;
      }
      String codeVal = args[1].trim();
      this.plugin.runTaskAsync(
          () -> {
            boolean success = this.plugin.getRedeemManager().revokeCode(codeVal);
            if (success) {
              sender.sendMessage(
                  prefix
                      + this.plugin.colorize(
                          this.plugin
                              .getMessage(
                                  "code-revoked", "&aCode &e%redeem_code% &ahas been revoked.")
                              .replace("%redeem_code%", codeVal)));
            } else {
              sender.sendMessage(
                  prefix
                      + this.plugin.colorize(
                          this.plugin.getMessage(
                              "revocation-failed", "&cFailed to revoke code. Does it exist?")));
            }
          });
      return;
    }
    if (sub.equals("generatebatch")) {
      long duration;
      int maxPerPlayer;
      int maxGlobal;
      int count;
      if (args.length < 8) {
        sender.sendMessage(
            prefix
                + this.plugin.colorize(
                    "&cUsage: /uniredeemadmin generatebatch <count> <prefix|none> <maxGlobalUses>"
                        + " <maxUsesPerPlayer> <durationSeconds> <permission|none> <commands...>"));
        sender.sendMessage(
            prefix
                + this.plugin.colorize(
                    "&7Example: /uniredeemadmin generatebatch 20 PROMO 1 1 86400 none [CONSOLE]"
                        + " alert %player_name% got a gift"));
        return;
      }
      try {
        count = Integer.parseInt(args[1]);
        maxGlobal = Integer.parseInt(args[3]);
        maxPerPlayer = Integer.parseInt(args[4]);
        duration = Long.parseLong(args[5]);
      } catch (NumberFormatException e) {
        sender.sendMessage(
            prefix
                + this.plugin.colorize(
                    "&cError: count, maxGlobalUses, maxUsesPerPlayer, and durationSeconds must be"
                        + " numbers."));
        return;
      }
      String prefixArg = args[2].equalsIgnoreCase("none") ? "" : args[2].trim();
      String permission = args[6].equalsIgnoreCase("none") ? "" : args[6].trim();
      StringBuilder sb = new StringBuilder();
      for (int i = 7; i < args.length; ++i) {
        sb.append(args[i]).append(" ");
      }
      String cmdsString = sb.toString().trim();
      String[] splitCmds = cmdsString.split(";");
      ArrayList<String> commands = new ArrayList<String>();
      for (String cmd : splitCmds) {
        String clean = cmd.trim();
        if (clean.isEmpty()) continue;
        commands.add(clean);
      }
      try {
        if (count < 1 || count > 1000)
          throw new IllegalArgumentException("Batch size must be 1-1000");
        com.uniredeem.common.manager.RedeemManager.validate(
            prefixArg.isEmpty() ? "XXXXXXXXXXXX" : prefixArg + "-XXXXXXXXXXXX",
            maxGlobal,
            maxPerPlayer,
            duration,
            permission,
            commands);
      } catch (RuntimeException e) {
        sender.sendMessage(plugin.colorize("&c" + e.getMessage()));
        return;
      }
      this.plugin.runTaskAsync(
          () -> {
            List<String> generated =
                this.plugin
                    .getRedeemManager()
                    .generateBatch(
                        count, prefixArg, maxGlobal, maxPerPlayer, duration, permission, commands);
            sender.sendMessage(
                prefix
                    + this.plugin.colorize(
                        "&aGenerated &e" + generated.size() + " &abatch codes!"));
            if (generated.size() <= 10) {
              for (String code : generated) {
                sender.sendMessage(this.plugin.colorize("&7- &e" + code));
              }
            } else {
              sender.sendMessage(
                  this.plugin.colorize(
                      "&7First few: &e"
                          + String.join((CharSequence) ", ", generated.subList(0, 5))
                          + "..."));
            }
          });
      return;
    }
    if (sub.equals("generate")) {
      long duration;
      int maxPerPlayer;
      int maxGlobal;
      if (args.length < 7) {
        sender.sendMessage(
            prefix
                + this.plugin.colorize(
                    "&cUsage: /uniredeemadmin generate <code> <maxGlobalUses> <maxUsesPerPlayer>"
                        + " <durationSeconds> <permission|none> <commands...>"));
        sender.sendMessage(
            prefix
                + this.plugin.colorize(
                    "&7Example: /uniredeemadmin generate VIP 50 1 86400 none [CONSOLE] alert"
                        + " %player_name% got VIP"));
        return;
      }
      String codeVal = args[1].trim();
      try {
        maxGlobal = Integer.parseInt(args[2]);
        maxPerPlayer = Integer.parseInt(args[3]);
        duration = Long.parseLong(args[4]);
      } catch (NumberFormatException e) {
        sender.sendMessage(
            prefix
                + this.plugin.colorize(
                    "&cError: maxGlobalUses, maxUsesPerPlayer, and durationSeconds must be"
                        + " numbers."));
        return;
      }
      String permission = args[5].equalsIgnoreCase("none") ? "" : args[5].trim();
      StringBuilder sb = new StringBuilder();
      for (int i = 6; i < args.length; ++i) {
        sb.append(args[i]).append(" ");
      }
      String cmdsString = sb.toString().trim();
      String[] splitCmds = cmdsString.split(";");
      ArrayList<String> commands = new ArrayList<String>();
      for (String cmd : splitCmds) {
        String clean = cmd.trim();
        if (clean.isEmpty()) continue;
        commands.add(clean);
      }
      try {
        com.uniredeem.common.manager.RedeemManager.validate(
            codeVal, maxGlobal, maxPerPlayer, duration, permission, commands);
      } catch (RuntimeException e) {
        sender.sendMessage(plugin.colorize("&c" + e.getMessage()));
        return;
      }
      this.plugin.runTaskAsync(
          () -> {
            if (this.plugin.getDatabaseManager().getRedeemCode(codeVal) != null) {
              sender.sendMessage(
                  prefix
                      + this.plugin.colorize(
                          this.plugin.getMessage(
                              "code-already-exists",
                              "&cThat code already exists in the database!")));
              return;
            }
            RedeemCode generated =
                this.plugin
                    .getRedeemManager()
                    .generateCode(codeVal, maxGlobal, maxPerPlayer, duration, permission, commands);
            if (generated != null) {
              String expiryStr =
                  generated.getExpiryTime() == -1L
                      ? "Never"
                      : new Date(generated.getExpiryTime()).toString();
              sender.sendMessage(
                  prefix
                      + this.plugin.colorize(
                          this.plugin
                              .getMessage(
                                  "code-generated",
                                  "&aCode &e%redeem_code% &agenerated successfully! Expiry:"
                                      + " &e%code_expiry_date%&a.")
                              .replace("%redeem_code%", generated.getCode())
                              .replace("%code_expiry_date%", expiryStr)));
            } else {
              sender.sendMessage(
                  prefix
                      + this.plugin.colorize(
                          this.plugin.getMessage(
                              "generation-failed",
                              "&cFailed to generate redeem code. Check console for details.")));
            }
          });
      return;
    }
    sender.sendMessage(
        prefix
            + this.plugin.colorize(
                "&cUnknown subcommand. Type &e/uniredeemadmin help &cfor help."));
  }

  public Iterable<String> onTabComplete(CommandSender sender, String[] args) {
    if (!sender.hasPermission("uniredeem.admin")) {
      return Collections.emptyList();
    }
    if (args.length == 1) {
      List<String> subs =
          Arrays.asList(
              "help",
              "create",
              "info",
              "stats",
              "pause",
              "resume",
              "template",
              "campaign",
              "update",
              "reload",
              "list",
              "generate",
              "generatebatch",
              "revoke");
      return subs.stream()
          .filter(s -> s.toLowerCase().startsWith(args[0].toLowerCase()))
          .collect(Collectors.toList());
    }
    String sub = args[0].toLowerCase();
    if (sub.equals("revoke") && args.length == 2) {
      List<String> codes =
          this.plugin.getDatabaseManager().getAllCodes().stream()
              .map(RedeemCode::getCode)
              .collect(Collectors.toList());
      return codes.stream()
          .filter(s -> s.toLowerCase().startsWith(args[1].toLowerCase()))
          .collect(Collectors.toList());
    }
    if (sub.equals("generate")) {
      if (args.length == 2) {
        return Collections.singletonList("<code>");
      }
      if (args.length == 3) {
        return Collections.singletonList("<maxGlobalUses>");
      }
      if (args.length == 4) {
        return Collections.singletonList("<maxUsesPerPlayer>");
      }
      if (args.length == 5) {
        return Collections.singletonList("<durationSeconds>");
      }
      if (args.length == 6) {
        return Arrays.asList("none", "uniredeem.claim");
      }
      if (args.length == 7) {
        return Arrays.asList("[CONSOLE] alert %player_name% claimed a code");
      }
    }
    if (sub.equals("generatebatch")) {
      if (args.length == 2) {
        return Arrays.asList("10", "25", "50", "100");
      }
      if (args.length == 3) {
        return Arrays.asList("PROMO", "GIVEAWAY", "VIP", "none");
      }
      if (args.length == 4) {
        return Collections.singletonList("<maxGlobalUses>");
      }
      if (args.length == 5) {
        return Collections.singletonList("<maxUsesPerPlayer>");
      }
      if (args.length == 6) {
        return Collections.singletonList("<durationSeconds>");
      }
      if (args.length == 7) {
        return Arrays.asList("none", "uniredeem.claim");
      }
      if (args.length == 8) {
        return Arrays.asList("[CONSOLE] alert %player_name% won a prize!");
      }
    }
    return Collections.emptyList();
  }
}
