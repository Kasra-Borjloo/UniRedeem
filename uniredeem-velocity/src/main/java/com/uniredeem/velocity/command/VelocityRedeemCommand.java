package com.uniredeem.velocity.command;

import com.uniredeem.common.manager.RedemptionResult;
import com.uniredeem.common.model.RedeemCode;
import com.uniredeem.common.placeholder.PlaceholderParser;
import com.uniredeem.velocity.VelocityUniRedeem;
import com.velocitypowered.api.command.SimpleCommand;
import com.velocitypowered.api.proxy.Player;

import java.util.List;

public class VelocityRedeemCommand implements SimpleCommand {
    private final VelocityUniRedeem plugin;

    public VelocityRedeemCommand(VelocityUniRedeem plugin) {
        this.plugin = plugin;
    }

    @Override
    public void execute(Invocation invocation) {
        if (!(invocation.source() instanceof Player)) {
            invocation.source().sendMessage(plugin.deserialize(
                    plugin.getMessage("prefix", "") + plugin.getMessage("player-only", "&cOnly players can run this command!")
            ));
            return;
        }

        Player player = (Player) invocation.source();
        String[] args = invocation.arguments();

        if (args.length == 0) {
            player.sendMessage(plugin.deserialize(
                    plugin.getMessage("prefix", "") + plugin.getMessage("redeem-usage", "&cUsage: /redeem <code>")
            ));
            return;
        }

        String sub = args[0].trim();
        String lowerSub = sub.toLowerCase();

        if (lowerSub.equals("help")) {
            player.sendMessage(plugin.deserialize("&e&l=== UniRedeem Player Help ==="));
            player.sendMessage(plugin.deserialize("&b/redeem <code> &7- Claim a redeem code."));
            player.sendMessage(plugin.deserialize("&b/redeem help &7- Show this help menu."));
            if (player.hasPermission("uniredeem.admin")) {
                player.sendMessage(plugin.deserialize("&c/redeem reload &7- Reload plugin configurations (Admin)."));
            }
            return;
        }

        if (lowerSub.equals("reload")) {
            if (!player.hasPermission("uniredeem.admin")) {
                redeemCodeAsync(player, sub);
                return;
            }

            plugin.runTaskAsync(() -> {
                try {
                    plugin.loadConfigs();
                    plugin.getDatabaseManager().close();
                    plugin.getDatabaseManager().init();
                    String prefix = plugin.getMessage("prefix", "");
                    player.sendMessage(plugin.deserialize(prefix + plugin.getMessage("reload-success", "&aPlugin configuration and database connection reloaded successfully!")));
                } catch (Exception e) {
                    player.sendMessage(plugin.deserialize("&cError reloading plugin: " + e.getMessage()));
                }
            });
            return;
        }

        redeemCodeAsync(player, sub);
    }

    private void redeemCodeAsync(Player player, String codeVal) {
        // Process asynchronously
        plugin.runTaskAsync(() -> {
            RedeemCode code = plugin.getDatabaseManager().getRedeemCode(codeVal);
            RedemptionResult result = plugin.getRedeemManager().redeemCode(player.getUniqueId(), codeVal);

            String prefix = plugin.getMessage("prefix", "");
            switch (result) {
                case SUCCESS:
                    List<String> successLines = plugin.getMessageList("redeem-success");
                    for (String line : successLines) {
                        String parsed = PlaceholderParser.parse(line, plugin, player.getUniqueId(), code);
                        player.sendMessage(plugin.deserialize(parsed));
                    }
                    break;
                case CODE_NOT_FOUND:
                    player.sendMessage(plugin.deserialize(prefix + plugin.getMessage("code-not-found", "&cThe redeem code you entered is invalid.")));
                    break;
                case CODE_EXPIRED:
                    player.sendMessage(plugin.deserialize(prefix + plugin.getMessage("code-expired", "&cThis redeem code has expired.")));
                    break;
                case GLOBAL_LIMIT_REACHED:
                    player.sendMessage(plugin.deserialize(prefix + plugin.getMessage("global-limit-reached", "&cThis redeem code has reached its maximum global uses limit.")));
                    break;
                case PLAYER_LIMIT_REACHED:
                    player.sendMessage(plugin.deserialize(prefix + plugin.getMessage("player-limit-reached", "&cYou have already redeemed this code the maximum number of times allowed.")));
                    break;
                case NO_PERMISSION:
                    player.sendMessage(plugin.deserialize(prefix + plugin.getMessage("no-permission", "&cYou do not have permission to claim this code.")));
                    break;
                case DATABASE_ERROR:
                    player.sendMessage(plugin.deserialize(prefix + plugin.getMessage("database-error", "&cAn error occurred while communicating with the database.")));
                    break;
            }
        });
    }
}
