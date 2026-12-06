// SPDX-License-Identifier: GPL-3.0-only
// Copyright (c) 2026 UniRedeem contributors

package com.uniredeem.common.model;

import com.uniredeem.common.UniRedeemPlugin;
import java.util.UUID;

/** Player API values captured on the player's owning thread before database work. */
public final class PlayerContext {
  public final UUID uuid;
  public final String name, ip, permission, server;
  public final int ping;
  public final boolean permitted;

  public PlayerContext(
      UUID uuid,
      String name,
      String ip,
      int ping,
      String permission,
      boolean permitted,
      String server) {
    this.uuid = uuid;
    this.name = name;
    this.ip = ip;
    this.ping = ping;
    this.permission = permission;
    this.permitted = permitted;
    this.server = server;
  }

  public static PlayerContext capture(UniRedeemPlugin plugin, UUID uuid, RedeemCode code) {
    return new PlayerContext(
        uuid,
        plugin.getPlayerName(uuid),
        plugin.getPlayerIp(uuid),
        plugin.getPlayerPing(uuid),
        code.getPermission(),
        !code.hasPermissionRequirement() || plugin.hasPermission(uuid, code.getPermission()),
        plugin.getConfigString("server-name", "UniRedeemNetwork"));
  }
}
