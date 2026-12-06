// SPDX-License-Identifier: GPL-3.0-only
// Copyright (c) 2026 UniRedeem contributors

package com.uniredeem.bukkit.command;

import com.uniredeem.bukkit.BukkitUniRedeem;
import com.uniredeem.common.manager.RedemptionResult;
import com.uniredeem.common.model.RedeemCode;
import com.uniredeem.common.placeholder.PlaceholderParser;
import java.util.List;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public class BukkitRedeemCommand implements CommandExecutor {
  private final BukkitUniRedeem plugin;

  public BukkitRedeemCommand(BukkitUniRedeem plugin) {
    this.plugin = plugin;
  }

  public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
    if (!(sender instanceof Player)) {
      sender.sendMessage(
          this.plugin.colorize(
              this.plugin.getMessage("prefix", "")
                  + this.plugin.getMessage("player-only", "&cOnly players can run this command!")));
      return true;
    }
    Player player = (Player) sender;
    if (args.length == 0) {
      player.sendMessage(
          this.plugin.colorize(
              this.plugin.getMessage("prefix", "")
                  + this.plugin.getMessage("redeem-usage", "&cUsage: /redeem <code>")));
      return true;
    }
    if (com.uniredeem.common.command.PlayerActions.handle(
        plugin,
        player.getUniqueId(),
        args,
        text ->
            plugin.runForPlayer(
                player.getUniqueId(), () -> player.sendMessage(plugin.colorize(text)))))
      return true;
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
      return true;
    }
    if (lowerSub.equals("reload")) {
      if (!player.hasPermission("uniredeem.admin")) {
        this.redeemCodeAsync(player, sub);
        return true;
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
      return true;
    }
    this.redeemCodeAsync(player, sub);
    return true;
  }

  private void redeemCodeAsync(Player player, String codeVal) {
    this.plugin.runTaskAsync(
        () -> {
          com.uniredeem.common.model.Claim outcome =
              plugin.getRedeemManager().redeemDetailed(player.getUniqueId(), codeVal);
          RedeemCode code = outcome.code;
          RedemptionResult result = outcome.result;
          this.plugin.runForPlayer(
              player.getUniqueId(),
              () -> {
                if (!player.isOnline()) return;
                String prefix = this.plugin.colorize(this.plugin.getMessage("prefix", ""));
                boolean soundsEnabled = this.plugin.getConfigBoolean("sounds.enabled", true);
                switch (result) {
                  case SUCCESS:
                    {
                      List<String> successLines = this.plugin.getMessageList("redeem-success");
                      for (String line : successLines) {
                        String parsed =
                            PlaceholderParser.parse(line, this.plugin, player.getUniqueId(), code);
                        player.sendMessage(this.plugin.colorize(parsed));
                      }
                      if (soundsEnabled) {
                        String soundName =
                            this.plugin.getConfigString("sounds.success", "ENTITY_PLAYER_LEVELUP");
                        try {
                          player.playSound(
                              player.getLocation(), Sound.valueOf((String) soundName), 1.0f, 1.0f);
                        } catch (Exception line) {
                          // empty catch block
                        }
                      }
                      if (!this.plugin.getConfigBoolean("visuals.title-enabled", true)) break;
                      String title =
                          this.plugin.colorize(
                              this.plugin.getMessage("title-success", "&a&lREDEEMED!"));
                      String subTitle =
                          this.plugin.colorize(
                              this.plugin.getMessage("subtitle-success", "&eEnjoy your rewards!"));
                      try {
                        player.sendTitle(title, subTitle, 10, 50, 20);
                      } catch (Exception exception) {
                      }
                      break;
                    }
                  case CODE_PAUSED:
                  case NOT_STARTED:
                  case WRONG_SERVER:
                  case WRONG_RECIPIENT:
                    player.sendMessage(
                        prefix
                            + plugin.colorize(
                                "&cThis code is not available to you here yet ("
                                    + result
                                        .name()
                                        .toLowerCase(java.util.Locale.ROOT)
                                        .replace('_', ' ')
                                    + ")."));
                    break;
                  case PLAYER_OFFLINE:
                    break;
                  case COOLDOWN_ACTIVE:
                    {
                      player.sendMessage(
                          prefix
                              + this.plugin.colorize(
                                  this.plugin.getMessage(
                                      "cooldown-active",
                                      "&cPlease wait a few seconds before redeeming another"
                                          + " code!")));
                      this.playFailSound(player, soundsEnabled);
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
                      this.playFailSound(player, soundsEnabled);
                      break;
                    }
                  case CODE_NOT_FOUND:
                    {
                      player.sendMessage(
                          prefix
                              + this.plugin.colorize(
                                  this.plugin.getMessage(
                                      "code-not-found",
                                      "&cThe redeem code you entered is invalid.")));
                      this.playFailSound(player, soundsEnabled);
                      break;
                    }
                  case CODE_EXPIRED:
                    {
                      player.sendMessage(
                          prefix
                              + this.plugin.colorize(
                                  this.plugin.getMessage(
                                      "code-expired", "&cThis redeem code has expired.")));
                      this.playFailSound(player, soundsEnabled);
                      break;
                    }
                  case GLOBAL_LIMIT_REACHED:
                    {
                      player.sendMessage(
                          prefix
                              + this.plugin.colorize(
                                  this.plugin.getMessage(
                                      "global-limit-reached",
                                      "&cThis redeem code has reached its maximum global uses"
                                          + " limit.")));
                      this.playFailSound(player, soundsEnabled);
                      break;
                    }
                  case PLAYER_LIMIT_REACHED:
                    {
                      player.sendMessage(
                          prefix
                              + this.plugin.colorize(
                                  this.plugin.getMessage(
                                      "player-limit-reached",
                                      "&cYou have already redeemed this code the maximum number of"
                                          + " times allowed.")));
                      this.playFailSound(player, soundsEnabled);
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
                      this.playFailSound(player, soundsEnabled);
                      break;
                    }
                  case DATABASE_ERROR:
                    {
                      player.sendMessage(
                          prefix
                              + this.plugin.colorize(
                                  this.plugin.getMessage(
                                      "database-error",
                                      "&cAn error occurred while communicating with the"
                                          + " database.")));
                      this.playFailSound(player, soundsEnabled);
                    }
                }
              });
        });
  }

  private void playFailSound(Player player, boolean enabled) {
    if (!enabled) {
      return;
    }
    String soundName = this.plugin.getConfigString("sounds.failure", "ENTITY_VILLAGER_NO");
    try {
      player.playSound(player.getLocation(), Sound.valueOf((String) soundName), 1.0f, 1.0f);
    } catch (Exception exception) {
      // empty catch block
    }
  }
}
