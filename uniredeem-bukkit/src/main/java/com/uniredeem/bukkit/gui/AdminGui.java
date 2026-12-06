// SPDX-License-Identifier: GPL-3.0-only
// Copyright (c) 2026 UniRedeem contributors

package com.uniredeem.bukkit.gui;

import com.uniredeem.bukkit.BukkitUniRedeem;
import com.uniredeem.common.model.RedeemCode;
import java.util.*;
import java.util.stream.Collectors;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;

public final class AdminGui implements InventoryHolder {
  private Inventory inventory;
  final Map<Integer, String> codes = new HashMap<>();
  final int page;
  final String filter, selected;
  final boolean confirm;

  private AdminGui(int page, String filter, String selected, boolean confirm) {
    this.page = page;
    this.filter = filter;
    this.selected = selected;
    this.confirm = confirm;
  }

  @Override
  public Inventory getInventory() {
    return inventory;
  }

  public static void openGui(BukkitUniRedeem plugin, Player player) {
    open(plugin, player, 0, "");
  }

  public static void open(BukkitUniRedeem plugin, Player player, int page, String filter) {
    plugin.runTaskAsync(
        () -> {
          List<RedeemCode> codes =
              plugin.getDatabaseManager().getAllCodes().stream()
                  .filter(
                      c ->
                          !c.getCode().startsWith("UR-DAILY-")
                              && (c.getCode()
                                      .toLowerCase(Locale.ROOT)
                                      .contains(filter.toLowerCase(Locale.ROOT))
                                  || c.getCampaign()
                                      .toLowerCase(Locale.ROOT)
                                      .contains(filter.toLowerCase(Locale.ROOT))))
                  .collect(Collectors.toList());
          int actual = Math.min(Math.max(0, page), Math.max(0, (codes.size() - 1) / 45));
          plugin.runForPlayer(
              player.getUniqueId(),
              () -> {
                if (!player.isOnline() || !player.hasPermission("uniredeem.admin")) return;
                AdminGui holder = new AdminGui(actual, filter, null, false);
                holder.inventory =
                    Bukkit.createInventory(holder, 54, "UniRedeem | Codes | " + (actual + 1));
                int slot = 0;
                for (RedeemCode code :
                    codes.subList(
                        Math.min(codes.size(), actual * 45),
                        Math.min(codes.size(), actual * 45 + 45))) {
                  holder.codes.put(slot, code.getCode());
                  holder.inventory.setItem(
                      slot++,
                      item(
                          code.isPaused() ? Material.BARRIER : Material.PAPER,
                          "&e" + code.getCode(),
                          "&7Uses: "
                              + code.getCurrentGlobalUses()
                              + "/"
                              + (code.getMaxGlobalUses() > 0
                                  ? code.getMaxGlobalUses()
                                  : "Unlimited"),
                          "&7Campaign: "
                              + (code.getCampaign().isEmpty() ? "None" : code.getCampaign()),
                          "&7Status: "
                              + (code.isPaused()
                                  ? "Paused"
                                  : code.isExpired() ? "Expired" : "Active"),
                          "&aClick for details"));
                }
                holder.inventory.setItem(45, item(Material.ARROW, "&ePrevious page"));
                holder.inventory.setItem(
                    47,
                    item(
                        Material.BOOK,
                        "&6Quick help",
                        "&7Create: /uniredeemadmin generate ...",
                        "&7Search: /uniredeemadmin gui <text>",
                        "&7Templates and campaigns are optional."));
                holder.inventory.setItem(
                    49,
                    item(
                        Material.CHEST,
                        "&6Statistics",
                        "&7" + codes.size() + " codes",
                        "&aClick to show network statistics"));
                holder.inventory.setItem(
                    51,
                    item(
                        Material.EMERALD,
                        "&6Plugin updates",
                        "&7Check compatible releases on Modrinth",
                        com.uniredeem.common.runtime.PluginRuntime.get(plugin)
                                    .updates()
                                    .availableVersion()
                                == null
                            ? "&aClick to check for updates"
                            : "&aClick to install for next restart"));
                holder.inventory.setItem(53, item(Material.ARROW, "&eNext page"));
                player.openInventory(holder.inventory);
              });
        });
  }

  static void details(BukkitUniRedeem plugin, Player player, String name, boolean confirm) {
    plugin.runTaskAsync(
        () -> {
          RedeemCode code = plugin.getDatabaseManager().getRedeemCode(name);
          plugin.runForPlayer(
              player.getUniqueId(),
              () -> {
                if (code == null || !player.isOnline() || !player.hasPermission("uniredeem.admin"))
                  return;
                AdminGui holder = new AdminGui(0, "", name, confirm);
                holder.inventory =
                    Bukkit.createInventory(
                        holder, 27, "UniRedeem | " + (confirm ? "Confirm revoke" : "Code details"));
                holder.inventory.setItem(
                    4,
                    item(
                        Material.PAPER,
                        "&e" + name,
                        "&7Uses: " + code.getCurrentGlobalUses(),
                        "&7Reward actions: " + code.getCommands().size()));
                if (confirm)
                  holder.inventory.setItem(
                      13,
                      item(
                          Material.REDSTONE_BLOCK,
                          "&cConfirm revoke",
                          "&7Removes the code. History is kept."));
                else {
                  holder.inventory.setItem(
                      11,
                      item(
                          code.isPaused() ? Material.EMERALD_BLOCK : Material.BARRIER,
                          code.isPaused() ? "&aResume" : "&ePause",
                          "&7Keeps all usage and history."));
                  holder.inventory.setItem(13, item(Material.CLOCK, "&6Extend by 1 day"));
                  holder.inventory.setItem(
                      15,
                      item(Material.REDSTONE_BLOCK, "&cRevoke", "&7Opens a confirmation screen."));
                }
                holder.inventory.setItem(22, item(Material.ARROW, "&eBack"));
                player.openInventory(holder.inventory);
              });
        });
  }

  private static ItemStack item(Material material, String title, String... lore) {
    ItemStack item = new ItemStack(material);
    ItemMeta meta = item.getItemMeta();
    if (meta != null) {
      meta.setDisplayName(org.bukkit.ChatColor.translateAlternateColorCodes('&', title));
      meta.setLore(
          Arrays.stream(lore)
              .map(s -> org.bukkit.ChatColor.translateAlternateColorCodes('&', s))
              .collect(Collectors.toList()));
      item.setItemMeta(meta);
    }
    return item;
  }
}
