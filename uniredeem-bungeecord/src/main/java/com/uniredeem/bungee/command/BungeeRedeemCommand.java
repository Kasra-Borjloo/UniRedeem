package com.uniredeem.bungee.command;

import com.uniredeem.bungee.BungeeUniRedeem;
import com.uniredeem.common.manager.RedemptionResult;
import com.uniredeem.common.model.RedeemCode;
import com.uniredeem.common.placeholder.PlaceholderParser;
import net.md_5.bungee.api.CommandSender;
import net.md_5.bungee.api.connection.ProxiedPlayer;
import net.md_5.bungee.api.plugin.Command;

import java.util.List;

public class BungeeRedeemCommand extends Command {
    private final BungeeUniRedeem plugin;

    public BungeeRedeemCommand(BungeeUniRedeem plugin) {
        super("redeem");
        this.plugin = plugin;
    }

    @Override
    public void execute(CommandSender sender, String[] args) {
        if (!(sender instanceof ProxiedPlayer)) {
            sender.sendMessage(plugin.colorize(plugin.getMessage("prefix", "") + plugin.getMessage("player-only", "&cOnly players can run this command!")));
            return;
        }

        ProxiedPlayer player = (ProxiedPlayer) sender;

        if (args.length == 0) {
            player.sendMessage(plugin.colorize(plugin.getMessage("prefix", "") + plugin.getMessage("redeem-usage", "&cUsage: /redeem <code>")));
            return;
        }

        String sub = args[0].trim();
        String lowerSub = sub.toLowerCase();

        if (lowerSub.equals("help")) {
            player.sendMessage(plugin.colorize("&e&l=== UniRedeem Player Help ==="));
            player.sendMessage(plugin.colorize("&b/redeem <code> &7- Claim a redeem code."));
            player.sendMessage(plugin.colorize("&b/redeem help &7- Show this help menu."));
            if (player.hasPermission("uniredeem.admin")) {
                player.sendMessage(plugin.colorize("&c/redeem reload &7- Reload plugin configurations (Admin)."));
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
                    String prefix = plugin.colorize(plugin.getMessage("prefix", ""));
                    player.sendMessage(prefix + plugin.colorize(plugin.getMessage("reload-success", "&aPlugin configuration and database connection reloaded successfully!")));
                } catch (Exception e) {
                    player.sendMessage(plugin.colorize("&cError reloading plugin: " + e.getMessage()));
                }
            });
            return;
        }

        redeemCodeAsync(player, sub);
    }

    private void redeemCodeAsync(ProxiedPlayer player, String codeVal) {
        // Process asynchronously
        plugin.runTaskAsync(() -> {
            RedeemCode code = plugin.getDatabaseManager().getRedeemCode(codeVal);
            RedemptionResult result = plugin.getRedeemManager().redeemCode(player.getUniqueId(), codeVal);

            String prefix = plugin.colorize(plugin.getMessage("prefix", ""));
            switch (result) {
                case SUCCESS:
                    List<String> successLines = plugin.getMessageList("redeem-success");
                    for (String line : successLines) {
                        String parsed = PlaceholderParser.parse(line, plugin, player.getUniqueId(), code);
                        player.sendMessage(plugin.colorize(parsed));
                    }
                    break;
                case CODE_NOT_FOUND:
                    player.sendMessage(prefix + plugin.colorize(plugin.getMessage("code-not-found", "&cThe redeem code you entered is invalid.")));
                    break;
                case CODE_EXPIRED:
                    player.sendMessage(prefix + plugin.colorize(plugin.getMessage("code-expired", "&cThis redeem code has expired.")));
                    break;
                case GLOBAL_LIMIT_REACHED:
                    player.sendMessage(prefix + plugin.colorize(plugin.getMessage("global-limit-reached", "&cThis redeem code has reached its maximum global uses limit.")));
                    break;
                case PLAYER_LIMIT_REACHED:
                    player.sendMessage(prefix + plugin.colorize(plugin.getMessage("player-limit-reached", "&cYou have already redeemed this code the maximum number of times allowed.")));
                    break;
                case NO_PERMISSION:
                    player.sendMessage(prefix + plugin.colorize(plugin.getMessage("no-permission", "&cYou do not have permission to claim this code.")));
                    break;
                case DATABASE_ERROR:
                    player.sendMessage(prefix + plugin.colorize(plugin.getMessage("database-error", "&cAn error occurred while communicating with the database.")));
                    break;
            }
        });
    }
}
