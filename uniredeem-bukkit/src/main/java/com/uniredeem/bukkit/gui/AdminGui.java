package com.uniredeem.bukkit.gui;

import com.uniredeem.bukkit.BukkitUniRedeem;
import com.uniredeem.common.model.RedeemCode;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

public class AdminGui {
    private static final SimpleDateFormat DATE_FORMAT = new SimpleDateFormat("yyyy-MM-dd HH:mm");

    public static void openGui(BukkitUniRedeem plugin, Player player) {
        plugin.runTaskAsync(() -> {
            List<RedeemCode> codes = plugin.getDatabaseManager().getAllCodes();
            plugin.runTaskSync(() -> {
                Material paperMat;
                String title = plugin.colorize(plugin.getMessage("gui-title", "&8UniRedeem &8\u00bb &0Active Codes"));
                Inventory inv = Bukkit.createInventory(null, (int)54, (String)title);
                try {
                    paperMat = Material.valueOf((String)"PAPER");
                }
                catch (Exception e) {
                    paperMat = Material.BOOK;
                }
                int slot = 0;
                for (RedeemCode code : codes) {
                    if (slot >= 54) break;
                    ItemStack item = new ItemStack(paperMat);
                    ItemMeta meta = item.getItemMeta();
                    if (meta != null) {
                        meta.setDisplayName(plugin.colorize("&e&l" + code.getCode()));
                        ArrayList<String> lore = new ArrayList<String>();
                        lore.add(plugin.colorize("&7Global Uses: &e" + code.getCurrentGlobalUses() + "&7/&6" + (code.getMaxGlobalUses() <= 0 ? "Unlimited" : Integer.valueOf(code.getMaxGlobalUses()))));
                        lore.add(plugin.colorize("&7Per-Player: &e" + (code.getMaxUsesPerPlayer() <= 0 ? "Unlimited" : Integer.valueOf(code.getMaxUsesPerPlayer()))));
                        String expiryStr = code.getExpiryTime() == -1L ? "Never" : DATE_FORMAT.format(new Date(code.getExpiryTime()));
                        lore.add(plugin.colorize("&7Expires: &e" + expiryStr));
                        String permStr = code.hasPermissionRequirement() ? code.getPermission() : "None";
                        lore.add(plugin.colorize("&7Permission: &e" + permStr));
                        lore.add(plugin.colorize("&7Rewards: &e" + code.getCommands().size() + " command(s)"));
                        lore.add("");
                        lore.add(plugin.colorize("&c&l[CLICK TO REVOKE]"));
                        meta.setLore(lore);
                        item.setItemMeta(meta);
                    }
                    inv.setItem(slot++, item);
                }
                player.openInventory(inv);
            });
        });
    }
}

