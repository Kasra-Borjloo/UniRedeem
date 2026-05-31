package com.uniredeem.bukkit.placeholder;

import com.uniredeem.bukkit.BukkitUniRedeem;
import com.uniredeem.common.model.RedeemCode;
import com.uniredeem.common.placeholder.PlaceholderParser;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.NotNull;

public class BukkitPlaceholderExpansion extends PlaceholderExpansion {
    private final BukkitUniRedeem plugin;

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
        return "1.0.0";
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

        // Code-specific placeholders (needs database access, so it will query DB synchronously, 
        // which PAPI sometimes allows, but warning: if done inside chat listeners it might block slightly, 
        // but it is cached in SQLite/MySQL after first lookup, or SQLite query is fast. So this is standard practice.)
        if (params.startsWith("code_remaining_uses_")) {
            String codeValue = params.substring("code_remaining_uses_".length());
            RedeemCode code = plugin.getDatabaseManager().getRedeemCode(codeValue);
            if (code == null) return "N/A";
            int max = code.getMaxGlobalUses();
            return max > 0 ? String.valueOf(max - code.getCurrentGlobalUses()) : "Unlimited";
        }
        if (params.startsWith("code_max_uses_")) {
            String codeValue = params.substring("code_max_uses_".length());
            RedeemCode code = plugin.getDatabaseManager().getRedeemCode(codeValue);
            if (code == null) return "N/A";
            int max = code.getMaxGlobalUses();
            return max > 0 ? String.valueOf(max) : "Unlimited";
        }
        if (params.startsWith("code_expiry_date_")) {
            String codeValue = params.substring("code_expiry_date_".length());
            RedeemCode code = plugin.getDatabaseManager().getRedeemCode(codeValue);
            if (code == null) return "N/A";
            return PlaceholderParser.parse("%code_expiry_date%", plugin, player.getUniqueId(), code);
        }

        return null; // Placeholder not found
    }
}
