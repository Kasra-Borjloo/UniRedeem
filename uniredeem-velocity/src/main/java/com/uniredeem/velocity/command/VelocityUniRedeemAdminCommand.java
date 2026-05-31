package com.uniredeem.velocity.command;

import com.uniredeem.common.model.RedeemCode;
import com.uniredeem.velocity.VelocityUniRedeem;
import com.velocitypowered.api.command.SimpleCommand;

import java.util.ArrayList;
import java.util.List;

public class VelocityUniRedeemAdminCommand implements SimpleCommand {
    private final VelocityUniRedeem plugin;

    public VelocityUniRedeemAdminCommand(VelocityUniRedeem plugin) {
        this.plugin = plugin;
    }

    @Override
    public void execute(Invocation invocation) {
        if (!invocation.source().hasPermission("uniredeem.admin")) {
            invocation.source().sendMessage(plugin.deserialize(
                    plugin.getMessage("prefix", "") + plugin.getMessage("no-permission", "&cYou do not have permission to claim this code.")
            ));
            return;
        }

        String prefix = plugin.getMessage("prefix", "");
        String[] args = invocation.arguments();

        if (args.length == 0) {
            invocation.source().sendMessage(plugin.deserialize(
                    prefix + plugin.getMessage("admin-usage", "&cUsage: /uniredeemadmin <generate|revoke|reload> [args]")
            ));
            return;
        }

        String sub = args[0].toLowerCase();
        if (sub.equals("reload")) {
            plugin.runTaskAsync(() -> {
                try {
                    plugin.loadConfigs();
                    plugin.getDatabaseManager().close();
                    plugin.getDatabaseManager().init();
                    invocation.source().sendMessage(plugin.deserialize(
                            prefix + plugin.getMessage("reload-success", "&aPlugin configuration and database connection reloaded successfully!")
                    ));
                } catch (Exception e) {
                    invocation.source().sendMessage(plugin.deserialize(prefix + "&cError reloading plugin: " + e.getMessage()));
                }
            });
            return;
        }

        if (sub.equals("revoke")) {
            if (args.length < 2) {
                invocation.source().sendMessage(plugin.deserialize(prefix + "&cUsage: /uniredeemadmin revoke <code>"));
                return;
            }
            String codeVal = args[1].trim();
            plugin.runTaskAsync(() -> {
                boolean success = plugin.getRedeemManager().revokeCode(codeVal);
                if (success) {
                    invocation.source().sendMessage(plugin.deserialize(
                            prefix + plugin.getMessage("code-revoked", "&aCode &e%redeem_code% &ahas been revoked.").replace("%redeem_code%", codeVal)
                    ));
                } else {
                    invocation.source().sendMessage(plugin.deserialize(
                            prefix + plugin.getMessage("revocation-failed", "&cFailed to revoke code. Does it exist?")
                    ));
                }
            });
            return;
        }

        if (sub.equals("generate")) {
            if (args.length < 7) {
                invocation.source().sendMessage(plugin.deserialize(prefix + "&cUsage: /uniredeemadmin generate <code> <maxGlobalUses> <maxUsesPerPlayer> <durationSeconds> <permission|none> <commands...>"));
                invocation.source().sendMessage(plugin.deserialize(prefix + "&7Example: /uniredeemadmin generate VIP 50 1 86400 none [CONSOLE] alert %player_name% got VIP"));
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
                invocation.source().sendMessage(plugin.deserialize(prefix + "&cError: maxGlobalUses, maxUsesPerPlayer, and durationSeconds must be numbers."));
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
                    invocation.source().sendMessage(plugin.deserialize(prefix + plugin.getMessage("code-already-exists", "&cThat code already exists in the database!")));
                    return;
                }

                RedeemCode generated = plugin.getRedeemManager().generateCode(codeVal, maxGlobal, maxPerPlayer, duration, permission, commands);
                if (generated != null) {
                    String expiryStr = generated.getExpiryTime() == -1 ? "Never" : new java.util.Date(generated.getExpiryTime()).toString();
                    invocation.source().sendMessage(plugin.deserialize(
                            prefix + plugin.getMessage("code-generated", "&aCode &e%redeem_code% &agenerated successfully! Expiry: &e%code_expiry_date%&a.")
                                    .replace("%redeem_code%", generated.getCode())
                                    .replace("%code_expiry_date%", expiryStr)
                    ));
                } else {
                    invocation.source().sendMessage(plugin.deserialize(prefix + plugin.getMessage("generation-failed", "&cFailed to generate redeem code. Check console for details.")));
                }
            });
            return;
        }

        invocation.source().sendMessage(plugin.deserialize(prefix + plugin.getMessage("admin-usage", "&cUsage: /uniredeemadmin <generate|revoke|reload> [args]")));
    }
}
