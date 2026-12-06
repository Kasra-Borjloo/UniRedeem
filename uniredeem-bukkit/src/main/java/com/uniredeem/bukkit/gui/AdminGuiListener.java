package com.uniredeem.bukkit.gui;

import com.uniredeem.bukkit.BukkitUniRedeem;
import com.uniredeem.bukkit.gui.AdminGui;
import org.bukkit.ChatColor;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

public class AdminGuiListener
implements Listener {
    private final BukkitUniRedeem plugin;

    public AdminGuiListener(BukkitUniRedeem plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player)) {
            return;
        }
        String guiTitle = this.plugin.colorize(this.plugin.getMessage("gui-title", "&8UniRedeem &8\u00bb &0Active Codes"));
        if (!event.getView().getTitle().equals(guiTitle)) {
            return;
        }
        event.setCancelled(true);
        Player player = (Player)event.getWhoClicked();
        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || !clicked.hasItemMeta() || clicked.getItemMeta() == null || clicked.getItemMeta().getDisplayName() == null) {
            return;
        }
        String rawName = clicked.getItemMeta().getDisplayName();
        String codeVal = ChatColor.stripColor((String)rawName).trim();
        if (codeVal.isEmpty()) {
            return;
        }
        this.plugin.runTaskAsync(() -> {
            boolean revoked = this.plugin.getRedeemManager().revokeCode(codeVal);
            this.plugin.runTaskSync(() -> {
                String prefix = this.plugin.colorize(this.plugin.getMessage("prefix", ""));
                if (revoked) {
                    player.sendMessage(prefix + this.plugin.colorize("&aRevoked code &e" + codeVal + " &avia GUI."));
                    try {
                        player.playSound(player.getLocation(), Sound.ENTITY_ITEM_BREAK, 1.0f, 1.0f);
                    }
                    catch (Exception exception) {
                        // empty catch block
                    }
                    AdminGui.openGui(this.plugin, player);
                } else {
                    player.sendMessage(prefix + this.plugin.colorize("&cFailed to revoke code &e" + codeVal));
                }
            });
        });
    }
}

