// SPDX-License-Identifier: GPL-3.0-only
// Copyright (c) 2026 UniRedeem contributors

package com.uniredeem.common.placeholder;

import com.uniredeem.common.UniRedeemPlugin;
import com.uniredeem.common.model.PlayerContext;
import com.uniredeem.common.model.RedeemCode;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

public class PlaceholderParser {

  private static final DateTimeFormatter DATE_FORMAT =
      DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(ZoneId.systemDefault());
  private static final DateTimeFormatter TIME_FORMAT =
      DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault());
  private static final DateTimeFormatter DATETIME_FORMAT =
      DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.systemDefault());

  public static String parse(
      String text, UniRedeemPlugin plugin, UUID playerUuid, RedeemCode code) {
    if (text == null) return "";

    // Player placeholders (if player is available/online)
    if (playerUuid != null && plugin.isPlayerOnline(playerUuid)) {
      text = text.replace("%player_name%", plugin.getPlayerName(playerUuid));
      text = text.replace("%player_uuid%", playerUuid.toString());
      text = text.replace("%player_ip%", plugin.getPlayerIp(playerUuid));
      text = text.replace("%player_ping%", String.valueOf(plugin.getPlayerPing(playerUuid)));
    } else if (playerUuid != null) {
      text = text.replace("%player_uuid%", playerUuid.toString());
      text = text.replace("%player_name%", plugin.getPlayerName(playerUuid));
      text = text.replace("%player_ip%", "offline");
      text = text.replace("%player_ping%", "0");
    } else {
      text = text.replace("%player_name%", "Console");
      text = text.replace("%player_uuid%", "");
      text = text.replace("%player_ip%", "127.0.0.1");
      text = text.replace("%player_ping%", "0");
    }

    // Code placeholders (if code is available)
    if (code != null) {
      text = text.replace("%redeem_code%", code.getCode());
      int maxUses = code.getMaxGlobalUses();
      int currentUses = code.getCurrentGlobalUses();
      int remaining = maxUses > 0 ? (maxUses - currentUses) : -1;

      text = text.replace("%code_max_uses%", maxUses > 0 ? String.valueOf(maxUses) : "Unlimited");
      text =
          text.replace(
              "%code_remaining_uses%", remaining >= 0 ? String.valueOf(remaining) : "Unlimited");

      if (code.getExpiryTime() == -1) {
        text = text.replace("%code_expiry_date%", "Never");
      } else {
        text =
            text.replace(
                "%code_expiry_date%",
                DATETIME_FORMAT.format(Instant.ofEpochMilli(code.getExpiryTime())));
      }
    }

    // Server placeholders
    Instant now = Instant.now();
    text = text.replace("%server_time%", TIME_FORMAT.format(now));
    text = text.replace("%server_date%", DATE_FORMAT.format(now));
    text = text.replace("%server_name%", plugin.getConfigString("server-name", "Minecraft Server"));

    return text;
  }

  public static String parse(String text, PlayerContext player, RedeemCode code) {
    if (text == null) return "";
    String parsed =
        text.replace("%player_name%", player.name)
            .replace("%player_uuid%", player.uuid.toString())
            .replace("%player_ip%", player.ip == null ? "offline" : player.ip)
            .replace("%player_ping%", String.valueOf(player.ping))
            .replace("%server_name%", player.server)
            .replace("%server_time%", TIME_FORMAT.format(Instant.now()))
            .replace("%server_date%", DATE_FORMAT.format(Instant.now()))
            .replace("%redeem_code%", code.getCode())
            .replace(
                "%code_max_uses%",
                code.getMaxGlobalUses() > 0 ? String.valueOf(code.getMaxGlobalUses()) : "Unlimited")
            .replace(
                "%code_remaining_uses%",
                code.getMaxGlobalUses() > 0
                    ? String.valueOf(
                        Math.max(0, code.getMaxGlobalUses() - code.getCurrentGlobalUses()))
                    : "Unlimited")
            .replace(
                "%code_expiry_date%",
                code.getExpiryTime() == -1
                    ? "Never"
                    : DATETIME_FORMAT.format(Instant.ofEpochMilli(code.getExpiryTime())));
    return parsed;
  }
}
