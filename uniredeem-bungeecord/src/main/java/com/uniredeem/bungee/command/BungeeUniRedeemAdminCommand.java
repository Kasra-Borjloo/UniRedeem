package com.uniredeem.bungee.command;

import com.uniredeem.bungee.BungeeUniRedeem;
import com.uniredeem.common.model.RedeemCode;
import net.md_5.bungee.api.CommandSender;
import net.md_5.bungee.api.plugin.Command;

import java.util.ArrayList;
import java.util.List;

public class BungeeUniRedeemAdminCommand extends Command {
    private final BungeeUniRedeem plugin;

    public BungeeUniRedeemAdminCommand(BungeeUniRedeem plugin) {
        super("uniredeemadmin", "uniredeem.admin");
        this.plugin = plugin;
    }

    @Override
    public void execute(CommandSender sender, String[] args) {
        String prefix = plugin.colorize(plugin.getMessage("prefix", ""));

        if (args.length == 0) {
            sender.sendMessage(prefix + plugin.colorize(plugin.getMessage("admin-usage", "&cUsage: /uniredeemadmin <generate|revoke|reload> [args]")));
            return;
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
            return;
        }

        if (sub.equals("revoke")) {
            if (args.length < 2) {
                sender.sendMessage(prefix + plugin.colorize("&cUsage: /uniredeemadmin revoke <code>"));
                return;
            }
            String codeVal = args[1].trim();
            plugin.runTaskAsync(() -> {
                boolean success = plugin.getRedeemManager().revokeCode(codeVal);
                if (success) {
                    sender.sendMessage(prefix + plugin.colorize(plugin.getMessage("code-revoked", "&aCode &e%redeem_code% &ahas been revoked.").replace("%redeem_code%", codeVal)));
                } else {
                    sender.sendMessage(prefix + plugin.colorize(plugin.getMessage("revocation-failed", "&cFailed to revoke code. Does it exist?")));
                }
            });
            return;
        }

        if (sub.equals("generate")) {
            if (args.length < 7) {
                sender.sendMessage(prefix + plugin.colorize("&cUsage: /uniredeemadmin generate <code> <maxGlobalUses> <maxUsesPerPlayer> <durationSeconds> <permission|none> <commands...>"));
                sender.sendMessage(prefix + plugin.colorize("&7Example: /uniredeemadmin generate VIP 50 1 86400 none [CONSOLE] alert %player_name% got VIP"));
                return;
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
                return;
            }

            String permission = args[5].equalsIgnoreCase("none") ? "" : args[5].trim();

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
                if (plugin.getDatabaseManager().getRedeemCode(codeVal) != null) {
                    sender.sendMessage(prefix + plugin.colorize(plugin.getMessage("code-already-exists", "&cThat code already exists in the database!")));
                    return;
                }

                RedeemCode generated = plugin.getRedeemManager().generateCode(codeVal, maxGlobal, maxPerPlayer, duration, permission, commands);
                if (generated != null) {
                    String expiryStr = generated.getExpiryTime() == -1 ? "Never" : new java.util.Date(generated.getExpiryTime()).toString();
                    sender.sendMessage(prefix + plugin.colorize(plugin.getMessage("code-generated", "&aCode &e%redeem_code% &agenerated successfully! Expiry: &e%code_expiry_date%&a.")
                            .replace("%redeem_code%", generated.getCode())
                            .replace("%code_expiry_date%", expiryStr)));
                } else {
                    sender.sendMessage(prefix + plugin.colorize(plugin.getMessage("generation-failed", "&cFailed to generate redeem code. Check console for details.")));
                }
            });
            return;
        }

        sender.sendMessage(prefix + plugin.colorize(plugin.getMessage("admin-usage", "&cUsage: /uniredeemadmin <generate|revoke|reload> [args]")));
    }
}
