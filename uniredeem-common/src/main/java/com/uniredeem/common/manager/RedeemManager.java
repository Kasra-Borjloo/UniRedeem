package com.uniredeem.common.manager;

import com.uniredeem.common.UniRedeemPlugin;
import com.uniredeem.common.database.DatabaseManager;
import com.uniredeem.common.model.RedeemCode;
import com.uniredeem.common.placeholder.PlaceholderParser;

import java.util.List;
import java.util.UUID;

public class RedeemManager {
    private final UniRedeemPlugin plugin;
    private final DatabaseManager databaseManager;

    public RedeemManager(UniRedeemPlugin plugin) {
        this.plugin = plugin;
        this.databaseManager = plugin.getDatabaseManager();
    }

    public RedemptionResult redeemCode(UUID playerUuid, String codeValue) {
        RedeemCode code = databaseManager.getRedeemCode(codeValue);
        if (code == null) {
            return RedemptionResult.CODE_NOT_FOUND;
        }

        // Check permission requirement
        if (code.hasPermissionRequirement()) {
            if (!plugin.hasPermission(playerUuid, code.getPermission())) {
                return RedemptionResult.NO_PERMISSION;
            }
        }

        // Check expiration
        if (code.isExpired()) {
            return RedemptionResult.CODE_EXPIRED;
        }

        // Check global uses limit
        if (code.isGlobalLimitReached()) {
            return RedemptionResult.GLOBAL_LIMIT_REACHED;
        }

        // Check uses limit per player
        if (code.getMaxUsesPerPlayer() > 0) {
            int playerUses = databaseManager.getPlayerRedemptionCount(playerUuid, code.getCode());
            if (playerUses >= code.getMaxUsesPerPlayer()) {
                return RedemptionResult.PLAYER_LIMIT_REACHED;
            }
        }

        // Log the redemption (commits transaction, increments uses in DB)
        boolean logged = databaseManager.logRedemption(playerUuid, plugin.getPlayerName(playerUuid), code.getCode());
        if (!logged) {
            return RedemptionResult.DATABASE_ERROR;
        }

        // Code execution (run rewards)
        code.incrementUses(); // Local representation increment
        executeRewards(playerUuid, code);

        return RedemptionResult.SUCCESS;
    }

    private void executeRewards(UUID playerUuid, RedeemCode code) {
        List<String> commands = code.getCommands();
        if (commands == null || commands.isEmpty()) {
            return;
        }

        for (String commandLine : commands) {
            // Parse placeholders
            String parsedCommand = PlaceholderParser.parse(commandLine, plugin, playerUuid, code);

            // Detect execution context
            if (parsedCommand.startsWith("[CONSOLE]")) {
                String cleanCommand = parsedCommand.substring(9).trim();
                plugin.runTaskSync(() -> plugin.executeConsoleCommand(cleanCommand));
            } else if (parsedCommand.startsWith("[PLAYER]")) {
                String cleanCommand = parsedCommand.substring(8).trim();
                plugin.runTaskSync(() -> plugin.executePlayerCommand(playerUuid, cleanCommand));
            } else if (parsedCommand.startsWith("[PROXY]")) {
                String cleanCommand = parsedCommand.substring(7).trim();
                plugin.executeProxyCommand(cleanCommand);
            } else {
                // Default to console command if no prefix is specified
                plugin.runTaskSync(() -> plugin.executeConsoleCommand(parsedCommand.trim()));
            }
        }
    }

    public RedeemCode generateCode(String codeValue, int maxGlobalUses, int maxUsesPerPlayer, long durationSeconds, String permission, List<String> commands) {
        long expiryTime = -1;
        if (durationSeconds > 0) {
            expiryTime = System.currentTimeMillis() + (durationSeconds * 1000L);
        }
        
        RedeemCode newCode = new RedeemCode(codeValue, maxGlobalUses, 0, maxUsesPerPlayer, expiryTime, permission, commands);
        if (databaseManager.saveRedeemCode(newCode)) {
            return newCode;
        }
        return null;
    }

    public boolean revokeCode(String codeValue) {
        return databaseManager.deleteRedeemCode(codeValue);
    }
}
