package com.uniredeem.bukkit.command;

import com.uniredeem.bukkit.BukkitUniRedeem;
import com.uniredeem.common.model.RedeemCode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

public class BukkitTabCompleter
implements TabCompleter {
    private final BukkitUniRedeem plugin;

    public BukkitTabCompleter(BukkitUniRedeem plugin) {
        this.plugin = plugin;
    }

    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        String cmdName = command.getName().toLowerCase();
        if (cmdName.equals("redeem")) {
            if (args.length == 1) {
                ArrayList<String> subs = new ArrayList<String>(Arrays.asList("help"));
                if (sender.hasPermission("uniredeem.admin")) {
                    subs.add("reload");
                }
                return this.filterPrefix(subs, args[0]);
            }
            return Collections.emptyList();
        }
        if (cmdName.equals("uniredeemadmin")) {
            if (!sender.hasPermission("uniredeem.admin")) {
                return Collections.emptyList();
            }
            if (args.length == 1) {
                List<String> adminSubs = Arrays.asList("help", "reload", "list", "generate", "generatebatch", "revoke", "gui");
                return this.filterPrefix(adminSubs, args[0]);
            }
            String sub = args[0].toLowerCase();
            if (sub.equals("revoke") && args.length == 2) {
                List<String> codes = this.plugin.getDatabaseManager().getAllCodes().stream().map(RedeemCode::getCode).collect(Collectors.toList());
                return this.filterPrefix(codes, args[1]);
            }
            if (sub.equals("generate")) {
                if (args.length == 2) {
                    return Collections.singletonList("<code>");
                }
                if (args.length == 3) {
                    return Collections.singletonList("<maxGlobalUses>");
                }
                if (args.length == 4) {
                    return Collections.singletonList("<maxUsesPerPlayer>");
                }
                if (args.length == 5) {
                    return Collections.singletonList("<durationSeconds>");
                }
                if (args.length == 6) {
                    return Arrays.asList("none", "uniredeem.claim");
                }
                if (args.length == 7) {
                    return Arrays.asList("[CONSOLE] give %player_name% diamond 1", "[PLAYER] say Hello", "[PROXY] alert Welcome!");
                }
            }
            if (sub.equals("generatebatch")) {
                if (args.length == 2) {
                    return Arrays.asList("10", "25", "50", "100");
                }
                if (args.length == 3) {
                    return Arrays.asList("PROMO", "GIVEAWAY", "VIP", "none");
                }
                if (args.length == 4) {
                    return Collections.singletonList("<maxGlobalUses>");
                }
                if (args.length == 5) {
                    return Collections.singletonList("<maxUsesPerPlayer>");
                }
                if (args.length == 6) {
                    return Collections.singletonList("<durationSeconds>");
                }
                if (args.length == 7) {
                    return Arrays.asList("none", "uniredeem.claim");
                }
                if (args.length == 8) {
                    return Arrays.asList("[CONSOLE] give %player_name% diamond 1", "[PROXY] alert %player_name% won a prize!");
                }
            }
        }
        return Collections.emptyList();
    }

    private List<String> filterPrefix(List<String> list, String prefix) {
        String lower = prefix.toLowerCase();
        return list.stream().filter(s -> s.toLowerCase().startsWith(lower)).collect(Collectors.toList());
    }
}

