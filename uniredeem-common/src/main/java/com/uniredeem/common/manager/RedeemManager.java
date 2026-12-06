// SPDX-License-Identifier: GPL-3.0-only
// Copyright (c) 2026 UniRedeem contributors

package com.uniredeem.common.manager;

import com.uniredeem.common.UniRedeemPlugin;
import com.uniredeem.common.database.DatabaseManager;
import com.uniredeem.common.model.*;
import com.uniredeem.common.webhook.DiscordWebhook;
import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

public class RedeemManager {
  private final UniRedeemPlugin plugin;
  private final DatabaseManager database;
  private final Map<UUID, Long> cooldowns = new ConcurrentHashMap<>();
  private final Map<UUID, java.util.concurrent.atomic.AtomicInteger> work =
      new ConcurrentHashMap<>();
  private final SecureRandom random = new SecureRandom();

  public RedeemManager(UniRedeemPlugin plugin) {
    this.plugin = plugin;
    database = plugin.getDatabaseManager();
  }

  /** Called from a worker; all player access is marshalled onto the owning thread. */
  public RedemptionResult redeemCode(UUID player, String value) {
    return redeemDetailed(player, value).result;
  }

  public Claim redeemDetailed(UUID player, String value) {
    long now = System.currentTimeMillis();
    int seconds = Math.max(0, plugin.getConfigInt("general.cooldown-seconds", 3));
    AtomicBoolean allowed = new AtomicBoolean();
    cooldowns.compute(
        player,
        (id, last) -> {
          if (last == null || now - last >= seconds * 1000L) {
            allowed.set(true);
            return now;
          }
          return last;
        });
    if (!allowed.get()) return new Claim(RedemptionResult.COOLDOWN_ACTIVE, null);
    if (cooldowns.size() > 10000)
      cooldowns.entrySet().removeIf(e -> now - e.getValue() > Math.max(60000L, seconds * 1000L));
    try {
      RedeemCode code = database.getRedeemCode(value);
      if (code == null) return new Claim(RedemptionResult.CODE_NOT_FOUND, null);
      CompletableFuture<PlayerContext> capture = new CompletableFuture<>();
      plugin.runForPlayer(
          player,
          () -> {
            try {
              capture.complete(
                  plugin.isPlayerOnline(player)
                      ? PlayerContext.capture(plugin, player, code)
                      : null);
            } catch (Exception e) {
              capture.completeExceptionally(e);
            }
          });
      PlayerContext context = capture.get(10, TimeUnit.SECONDS);
      if (context == null) return new Claim(RedemptionResult.PLAYER_OFFLINE, null);
      Claim claim =
          database.reserve(context, value, plugin.getConfigBoolean("anti-alt.check-ip", false));
      if (claim.result == RedemptionResult.SUCCESS) {
        try {
          deliverPending(player);
          DiscordWebhook.sendRedeemNotification(
              plugin, context.name, claim.code.getCode(), context.ip);
        } catch (RuntimeException e) {
          plugin
              .getLogger()
              .warning("Claim accepted; reward notification deferred until the next inbox request");
        }
      }
      return claim;
    } catch (Exception e) {
      plugin.getLogger().log(java.util.logging.Level.WARNING, "Redemption failed", e);
      return new Claim(RedemptionResult.DATABASE_ERROR, null);
    }
  }

  /**
   * Commands are processed in order. Ambiguous failures require staff review, never automatic
   * replay.
   */
  public void deliverPending(UUID player) {
    java.util.concurrent.atomic.AtomicInteger pending =
        work.computeIfAbsent(player, id -> new java.util.concurrent.atomic.AtomicInteger());
    if (pending.getAndIncrement() != 0) return;
    plugin.runTaskAsync(
        () -> {
          int missed = 1;
          do {
            try {
              boolean keepGoing = true;
              while (keepGoing) {
                List<Delivery> eligible = database.deliveries(player, true);
                if (eligible.isEmpty()) break;
                for (Delivery delivery : eligible) {
                  if (!database.beginDelivery(delivery.id)) continue;
                  try {
                    boolean delivered =
                        plugin.dispatchReward(player, delivery.command).get(30, TimeUnit.SECONDS);
                    database.finishDelivery(
                        delivery.id,
                        delivered ? "DELIVERED" : "PENDING",
                        delivered ? "" : "Player is offline");
                    if (!delivered) {
                      keepGoing = false;
                      break;
                    }
                  } catch (Exception e) {
                    database.finishDelivery(
                        delivery.id,
                        "UNCERTAIN",
                        "Command outcome unknown; staff must inspect before retrying");
                    keepGoing = false;
                    break;
                  }
                }
              }
            } catch (Exception e) {
              plugin
                  .getLogger()
                  .log(java.util.logging.Level.WARNING, "Could not process reward inbox", e);
            }
            missed = pending.addAndGet(-missed);
          } while (missed != 0);
        });
  }

  public static void validate(
      String value,
      int global,
      int perPlayer,
      long seconds,
      String permission,
      List<String> commands) {
    if (value == null
        || value.trim().isEmpty()
        || value.length() > 64
        || !value.matches("[A-Za-z0-9_.-]+"))
      throw new IllegalArgumentException(
          "Code must contain 1-64 letters, digits, dots, underscores or hyphens");
    if (global < 0 || perPlayer < 0 || seconds < 0)
      throw new IllegalArgumentException("Limits and duration must be zero or positive");
    if (permission != null && permission.length() > 128)
      throw new IllegalArgumentException("Permission is too long");
    if (commands == null || commands.isEmpty() || commands.size() > 50)
      throw new IllegalArgumentException("Provide 1-50 reward commands");
    for (String command : commands)
      if (command == null
          || command.trim().isEmpty()
          || command.length() > 4096
          || command.contains("\n")
          || command.contains("\r")) throw new IllegalArgumentException("Invalid reward command");
    if (seconds > 0) Math.addExact(System.currentTimeMillis(), Math.multiplyExact(seconds, 1000L));
  }

  public RedeemCode generateCode(
      String value,
      int global,
      int perPlayer,
      long seconds,
      String permission,
      List<String> commands) {
    validate(value, global, perPlayer, seconds, permission, commands);
    RedeemCode code =
        new RedeemCode(
            value,
            global,
            0,
            perPlayer,
            seconds > 0 ? System.currentTimeMillis() + seconds * 1000L : -1,
            permission,
            new ArrayList<>(commands));
    if (!database.saveRedeemCode(code)) return null;
    DiscordWebhook.sendAdminAction(plugin, "Code created", value, 3066993);
    return code;
  }

  public List<String> generateBatch(
      int count,
      String prefix,
      int global,
      int perPlayer,
      long seconds,
      String permission,
      List<String> commands) {
    if (count < 1 || count > 1000) throw new IllegalArgumentException("Batch size must be 1-1000");
    String base =
        prefix == null || prefix.equalsIgnoreCase("none") || prefix.isEmpty()
            ? ""
            : prefix.toUpperCase(Locale.ROOT) + "-";
    validate(base + "123456789012", global, perPlayer, seconds, permission, commands);
    List<String> result = new ArrayList<>();
    String alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    for (int i = 0; i < count; i++) {
      boolean saved = false;
      for (int attempt = 0; attempt < 5 && !saved; attempt++) {
        StringBuilder name = new StringBuilder(base);
        for (int j = 0; j < 12; j++)
          name.append(alphabet.charAt(random.nextInt(alphabet.length())));
        RedeemCode code =
            new RedeemCode(
                name.toString(),
                global,
                0,
                perPlayer,
                seconds > 0 ? System.currentTimeMillis() + seconds * 1000L : -1,
                permission,
                new ArrayList<>(commands));
        if (database.saveRedeemCode(code)) {
          result.add(code.getCode());
          saved = true;
        }
      }
      if (!saved) throw new IllegalStateException("Could not generate a unique code");
    }
    DiscordWebhook.sendAdminAction(
        plugin, "Batch codes created", "Generated " + result.size() + " codes", 3447003);
    return result;
  }

  public RedeemCode fromTemplate(String template, String value) {
    RedeemCode source = database.getTemplate(template);
    if (source == null) throw new IllegalArgumentException("Unknown template");
    validate(
        value,
        source.getMaxGlobalUses(),
        source.getMaxUsesPerPlayer(),
        0,
        source.getPermission(),
        source.getCommands());
    RedeemCode code =
        new RedeemCode(
            value,
            source.getMaxGlobalUses(),
            0,
            source.getMaxUsesPerPlayer(),
            -1,
            source.getPermission(),
            new ArrayList<>(source.getCommands()));
    code.setCampaign(source.getCampaign());
    code.setPreview(source.getPreview());
    return database.saveRedeemCode(code) ? code : null;
  }

  public RedeemCode cloneCode(String existing, String value) {
    RedeemCode source = database.getRedeemCode(existing);
    if (source == null) throw new IllegalArgumentException("Code not found");
    validate(
        value,
        source.getMaxGlobalUses(),
        source.getMaxUsesPerPlayer(),
        0,
        source.getPermission(),
        source.getCommands());
    RedeemCode code =
        new RedeemCode(
            value,
            source.getMaxGlobalUses(),
            0,
            source.getMaxUsesPerPlayer(),
            source.getExpiryTime(),
            source.getPermission(),
            new ArrayList<>(source.getCommands()));
    code.setCampaign(source.getCampaign());
    code.setPreview(source.getPreview());
    code.setPaused(source.isPaused());
    code.setStartsAt(source.getStartsAt());
    code.setServerScope(source.getServerScope());
    code.setRecipient(source.getRecipient());
    return database.saveRedeemCode(code) ? code : null;
  }

  public RedemptionResult daily(UUID player) {
    if (!plugin.getConfigBoolean("daily.enabled", false))
      throw new IllegalArgumentException("Daily rewards are not enabled");
    String code = "UR-DAILY-" + LocalDate.now(ZoneOffset.UTC);
    if (database.getRedeemCode(code) == null) {
      List<String> commands = plugin.getConfigStringList("daily.commands");
      if (commands.isEmpty())
        throw new IllegalArgumentException("Daily reward commands are not configured");
      generateCode(code, 0, 1, 172800, "", commands);
    }
    return redeemCode(player, code);
  }

  public int dailyStreak(UUID player) {
    Set<LocalDate> dates = database.dailyDates(player);
    LocalDate day = LocalDate.now(ZoneOffset.UTC);
    if (!dates.contains(day)) day = day.minusDays(1);
    int streak = 0;
    while (dates.contains(day)) {
      streak++;
      day = day.minusDays(1);
    }
    return streak;
  }

  public boolean revokeCode(String value) {
    boolean removed = database.deleteRedeemCode(value);
    if (removed) DiscordWebhook.sendAdminAction(plugin, "Code revoked", value, 15158332);
    return removed;
  }
}
