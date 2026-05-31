package com.uniredeem.bukkit.command;

import com.uniredeem.bukkit.BukkitUniRedeem;
import com.uniredeem.common.model.RedeemCode;
import com.uniredeem.common.placeholder.PlaceholderParser;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class BukkitUniRedeemAdminCommand implements CommandExecutor {
    private final BukkitUniRedeem plugin;

    public BukkitUniRedeemAdminCommand(BukkitUniRedeem plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("uniredeem.admin")) {
            sender.sendMessage(plugin.colorize(plugin.getMessage("prefix", "") + plugin.getMessage("no-permission", "&cYou do not have permission to claim this code.")));
            return true;
        }

        String prefix = plugin.colorize(plugin.getMessage("prefix", ""));

        if (args.length == 0) {
            sender.sendMessage(prefix + plugin.colorize(plugin.getMessage("admin-usage", "&cUsage: /uniredeemadmin <generate|revoke|reload> [args]")));
            return true;
        }

        String sub = args[0].toLowerCase();
        if (sub.equals("reload")) {
            plugin.runTaskAsync(() -> {
                try {
                    plugin.loadConfigs();
                    plugin.getDatabaseManager().close();
                    plugin.getDatabaseManager().init();
                    sender.sendMessage(prefix + plugin.colorize(plugin.getMessage("reload-success", "&aPlugin configuration and database connection reloaded successfully!")));
                } catch (Exception e) {
                    sender.sendMessage(prefix + plugin.colorize("&cError reloading plugin: " + e.getMessage()));
                }
            });
            return true;
        }

        if (sub.equals("revoke")) {
            if (args.length < 2) {
                sender.sendMessage(prefix + plugin.colorize("&cUsage: /uniredeemadmin revoke <code>"));
                return true;
            }
            String codeVal = args[1].trim();
            plugin.runTaskAsync(() -> {
                boolean success = plugin.getRedeemManager().revokeCode(codeVal);
                plugin.runTaskSync(() -> {
                    if (success) {
                        sender.sendMessage(prefix + plugin.colorize(plugin.getMessage("code-revoked", "&aCode &e%redeem_code% &ahas been revoked.").replace("%redeem_code%", codeVal)));
                    } else {
                        sender.sendMessage(prefix + plugin.colorize(plugin.getMessage("revocation-failed", "&cFailed to revoke code. Does it exist?")));
                    }
                });
            });
            return true;
        }

        if (sub.equals("generate")) {
            // Usage: /uniredeemadmin generate <code> <maxGlobalUses> <maxUsesPerPlayer> <durationSeconds> <permission> <commands...>
            // Commands split by ";"
            if (args.length < 7) {
                sender.sendMessage(prefix + plugin.colorize("&cUsage: /uniredeemadmin generate <code> <maxGlobalUses> <maxUsesPerPlayer> <durationSeconds> <permission|none> <commands...>"));
                sender.sendMessage(prefix + plugin.colorize("&7Example: /uniredeemadmin generate VIP 50 1 86400 none [CONSOLE] lp user %player_name% parent add vip; [CONSOLE] msg %player_name% congrats"));
                return true;
            }

            String codeVal = args[1].trim();
            int maxGlobal;
            int maxPerPlayer;
            long duration;
            try {
                maxGlobal = Integer.parseInt(args[2]);
                maxPerPlayer = Integer.parseInt(args[3]);
                duration = Long.parseLong(args[4]);
            } catch (NumberFormatException e) {
                sender.sendMessage(prefix + plugin.colorize("&cError: maxGlobalUses, maxUsesPerPlayer, and durationSeconds must be numbers."));
                return true;
            }

            String permission = args[5].equalsIgnoreCase("none") ? "" : args[5].trim();

            // Reconstruct commands from the remaining arguments
            StringBuilder sb = new StringBuilder();
            for (int i = 6; i < args.length; i++) {
                sb.append(args[i]).append(" ");
            }
            String cmdsString = sb.toString().trim();
            String[] splitCmds = cmdsString.split(";");
            List<String> commands = new ArrayList<>();
            for (String cmd : splitCmds) {
                String clean = cmd.trim();
                if (!clean.isEmpty()) {
                    commands.add(clean);
                }
            }

            plugin.runTaskAsync(() -> {
                // Check if code already exists
                if (plugin.getDatabaseManager().getRedeemCode(codeVal) != null) {
                    plugin.runTaskSync(() -> sender.sendMessage(prefix + plugin.colorize(plugin.getMessage("code-already-exists", "&cThat code already exists in the database!"))));
                    return;
                }

                RedeemCode generated = plugin.getRedeemManager().generateCode(codeVal, maxGlobal, maxPerPlayer, duration, permission, commands);
                plugin.runTaskSync(() -> {
                    if (generated != null) {
                        String expiryStr = generated.getExpiryTime() == -1 ? "Never" : new java.util.Date(generated.getExpiryTime()).toString();
                        sender.sendMessage(prefix + plugin.colorize(plugin.getMessage("code-generated", "&aCode &e%redeem_code% &agenerated successfully! Expiry: &e%code_expiry_date%&a.")
                                .replace("%redeem_code%", generated.getCode())
                                .replace("%code_expiry_date%", expiryStr)));
                    } else {
                        sender.sendMessage(prefix + plugin.colorize(plugin.getMessage("generation-failed", "&cFailed to generate redeem code. Check console for details.")));
                    }
                });
            });
            return true;
        }

        sender.sendMessage(prefix + plugin.colorize(plugin.getMessage("admin-usage", "&cUsage: /uniredeemadmin <generate|revoke|reload> [args]")));
        return true;
    }
}
