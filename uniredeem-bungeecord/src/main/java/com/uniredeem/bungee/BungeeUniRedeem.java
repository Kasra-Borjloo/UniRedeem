// SPDX-License-Identifier: GPL-3.0-only
// Copyright (c) 2026 UniRedeem contributors

package com.uniredeem.bungee;

import com.uniredeem.common.UniRedeemPlatform;
import com.uniredeem.common.UniRedeemPlugin;
import com.uniredeem.common.api.RestServer;
import com.uniredeem.common.database.DatabaseManager;
import com.uniredeem.common.manager.RedeemManager;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import net.md_5.bungee.api.ChatColor;
import net.md_5.bungee.api.connection.ProxiedPlayer;
import net.md_5.bungee.api.event.PluginMessageEvent;
import net.md_5.bungee.api.plugin.Listener;
import net.md_5.bungee.api.plugin.Plugin;
import net.md_5.bungee.config.Configuration;
import net.md_5.bungee.config.ConfigurationProvider;
import net.md_5.bungee.config.YamlConfiguration;
import net.md_5.bungee.event.EventHandler;

public class BungeeUniRedeem extends Plugin implements UniRedeemPlugin, Listener {

  private volatile Configuration config;
  private volatile Configuration messages;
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

    // 4. Register Plugin Message Listener and Channel
    getProxy().getPluginManager().registerListener(this, this);
    getProxy().registerChannel("uniredeem:proxy");

    // 5. Register Commands
    // We'll write Bungee commands next
    getProxy()
        .getPluginManager()
        .registerCommand(this, new com.uniredeem.bungee.command.BungeeRedeemCommand(this));
    getProxy()
        .getPluginManager()
        .registerCommand(this, new com.uniredeem.bungee.command.BungeeUniRedeemAdminCommand(this));

    com.uniredeem.common.runtime.PluginRuntime.get(this);
    getLogger().info("UniRedeem 2 enabled successfully!");
  }

  @Override
  public void onDisable() {
    com.uniredeem.common.runtime.PluginRuntime.stop(this);
    if (restServer != null) {
      restServer.stop();
    }

    if (databaseManager != null) {
      databaseManager.close();
    }

    getProxy().getPluginManager().unregisterListener(this);
    getProxy().unregisterChannel("uniredeem:proxy");

    getLogger().info("UniRedeem BungeeCord Plugin disabled.");
  }

  public void loadConfigs() {
    if (!getDataFolder().exists()) {
      getDataFolder().mkdirs();
    }

    File configFile = new File(getDataFolder(), "config.yml");
    if (!configFile.exists()) {
      try (InputStream in = getResourceAsStream("config.yml")) {
        Files.copy(in, configFile.toPath());
      } catch (IOException e) {
        getLogger().severe("Could not create config.yml: " + e.getMessage());
      }
    }
    try {
      config = ConfigurationProvider.getProvider(YamlConfiguration.class).load(configFile);
    } catch (IOException e) {
      e.printStackTrace();
    }

    File messagesFile = new File(getDataFolder(), "messages.yml");
    if (!messagesFile.exists()) {
      try (InputStream in = getResourceAsStream("messages.yml")) {
        Files.copy(in, messagesFile.toPath());
      } catch (IOException e) {
        getLogger().severe("Could not create messages.yml: " + e.getMessage());
      }
    }
    try {
      messages = ConfigurationProvider.getProvider(YamlConfiguration.class).load(messagesFile);
    } catch (IOException e) {
      e.printStackTrace();
    }
  }

  @EventHandler
  public void onPluginMessage(PluginMessageEvent event) {
    if (!event.getTag().equalsIgnoreCase("uniredeem:proxy")) {
      return;
    }

    event.setCancelled(true);
    if (!(event.getSender() instanceof net.md_5.bungee.api.connection.Server)) return;
    try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(event.getData()))) {
      String command = in.readUTF();
      getLogger().info("Received proxy command execution request: " + command);
      executeProxyCommand(command);
    } catch (IOException e) {
      getLogger().severe("Failed to process proxy plugin message: " + e.getMessage());
    }
  }

  @Override
  public UniRedeemPlatform getPlatform() {
    return UniRedeemPlatform.BUNGEECORD;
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
    getProxy().getScheduler().runAsync(this, runnable);
  }

  @Override
  public void runTaskSync(Runnable runnable) {
    // BungeeCord is primarily async-oriented; we run tasks directly or schedule them
    getProxy().getScheduler().runAsync(this, runnable);
  }

  @Override
  public void executeConsoleCommand(String command) {
    getProxy().getPluginManager().dispatchCommand(getProxy().getConsole(), command);
  }

  @Override
  public void executePlayerCommand(UUID playerUuid, String command) {
    ProxiedPlayer player = getProxy().getPlayer(playerUuid);
    if (player != null) {
      getProxy().getPluginManager().dispatchCommand(player, command);
    }
  }

  @Override
  public void executeProxyCommand(String command) {
    // Runs on proxy console directly
    executeConsoleCommand(command);
  }

  @Override
  public boolean hasPermission(UUID playerUuid, String permission) {
    ProxiedPlayer player = getProxy().getPlayer(playerUuid);
    return player != null && player.hasPermission(permission);
  }

  @Override
  public String getPlayerName(UUID playerUuid) {
    ProxiedPlayer player = getProxy().getPlayer(playerUuid);
    return player != null ? player.getName() : playerUuid.toString();
  }

  @Override
  public String getPlayerIp(UUID playerUuid) {
    ProxiedPlayer player = getProxy().getPlayer(playerUuid);
    return player != null && player.getSocketAddress() != null
        ? player.getSocketAddress().toString()
        : "offline";
  }

  @Override
  public int getPlayerPing(UUID playerUuid) {
    ProxiedPlayer player = getProxy().getPlayer(playerUuid);
    return player != null ? player.getPing() : 0;
  }

  @Override
  public boolean isPlayerOnline(UUID playerUuid) {
    ProxiedPlayer player = getProxy().getPlayer(playerUuid);
    return player != null && player.isConnected();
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
    if (messages.get(path) instanceof List) {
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

  @EventHandler
  public void onJoin(net.md_5.bungee.api.event.PostLoginEvent event) {
    getRedeemManager().deliverPending(event.getPlayer().getUniqueId());
    String version =
        com.uniredeem.common.runtime.PluginRuntime.get(this).updates().availableVersion();
    if (version != null) sendUpdate(event.getPlayer(), version);
  }

  @Override
  public void notifyUpdate(String version) {
    for (ProxiedPlayer player : getProxy().getPlayers()) sendUpdate(player, version);
  }

  private void sendUpdate(ProxiedPlayer player, String version) {
    if (!player.hasPermission("uniredeem.update") && !player.hasPermission("uniredeem.admin"))
      return;
    net.md_5.bungee.api.chat.TextComponent text =
        new net.md_5.bungee.api.chat.TextComponent(
            "UniRedeem " + version + " is available. [Stage update]");
    text.setClickEvent(
        new net.md_5.bungee.api.chat.ClickEvent(
            net.md_5.bungee.api.chat.ClickEvent.Action.RUN_COMMAND,
            "/uniredeemadmin update install"));
    player.sendMessage(text);
  }

  @Override
  public synchronized void reloadServices() {
    String before = getConfigString("database.type", "SQLITE");
    loadConfigs();
    if (!before.equalsIgnoreCase(getConfigString("database.type", "SQLITE")))
      throw new IllegalArgumentException("Storage type changed; restart to apply it safely.");
    restServer.stop();
    restServer = new RestServer(this);
    restServer.start();
  }
}
