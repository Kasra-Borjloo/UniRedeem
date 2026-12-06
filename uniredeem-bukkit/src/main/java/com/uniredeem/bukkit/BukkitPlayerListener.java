// SPDX-License-Identifier: GPL-3.0-only
// Copyright (c) 2026 UniRedeem contributors

package com.uniredeem.bukkit;

import com.uniredeem.common.runtime.PluginRuntime;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

public final class BukkitPlayerListener implements Listener {
  private final BukkitUniRedeem plugin;

  public BukkitPlayerListener(BukkitUniRedeem plugin) {
    this.plugin = plugin;
  }

  @EventHandler
  public void onJoin(PlayerJoinEvent event) {
    plugin.getRedeemManager().deliverPending(event.getPlayer().getUniqueId());
    String version = PluginRuntime.get(plugin).updates().availableVersion();
    if (version != null) plugin.sendUpdate(event.getPlayer(), version);
  }
}
