// SPDX-License-Identifier: GPL-3.0-only
// Copyright (c) 2026 UniRedeem contributors

package com.uniredeem.common.command;

import com.uniredeem.common.UniRedeemPlugin;
import com.uniredeem.common.model.*;
import java.time.Instant;
import java.util.*;
import java.util.function.Consumer;

public final class PlayerActions {
  public static boolean handle(
      UniRedeemPlugin plugin, UUID player, String[] args, Consumer<String> send) {
    if (args.length == 0
        || !Arrays.asList("inbox", "history", "preview", "daily")
            .contains(args[0].toLowerCase(Locale.ROOT))) return false;
    plugin.runTaskAsync(
        () -> {
          try {
            // Preserve old codes that happen to have one of the new subcommand names.
            if (args.length == 1 && plugin.getDatabaseManager().getRedeemCode(args[0]) != null) {
              send.accept("&e" + plugin.getRedeemManager().redeemCode(player, args[0]));
              return;
            }
            switch (args[0].toLowerCase(Locale.ROOT)) {
              case "inbox":
                List<Delivery> deliveries = plugin.getDatabaseManager().deliveries(player, false);
                long waiting =
                    deliveries.stream().filter(d -> !d.status.equals("DELIVERED")).count();
                send.accept("&6Rewards waiting: &f" + waiting + " &7(deliveries on this server)");
                deliveries.stream()
                    .filter(d -> !d.status.equals("DELIVERED"))
                    .limit(8)
                    .forEach(
                        d -> send.accept("&e" + d.code + " &7- " + d.status + " &8[" + d.id + "]"));
                plugin.getRedeemManager().deliverPending(player);
                return;
              case "history":
                List<Map<String, Object>> rows = plugin.getDatabaseManager().history(player, 8);
                if (rows.isEmpty()) send.accept("&7No redeemed codes yet.");
                for (Map<String, Object> row : rows)
                  send.accept(
                      "&e"
                          + row.get("code")
                          + " &7- "
                          + Instant.ofEpochMilli(((Number) row.get("timestamp")).longValue()));
                return;
              case "preview":
                if (args.length != 2)
                  throw new IllegalArgumentException("Usage: /redeem preview <code>");
                RedeemCode c = plugin.getDatabaseManager().getRedeemCode(args[1]);
                if (c == null) throw new IllegalArgumentException("Code not found");
                if (!c.getRecipient().isEmpty() && !c.getRecipient().equals(player.toString()))
                  throw new IllegalArgumentException("This code belongs to another player");
                send.accept(
                    "&6"
                        + c.getCode()
                        + " &7| "
                        + c.getCommands().size()
                        + " reward actions | "
                        + (c.isPaused()
                            ? "paused"
                            : c.isExpired()
                                ? "expired"
                                : c.isGlobalLimitReached()
                                    ? "fully claimed"
                                    : c.getStartsAt() > System.currentTimeMillis()
                                        ? "not started"
                                        : "available"));
                if (!c.getPreview().isEmpty()) send.accept("&aReward: &f" + c.getPreview());
                send.accept(
                    "&7Uses left: "
                        + (c.getMaxGlobalUses() > 0
                            ? Math.max(0, c.getMaxGlobalUses() - c.getCurrentGlobalUses())
                            : "unlimited")
                        + " | Per player: "
                        + (c.getMaxUsesPerPlayer() > 0 ? c.getMaxUsesPerPlayer() : "unlimited"));
                return;
              case "daily":
                com.uniredeem.common.manager.RedemptionResult daily =
                    plugin.getRedeemManager().daily(player);
                if (daily == com.uniredeem.common.manager.RedemptionResult.SUCCESS)
                  send.accept(
                      "&aDaily reward claimed! &7Streak: "
                          + plugin.getRedeemManager().dailyStreak(player)
                          + " day(s)");
                else if (daily
                    == com.uniredeem.common.manager.RedemptionResult.PLAYER_LIMIT_REACHED)
                  send.accept(
                      "&eYou already claimed today's daily reward. Come back after 00:00 UTC.");
                else if (daily == com.uniredeem.common.manager.RedemptionResult.COOLDOWN_ACTIVE)
                  send.accept("&ePlease wait a few seconds and try again.");
                else send.accept("&cDaily reward could not be claimed. Please contact staff.");
                return;
              default:
                return;
            }
          } catch (Exception e) {
            send.accept(
                "&c"
                    + (e instanceof IllegalArgumentException
                        ? e.getMessage()
                        : "Unable to load rewards; please contact staff."));
          }
        });
    return true;
  }
}
