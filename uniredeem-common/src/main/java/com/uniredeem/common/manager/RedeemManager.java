package com.uniredeem.common.manager;

import com.uniredeem.common.UniRedeemPlugin;
import com.uniredeem.common.database.DatabaseManager;
import com.uniredeem.common.manager.RedemptionResult;
import com.uniredeem.common.model.RedeemCode;
import com.uniredeem.common.placeholder.PlaceholderParser;
import com.uniredeem.common.webhook.DiscordWebhook;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class RedeemManager {
    private final UniRedeemPlugin plugin;
    private final DatabaseManager databaseManager;
    private final Map<UUID, Long> playerCooldowns = new ConcurrentHashMap<UUID, Long>();
    private static final String CHAR_POOL = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
    private final SecureRandom random = new SecureRandom();

    public RedeemManager(UniRedeemPlugin plugin) {
        this.plugin = plugin;
        this.databaseManager = plugin.getDatabaseManager();
    }

    public RedemptionResult redeemCode(UUID playerUuid, String codeValue) {
        int ipUses;
        int playerUses;
        RedeemCode code;
        int cooldownSec = this.plugin.getConfigInt("general.cooldown-seconds", 3);
        if (cooldownSec > 0) {
            long now = System.currentTimeMillis();
            Long lastTime = this.playerCooldowns.get(playerUuid);
            if (lastTime != null && now - lastTime < (long)cooldownSec * 1000L) {
                return RedemptionResult.COOLDOWN_ACTIVE;
            }
            this.playerCooldowns.put(playerUuid, now);
        }
        if ((code = this.databaseManager.getRedeemCode(codeValue)) == null) {
            return RedemptionResult.CODE_NOT_FOUND;
        }
        if (code.hasPermissionRequirement() && !this.plugin.hasPermission(playerUuid, code.getPermission())) {
            return RedemptionResult.NO_PERMISSION;
        }
        if (code.isExpired()) {
            return RedemptionResult.CODE_EXPIRED;
        }
        if (code.isGlobalLimitReached()) {
            return RedemptionResult.GLOBAL_LIMIT_REACHED;
        }
        if (code.getMaxUsesPerPlayer() > 0 && (playerUses = this.databaseManager.getPlayerRedemptionCount(playerUuid, code.getCode())) >= code.getMaxUsesPerPlayer()) {
            return RedemptionResult.PLAYER_LIMIT_REACHED;
        }
        String playerIp = this.plugin.getPlayerIp(playerUuid);
        boolean checkIp = this.plugin.getConfigBoolean("anti-alt.check-ip", false);
        if (checkIp && code.getMaxUsesPerPlayer() > 0 && playerIp != null && !playerIp.equalsIgnoreCase("offline") && (ipUses = this.databaseManager.getIpRedemptionCount(playerIp, code.getCode())) >= code.getMaxUsesPerPlayer()) {
            return RedemptionResult.IP_LIMIT_REACHED;
        }
        String playerName = this.plugin.getPlayerName(playerUuid);
        boolean logged = this.databaseManager.logRedemption(playerUuid, playerName, code.getCode(), playerIp);
        if (!logged) {
            return RedemptionResult.DATABASE_ERROR;
        }
        code.incrementUses();
        this.executeRewards(playerUuid, code);
        DiscordWebhook.sendRedeemNotification(this.plugin, playerName, code.getCode(), playerIp);
        return RedemptionResult.SUCCESS;
    }

    private void executeRewards(UUID playerUuid, RedeemCode code) {
        List<String> commands = code.getCommands();
        if (commands == null || commands.isEmpty()) {
            return;
        }
        for (String commandLine : commands) {
            String cleanCommand;
            String parsedCommand = PlaceholderParser.parse(commandLine, this.plugin, playerUuid, code);
            if (parsedCommand.startsWith("[CONSOLE]")) {
                cleanCommand = parsedCommand.substring(9).trim();
                this.plugin.runTaskSync(() -> this.plugin.executeConsoleCommand(cleanCommand));
                continue;
            }
            if (parsedCommand.startsWith("[PLAYER]")) {
                cleanCommand = parsedCommand.substring(8).trim();
                this.plugin.runTaskSync(() -> this.plugin.executePlayerCommand(playerUuid, cleanCommand));
                continue;
            }
            if (parsedCommand.startsWith("[PROXY]")) {
                cleanCommand = parsedCommand.substring(7).trim();
                this.plugin.executeProxyCommand(cleanCommand);
                continue;
            }
            this.plugin.runTaskSync(() -> this.plugin.executeConsoleCommand(parsedCommand.trim()));
        }
    }

    public RedeemCode generateCode(String codeValue, int maxGlobalUses, int maxUsesPerPlayer, long durationSeconds, String permission, List<String> commands) {
        RedeemCode newCode;
        long expiryTime = -1L;
        if (durationSeconds > 0L) {
            expiryTime = System.currentTimeMillis() + durationSeconds * 1000L;
        }
        if (this.databaseManager.saveRedeemCode(newCode = new RedeemCode(codeValue, maxGlobalUses, 0, maxUsesPerPlayer, expiryTime, permission, commands))) {
            DiscordWebhook.sendAdminAction(this.plugin, "\u2795 Code Created", "Created code: `" + codeValue + "` with " + maxGlobalUses + " global uses.", 3066993);
            return newCode;
        }
        return null;
    }

    public List<String> generateBatch(int count, String prefix, int maxGlobalUses, int maxUsesPerPlayer, long durationSeconds, String permission, List<String> commands) {
        ArrayList<String> generatedCodes = new ArrayList<String>();
        String actualPrefix = prefix == null || prefix.equalsIgnoreCase("none") ? "" : prefix.toUpperCase() + "-";
        long expiryTime = -1L;
        if (durationSeconds > 0L) {
            expiryTime = System.currentTimeMillis() + durationSeconds * 1000L;
        }
        for (int i = 0; i < count; ++i) {
            StringBuilder sb = new StringBuilder(actualPrefix);
            for (int c = 0; c < 8; ++c) {
                sb.append(CHAR_POOL.charAt(this.random.nextInt(CHAR_POOL.length())));
            }
            String codeStr = sb.toString();
            RedeemCode newCode = new RedeemCode(codeStr, maxGlobalUses, 0, maxUsesPerPlayer, expiryTime, permission, commands);
            if (!this.databaseManager.saveRedeemCode(newCode)) continue;
            generatedCodes.add(codeStr);
        }
        if (!generatedCodes.isEmpty()) {
            DiscordWebhook.sendAdminAction(this.plugin, "\ud83d\udce6 Batch Codes Created", "Generated **" + generatedCodes.size() + "** batch codes.", 3447003);
        }
        return generatedCodes;
    }

    public boolean revokeCode(String codeValue) {
        boolean deleted = this.databaseManager.deleteRedeemCode(codeValue);
        if (deleted) {
            DiscordWebhook.sendAdminAction(this.plugin, "\ud83d\uddd1\ufe0f Code Revoked", "Revoked code: `" + codeValue + "`", 15158332);
        }
        return deleted;
    }
}

