// SPDX-License-Identifier: GPL-3.0-only
// Copyright (c) 2026 UniRedeem contributors

package com.uniredeem.bukkit.placeholder;

import com.uniredeem.bukkit.BukkitUniRedeem;
import com.uniredeem.common.model.RedeemCode;
import com.uniredeem.common.placeholder.PlaceholderParser;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.NotNull;

public class BukkitPlaceholderExpansion extends PlaceholderExpansion {
  private final BukkitUniRedeem plugin;
  private final java.util.Map<String, String> cache =
      new java.util.concurrent.ConcurrentHashMap<>();
  private final java.util.Map<String, Long> refresh =
      new java.util.concurrent.ConcurrentHashMap<>();

  public BukkitPlaceholderExpansion(BukkitUniRedeem plugin) {
    this.plugin = plugin;
  }

  @Override
  public @NotNull String getIdentifier() {
    return "uniredeem";
  }

  @Override
  public @NotNull String getAuthor() {
    return "Antigravity";
  }

  @Override
  public @NotNull String getVersion() {
    return plugin.getPluginVersion();
  }

  @Override
  public boolean persist() {
    return true;
  }

  @Override
  public String onRequest(OfflinePlayer player, @NotNull String params) {
    if (player == null) {
      return "";
    }

    // Generic simple placeholders
    if (params.equalsIgnoreCase("player_name")) {
      return player.getName() != null ? player.getName() : "";
    }
    if (params.equalsIgnoreCase("player_uuid")) {
      return player.getUniqueId().toString();
    }
    if (params.equalsIgnoreCase("player_ip")) {
      return plugin.getPlayerIp(player.getUniqueId());
    }
    if (params.equalsIgnoreCase("player_ping")) {
      return String.valueOf(plugin.getPlayerPing(player.getUniqueId()));
    }
    if (params.equalsIgnoreCase("server_time")) {
      return PlaceholderParser.parse("%server_time%", plugin, player.getUniqueId(), null);
    }
    if (params.equalsIgnoreCase("server_date")) {
      return PlaceholderParser.parse("%server_date%", plugin, player.getUniqueId(), null);
    }
    if (params.equalsIgnoreCase("server_name")) {
      return PlaceholderParser.parse("%server_name%", plugin, player.getUniqueId(), null);
    }

    String key = params.toLowerCase(java.util.Locale.ROOT);
    if (key.startsWith("code_remaining_uses_")
        || key.startsWith("code_max_uses_")
        || key.startsWith("code_expiry_date_")) {
      long now = System.currentTimeMillis();
      Long last = refresh.putIfAbsent(params, now);
      if (last == null || (now - last > 5000 && refresh.replace(params, last, now))) {
        plugin.runTaskAsync(
            () -> {
              try {
                int prefix =
                    key.startsWith("code_remaining_uses_")
                        ? 20
                        : key.startsWith("code_max_uses_") ? 14 : 17;
                RedeemCode code =
                    plugin.getDatabaseManager().getRedeemCode(params.substring(prefix));
                String value = "N/A";
                if (code != null) {
                  if (key.startsWith("code_remaining_uses_"))
                    value =
                        code.getMaxGlobalUses() > 0
                            ? String.valueOf(
                                Math.max(0, code.getMaxGlobalUses() - code.getCurrentGlobalUses()))
                            : "Unlimited";
                  else if (key.startsWith("code_max_uses_"))
                    value =
                        code.getMaxGlobalUses() > 0
                            ? String.valueOf(code.getMaxGlobalUses())
                            : "Unlimited";
                  else
                    value =
                        code.getExpiryTime() < 0
                            ? "Never"
                            : java.time.Instant.ofEpochMilli(code.getExpiryTime()).toString();
                }
                if (cache.size() > 1000) {
                  cache.clear();
                  refresh.clear();
                }
                cache.put(params, value);
              } catch (Exception e) {
                refresh.remove(params);
              }
            });
      }
      return cache.getOrDefault(params, "...");
    }

    return null; // Placeholder not found
  }
}
