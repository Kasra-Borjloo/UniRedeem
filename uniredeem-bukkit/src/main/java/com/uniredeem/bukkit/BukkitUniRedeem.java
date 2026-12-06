package com.uniredeem.bukkit;

import com.uniredeem.bukkit.command.BukkitRedeemCommand;
import com.uniredeem.bukkit.command.BukkitTabCompleter;
import com.uniredeem.bukkit.command.BukkitUniRedeemAdminCommand;
import com.uniredeem.bukkit.gui.AdminGuiListener;
import com.uniredeem.bukkit.placeholder.BukkitPlaceholderExpansion;
import com.uniredeem.common.UniRedeemPlatform;
import com.uniredeem.common.UniRedeemPlugin;
import com.uniredeem.common.api.RestServer;
import com.uniredeem.common.database.DatabaseManager;
import com.uniredeem.common.manager.RedeemManager;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

public class BukkitUniRedeem
extends JavaPlugin
implements UniRedeemPlugin {
    private FileConfiguration config;
    private FileConfiguration messages;
    private DatabaseManager databaseManager;
    private RedeemManager redeemManager;
    private RestServer restServer;

    public void onEnable() {
        this.loadConfigs();
        this.databaseManager = new DatabaseManager(this);
        this.databaseManager.init();
        this.redeemManager = new RedeemManager(this);
        this.restServer = new RestServer(this);
        this.restServer.start();
        BukkitRedeemCommand redeemCmd = new BukkitRedeemCommand(this);
        BukkitUniRedeemAdminCommand adminCmd = new BukkitUniRedeemAdminCommand(this);
        BukkitTabCompleter tabCompleter = new BukkitTabCompleter(this);
        this.getCommand("redeem").setExecutor((CommandExecutor)redeemCmd);
        this.getCommand("redeem").setTabCompleter((TabCompleter)tabCompleter);
        this.getCommand("uniredeemadmin").setExecutor((CommandExecutor)adminCmd);
        this.getCommand("uniredeemadmin").setTabCompleter((TabCompleter)tabCompleter);
        this.getServer().getPluginManager().registerEvents((Listener)new AdminGuiListener(this), (Plugin)this);
        this.getServer().getMessenger().registerOutgoingPluginChannel((Plugin)this, "uniredeem:proxy");
        if (Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            new BukkitPlaceholderExpansion(this).register();
            this.getLogger().info("Successfully hooked into PlaceholderAPI.");
        }
        this.getLogger().info("UniRedeem Bukkit/Paper Plugin enabled successfully!");
    }

    public void onDisable() {
        if (this.restServer != null) {
            this.restServer.stop();
        }
        if (this.databaseManager != null) {
            this.databaseManager.close();
        }
        this.getServer().getMessenger().unregisterOutgoingPluginChannel((Plugin)this);
        this.getLogger().info("UniRedeem Bukkit/Paper Plugin disabled.");
    }

    public void loadConfigs() {
        this.saveDefaultConfig();
        File configFile = new File(this.getDataFolder(), "config.yml");
        this.config = YamlConfiguration.loadConfiguration((File)configFile);
        File messagesFile = new File(this.getDataFolder(), "messages.yml");
        if (!messagesFile.exists()) {
            this.saveResource("messages.yml", false);
        }
        this.messages = YamlConfiguration.loadConfiguration((File)messagesFile);
    }

    @Override
    public UniRedeemPlatform getPlatform() {
        return UniRedeemPlatform.BUKKIT;
    }

    @Override
    public DatabaseManager getDatabaseManager() {
        return this.databaseManager;
    }

    @Override
    public RedeemManager getRedeemManager() {
        return this.redeemManager;
    }

    @Override
    public void runTaskAsync(Runnable runnable) {
        this.getServer().getScheduler().runTaskAsynchronously((Plugin)this, runnable);
    }

    @Override
    public void runTaskSync(Runnable runnable) {
        this.getServer().getScheduler().runTask((Plugin)this, runnable);
    }

    @Override
    public void executeConsoleCommand(String command) {
        this.getServer().dispatchCommand((CommandSender)this.getServer().getConsoleSender(), command);
    }

    @Override
    public void executePlayerCommand(UUID playerUuid, String command) {
        Player player = this.getServer().getPlayer(playerUuid);
        if (player != null) {
            player.performCommand(command);
        }
    }

    @Override
    public void executeProxyCommand(String command) {
        Player player = this.getServer().getOnlinePlayers().stream().findFirst().orElse(null);
        if (player != null) {
            try {
                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                DataOutputStream dos = new DataOutputStream(baos);
                dos.writeUTF(command);
                player.sendPluginMessage((Plugin)this, "uniredeem:proxy", baos.toByteArray());
            }
            catch (IOException e) {
                this.getLogger().severe("Failed to send proxy command: " + e.getMessage());
            }
        } else {
            this.getLogger().warning("No players online to forward proxy command: " + command);
        }
    }

    @Override
    public boolean hasPermission(UUID playerUuid, String permission) {
        Player player = this.getServer().getPlayer(playerUuid);
        return player != null && player.hasPermission(permission);
    }

    @Override
    public String getPlayerName(UUID playerUuid) {
        Player player = this.getServer().getPlayer(playerUuid);
        if (player != null) {
            return player.getName();
        }
        return Bukkit.getOfflinePlayer((UUID)playerUuid).getName();
    }

    @Override
    public String getPlayerIp(UUID playerUuid) {
        Player player = this.getServer().getPlayer(playerUuid);
        return player != null && player.getAddress() != null ? player.getAddress().getHostString() : "offline";
    }

    @Override
    public int getPlayerPing(UUID playerUuid) {
        Player player = this.getServer().getPlayer(playerUuid);
        if (player == null) {
            return 0;
        }
        try {
            return player.getPing();
        }
        catch (NoSuchMethodError e) {
            try {
                Object craftPlayer = player.getClass().getMethod("getHandle", new Class[0]).invoke(player, new Object[0]);
                return (Integer)craftPlayer.getClass().getField("ping").get(craftPlayer);
            }
            catch (Exception ex) {
                return 0;
            }
        }
    }

    @Override
    public boolean isPlayerOnline(UUID playerUuid) {
        Player player = this.getServer().getPlayer(playerUuid);
        return player != null && player.isOnline();
    }

    @Override
    public String getConfigString(String path, String def) {
        return this.config.getString(path, def);
    }

    @Override
    public int getConfigInt(String path, int def) {
        return this.config.getInt(path, def);
    }

    @Override
    public boolean getConfigBoolean(String path, boolean def) {
        return this.config.getBoolean(path, def);
    }

    @Override
    public List<String> getConfigStringList(String path) {
        return this.config.getStringList(path);
    }

    @Override
    public String getMessage(String path, String def) {
        return this.messages.getString(path, def);
    }

    public List<String> getMessageList(String path) {
        if (this.messages.isList(path)) {
            return this.messages.getStringList(path);
        }
        String single = this.messages.getString(path);
        if (single == null) {
            return Collections.emptyList();
        }
        return Collections.singletonList(single);
    }

    public String colorize(String message) {
        if (message == null) {
            return "";
        }
        return ChatColor.translateAlternateColorCodes((char)'&', (String)message);
    }
}

