package com.uniredeem.common.placeholder;

import com.uniredeem.common.UniRedeemPlugin;
import com.uniredeem.common.model.RedeemCode;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.UUID;

public class PlaceholderParser {

    private static final SimpleDateFormat DATE_FORMAT = new SimpleDateFormat("yyyy-MM-dd");
    private static final SimpleDateFormat TIME_FORMAT = new SimpleDateFormat("HH:mm:ss");
    private static final SimpleDateFormat DATETIME_FORMAT = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");

    public static String parse(String text, UniRedeemPlugin plugin, UUID playerUuid, RedeemCode code) {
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
            text = text.replace("%code_remaining_uses%", remaining >= 0 ? String.valueOf(remaining) : "Unlimited");
            
            if (code.getExpiryTime() == -1) {
                text = text.replace("%code_expiry_date%", "Never");
            } else {
                text = text.replace("%code_expiry_date%", DATETIME_FORMAT.format(new Date(code.getExpiryTime())));
            }
        }

        // Server placeholders
        Date now = new Date();
        text = text.replace("%server_time%", TIME_FORMAT.format(now));
        text = text.replace("%server_date%", DATE_FORMAT.format(now));
        text = text.replace("%server_name%", plugin.getConfigString("server-name", "Minecraft Server"));

        return text;
    }
}
