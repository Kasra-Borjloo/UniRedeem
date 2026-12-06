// SPDX-License-Identifier: GPL-3.0-only
// Copyright (c) 2026 UniRedeem contributors

package com.uniredeem.bungee.command;

import com.uniredeem.bungee.BungeeUniRedeem;
import com.uniredeem.common.manager.RedemptionResult;
import com.uniredeem.common.model.RedeemCode;
import com.uniredeem.common.placeholder.PlaceholderParser;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import net.md_5.bungee.api.CommandSender;
import net.md_5.bungee.api.connection.ProxiedPlayer;
import net.md_5.bungee.api.plugin.Command;
import net.md_5.bungee.api.plugin.TabExecutor;

public class BungeeRedeemCommand extends Command implements TabExecutor {
  private final BungeeUniRedeem plugin;

  public BungeeRedeemCommand(BungeeUniRedeem plugin) {
    super("redeem");
    this.plugin = plugin;
  }

  public void execute(CommandSender sender, String[] args) {
    if (!(sender instanceof ProxiedPlayer)) {
      sender.sendMessage(
          this.plugin.colorize(
              this.plugin.getMessage("prefix", "")
                  + this.plugin.getMessage("player-only", "&cOnly players can run this command!")));
      return;
    }
    ProxiedPlayer player = (ProxiedPlayer) sender;
    if (args.length == 0) {
      player.sendMessage(
          this.plugin.colorize(
              this.plugin.getMessage("prefix", "")
                  + this.plugin.getMessage("redeem-usage", "&cUsage: /redeem <code>")));
      return;
    }
    if (com.uniredeem.common.command.PlayerActions.handle(
        plugin, player.getUniqueId(), args, text -> player.sendMessage(plugin.colorize(text))))
      return;
    String sub = args[0].trim();
    String lowerSub = sub.toLowerCase();
    if (lowerSub.equals("help")) {
      player.sendMessage(this.plugin.colorize("&e&l=== UniRedeem Player Help ==="));
      player.sendMessage(this.plugin.colorize("&b/redeem <code> &7- Claim a redeem code."));
      player.sendMessage(this.plugin.colorize("&b/redeem help &7- Show this help menu."));
      if (player.hasPermission("uniredeem.admin")) {
        player.sendMessage(
            this.plugin.colorize("&c/redeem reload &7- Reload plugin configurations (Admin)."));
      }
      return;
    }
    if (lowerSub.equals("reload")) {
      if (!player.hasPermission("uniredeem.admin")) {
        this.redeemCodeAsync(player, sub);
        return;
      }
      this.plugin.runTaskAsync(
          () -> {
            try {
              this.plugin.reloadServices();
              String prefix = this.plugin.colorize(this.plugin.getMessage("prefix", ""));
              player.sendMessage(
                  prefix
                      + this.plugin.colorize(
                          this.plugin.getMessage(
                              "reload-success",
                              "&aPlugin configuration and database connection reloaded"
                                  + " successfully!")));
            } catch (Exception e) {
              player.sendMessage(
                  this.plugin.colorize("&cError reloading plugin: " + e.getMessage()));
            }
          });
      return;
    }
    this.redeemCodeAsync(player, sub);
  }

  private void redeemCodeAsync(ProxiedPlayer player, String codeVal) {
    this.plugin.runTaskAsync(
        () -> {
          com.uniredeem.common.model.Claim outcome =
              plugin.getRedeemManager().redeemDetailed(player.getUniqueId(), codeVal);
          RedeemCode code = outcome.code;
          RedemptionResult result = outcome.result;
          String prefix = this.plugin.colorize(this.plugin.getMessage("prefix", ""));
          switch (result) {
            case SUCCESS:
              {
                List<String> successLines = this.plugin.getMessageList("redeem-success");
                for (String line : successLines) {
                  String parsed =
                      PlaceholderParser.parse(line, this.plugin, player.getUniqueId(), code);
                  player.sendMessage(this.plugin.colorize(parsed));
                }
                break;
              }
            case CODE_PAUSED:
            case NOT_STARTED:
            case WRONG_SERVER:
            case WRONG_RECIPIENT:
            case PLAYER_OFFLINE:
              player.sendMessage(plugin.colorize("&cCode unavailable: " + result));
              break;
            case COOLDOWN_ACTIVE:
              {
                player.sendMessage(
                    prefix
                        + this.plugin.colorize(
                            this.plugin.getMessage(
                                "cooldown-active",
                                "&cPlease wait a few seconds before redeeming another code!")));
                break;
              }
            case IP_LIMIT_REACHED:
              {
                player.sendMessage(
                    prefix
                        + this.plugin.colorize(
                            this.plugin.getMessage(
                                "ip-limit-reached",
                                "&cThe maximum redemptions for your IP address has been"
                                    + " reached.")));
                break;
              }
            case CODE_NOT_FOUND:
              {
                player.sendMessage(
                    prefix
                        + this.plugin.colorize(
                            this.plugin.getMessage(
                                "code-not-found", "&cThe redeem code you entered is invalid.")));
                break;
              }
            case CODE_EXPIRED:
              {
                player.sendMessage(
                    prefix
                        + this.plugin.colorize(
                            this.plugin.getMessage(
                                "code-expired", "&cThis redeem code has expired.")));
                break;
              }
            case GLOBAL_LIMIT_REACHED:
              {
                player.sendMessage(
                    prefix
                        + this.plugin.colorize(
                            this.plugin.getMessage(
                                "global-limit-reached",
                                "&cThis redeem code has reached its maximum global uses limit.")));
                break;
              }
            case PLAYER_LIMIT_REACHED:
              {
                player.sendMessage(
                    prefix
                        + this.plugin.colorize(
                            this.plugin.getMessage(
                                "player-limit-reached",
                                "&cYou have already redeemed this code the maximum number of times"
                                    + " allowed.")));
                break;
              }
            case NO_PERMISSION:
              {
                player.sendMessage(
                    prefix
                        + this.plugin.colorize(
                            this.plugin.getMessage(
                                "no-permission",
                                "&cYou do not have permission to claim this code.")));
                break;
              }
            case DATABASE_ERROR:
              {
                player.sendMessage(
                    prefix
                        + this.plugin.colorize(
                            this.plugin.getMessage(
                                "database-error",
                                "&cAn error occurred while communicating with the database.")));
              }
          }
        });
  }

  public Iterable<String> onTabComplete(CommandSender sender, String[] args) {
    if (args.length == 1) {
      ArrayList<String> subs = new ArrayList<String>();
      subs.add("help");
      if (sender.hasPermission("uniredeem.admin")) {
        subs.add("reload");
      }
      return subs.stream()
          .filter(s -> s.toLowerCase().startsWith(args[0].toLowerCase()))
          .collect(Collectors.toList());
    }
    return Collections.emptyList();
  }
}
