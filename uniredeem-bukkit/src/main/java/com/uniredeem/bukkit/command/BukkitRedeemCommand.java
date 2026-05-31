package com.uniredeem.bukkit.command;

import com.uniredeem.bukkit.BukkitUniRedeem;
import com.uniredeem.common.manager.RedemptionResult;
import com.uniredeem.common.model.RedeemCode;
import com.uniredeem.common.placeholder.PlaceholderParser;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;

public class BukkitRedeemCommand implements CommandExecutor {
    private final BukkitUniRedeem plugin;

    public BukkitRedeemCommand(BukkitUniRedeem plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage(plugin.colorize(plugin.getMessage("prefix", "") + plugin.getMessage("player-only", "&cOnly players can run this command!")));
            return true;
        }

        Player player = (Player) sender;

        if (args.length == 0) {
            player.sendMessage(plugin.colorize(plugin.getMessage("prefix", "") + plugin.getMessage("redeem-usage", "&cUsage: /redeem <code>")));
            return true;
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
            return true;
        }

        if (lowerSub.equals("reload")) {
            if (!player.hasPermission("uniredeem.admin")) {
                // If they lack permission, treat 'reload' as a potential code
                redeemCodeAsync(player, sub);
                return true;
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
            return true;
        }

        redeemCodeAsync(player, sub);
        return true;
    }

    private void redeemCodeAsync(Player player, String codeVal) {
        // Process redemption asynchronously
        plugin.runTaskAsync(() -> {
            // Get code first for placeholder parsing if success (or retrieve later)
            RedeemCode code = plugin.getDatabaseManager().getRedeemCode(codeVal);
            RedemptionResult result = plugin.getRedeemManager().redeemCode(player.getUniqueId(), codeVal);

            plugin.runTaskSync(() -> {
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
        });
    }
}
