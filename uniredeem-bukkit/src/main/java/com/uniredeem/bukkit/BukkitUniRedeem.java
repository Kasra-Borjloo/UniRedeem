package com.uniredeem.bukkit;

import com.uniredeem.bukkit.command.BukkitRedeemCommand;
import com.uniredeem.bukkit.command.BukkitUniRedeemAdminCommand;
import com.uniredeem.bukkit.placeholder.BukkitPlaceholderExpansion;
import com.uniredeem.common.UniRedeemPlatform;
import com.uniredeem.common.UniRedeemPlugin;
import com.uniredeem.common.api.RestServer;
import com.uniredeem.common.database.DatabaseManager;
import com.uniredeem.common.manager.RedeemManager;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.logging.Logger;

public class BukkitUniRedeem extends JavaPlugin implements UniRedeemPlugin {

    private FileConfiguration config;
    private FileConfiguration messages;
    private DatabaseManager databaseManager;
    private RedeemManager redeemManager;
    private RestServer restServer;

    @Override
    public void onEnable() {
        // 1. Load Configurations
        loadConfigs();

        // 2. Initialize Database & Managers
        databaseManager = new DatabaseManager(this);
        databaseManager.init();

        redeemManager = new RedeemManager(this);

        // 3. Start REST API HTTP Server
        restServer = new RestServer(this);
        restServer.start();

        // 4. Register Commands
        getCommand("redeem").setExecutor(new BukkitRedeemCommand(this));
        getCommand("uniredeemadmin").setExecutor(new BukkitUniRedeemAdminCommand(this));

        // 5. Register Outgoing Plugin Messaging Channel for Proxy Commands
        getServer().getMessenger().registerOutgoingPluginChannel(this, "uniredeem:proxy");

        // 6. Hook into PlaceholderAPI if present
        if (Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            new BukkitPlaceholderExpansion(this).register();
            getLogger().info("Successfully hooked into PlaceholderAPI.");
        }

        getLogger().info("UniRedeem Bukkit/Paper Plugin enabled successfully!");
    }

    @Override
    public void onDisable() {
        // Stop REST Server
        if (restServer != null) {
            restServer.stop();
        }

        // Close Database connections
        if (databaseManager != null) {
            databaseManager.close();
        }

        // Unregister plugin messaging channels
        getServer().getMessenger().unregisterOutgoingPluginChannel(this);

        getLogger().info("UniRedeem Bukkit/Paper Plugin disabled.");
    }

    public void loadConfigs() {
        saveDefaultConfig();
        File configFile = new File(getDataFolder(), "config.yml");
        config = YamlConfiguration.loadConfiguration(configFile);

        File messagesFile = new File(getDataFolder(), "messages.yml");
        if (!messagesFile.exists()) {
            saveResource("messages.yml", false);
        }
        messages = YamlConfiguration.loadConfiguration(messagesFile);
    }

    @Override
    public UniRedeemPlatform getPlatform() {
        return UniRedeemPlatform.BUKKIT;
    }

    @Override
    public DatabaseManager getDatabaseManager() {
        return databaseManager;
    }

    @Override
    public RedeemManager getRedeemManager() {
        return redeemManager;
    }

    @Override
    public void runTaskAsync(Runnable runnable) {
        getServer().getScheduler().runTaskAsynchronously(this, runnable);
    }

    @Override
    public void runTaskSync(Runnable runnable) {
        getServer().getScheduler().runTask(this, runnable);
    }

    @Override
    public void executeConsoleCommand(String command) {
        getServer().dispatchCommand(getServer().getConsoleSender(), command);
    }

    @Override
    public void executePlayerCommand(UUID playerUuid, String command) {
        Player player = getServer().getPlayer(playerUuid);
        if (player != null) {
            player.performCommand(command);
        }
    }

    @Override
    public void executeProxyCommand(String command) {
        // Send command to Proxy using Plugin Messaging
        Player player = getServer().getOnlinePlayers().stream().findFirst().orElse(null);
        if (player != null) {
            try {
                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                DataOutputStream dos = new DataOutputStream(baos);
                dos.writeUTF(command);
                player.sendPluginMessage(this, "uniredeem:proxy", baos.toByteArray());
            } catch (IOException e) {
                getLogger().severe("Failed to send proxy command: " + e.getMessage());
            }
        } else {
            getLogger().warning("No players online to forward proxy command: " + command);
        }
    }

    @Override
    public boolean hasPermission(UUID playerUuid, String permission) {
        Player player = getServer().getPlayer(playerUuid);
        return player != null && player.hasPermission(permission);
    }

    @Override
    public String getPlayerName(UUID playerUuid) {
        Player player = getServer().getPlayer(playerUuid);
        if (player != null) {
            return player.getName();
        }
        return Bukkit.getOfflinePlayer(playerUuid).getName();
    }

    @Override
    public String getPlayerIp(UUID playerUuid) {
        Player player = getServer().getPlayer(playerUuid);
        return player != null && player.getAddress() != null ? player.getAddress().getHostString() : "offline";
    }

    @Override
    public int getPlayerPing(UUID playerUuid) {
        Player player = getServer().getPlayer(playerUuid);
        if (player == null) return 0;
        try {
            return player.getPing();
        } catch (NoSuchMethodError e) {
            try {
                Object craftPlayer = player.getClass().getMethod("getHandle").invoke(player);
                return (int) craftPlayer.getClass().getField("ping").get(craftPlayer);
            } catch (Exception ex) {
                return 0;
            }
        }
    }

    @Override
    public boolean isPlayerOnline(UUID playerUuid) {
        Player player = getServer().getPlayer(playerUuid);
        return player != null && player.isOnline();
    }

    @Override
    public String getConfigString(String path, String def) {
        return config.getString(path, def);
    }

    @Override
    public int getConfigInt(String path, int def) {
        return config.getInt(path, def);
    }

    @Override
    public boolean getConfigBoolean(String path, boolean def) {
        return config.getBoolean(path, def);
    }

    @Override
    public List<String> getConfigStringList(String path) {
        return config.getStringList(path);
    }

    @Override
    public String getMessage(String path, String def) {
        return messages.getString(path, def);
    }

    public List<String> getMessageList(String path) {
        if (messages.isList(path)) {
            return messages.getStringList(path);
        }
        String single = messages.getString(path);
        if (single == null) return Collections.emptyList();
        return Collections.singletonList(single);
    }

    public String colorize(String message) {
        if (message == null) return "";
        return ChatColor.translateAlternateColorCodes('&', message);
    }
}
