// SPDX-License-Identifier: GPL-3.0-only
// Copyright (c) 2026 UniRedeem contributors

package com.uniredeem.bukkit.gui;

import com.uniredeem.bukkit.BukkitUniRedeem;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;

public final class AdminGuiListener implements Listener {
  private final BukkitUniRedeem plugin;

  public AdminGuiListener(BukkitUniRedeem plugin) {
    this.plugin = plugin;
  }

  @EventHandler
  public void onDrag(InventoryDragEvent event) {
    if (event.getView().getTopInventory().getHolder() instanceof AdminGui) event.setCancelled(true);
  }

  @EventHandler
  public void onClick(InventoryClickEvent event) {
    if (!(event.getView().getTopInventory().getHolder() instanceof AdminGui)) return;
    event.setCancelled(true);
    if (!(event.getWhoClicked() instanceof Player)) return;
    Player player = (Player) event.getWhoClicked();
    if (!player.hasPermission("uniredeem.admin")) {
      player.closeInventory();
      return;
    }
    if (event.getRawSlot() < 0 || event.getRawSlot() >= event.getView().getTopInventory().getSize())
      return;
    AdminGui gui = (AdminGui) event.getView().getTopInventory().getHolder();
    int slot = event.getRawSlot();
    if (gui.selected == null) {
      if (gui.codes.containsKey(slot)) {
        AdminGui.details(plugin, player, gui.codes.get(slot), false);
        return;
      }
      if (slot == 45 || slot == 53)
        AdminGui.open(plugin, player, gui.page + (slot == 45 ? -1 : 1), gui.filter);
      if (slot == 49) {
        player.closeInventory();
        player.performCommand("uniredeemadmin stats");
      }
      if (slot == 51) {
        player.closeInventory();
        player.performCommand(
            com.uniredeem.common.runtime.PluginRuntime.get(plugin).updates().availableVersion()
                    == null
                ? "uniredeemadmin update check"
                : "uniredeemadmin update install");
      }
      return;
    }
    if (slot == 22) {
      AdminGui.openGui(plugin, player);
      return;
    }
    if (!gui.confirm && slot == 15) {
      AdminGui.details(plugin, player, gui.selected, true);
      return;
    }
    if (gui.confirm && slot == 13) {
      plugin.runTaskAsync(
          () -> {
            boolean removed = plugin.getRedeemManager().revokeCode(gui.selected);
            plugin.runForPlayer(
                player.getUniqueId(),
                () -> {
                  player.sendMessage(
                      plugin.colorize(
                          removed
                              ? "&aCode revoked. History preserved."
                              : "&cCode no longer exists."));
                  AdminGui.openGui(plugin, player);
                });
          });
      return;
    }
    if (!gui.confirm && (slot == 11 || slot == 13))
      plugin.runTaskAsync(
          () -> {
            com.uniredeem.common.model.RedeemCode code =
                plugin.getDatabaseManager().getRedeemCode(gui.selected);
            if (code == null) return;
            if (slot == 11) plugin.getDatabaseManager().setPaused(gui.selected, !code.isPaused());
            else
              plugin
                  .getDatabaseManager()
                  .edit(
                      gui.selected,
                      "expiry_time",
                      Math.addExact(
                          Math.max(System.currentTimeMillis(), code.getExpiryTime()), 86400000L));
            AdminGui.details(plugin, player, gui.selected, false);
          });
  }
}
