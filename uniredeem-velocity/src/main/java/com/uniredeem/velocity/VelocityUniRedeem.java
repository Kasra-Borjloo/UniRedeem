// SPDX-License-Identifier: GPL-3.0-only
// Copyright (c) 2026 UniRedeem contributors

package com.uniredeem.velocity;

import com.google.inject.Inject;
import com.uniredeem.common.UniRedeemPlatform;
import com.uniredeem.common.UniRedeemPlugin;
import com.uniredeem.common.api.RestServer;
import com.uniredeem.common.database.DatabaseManager;
import com.uniredeem.common.manager.RedeemManager;
import com.velocitypowered.api.command.CommandManager;
import com.velocitypowered.api.command.CommandMeta;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.connection.PluginMessageEvent;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.event.proxy.ProxyShutdownEvent;
import com.velocitypowered.api.plugin.Plugin;
import com.velocitypowered.api.plugin.annotation.DataDirectory;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.messages.MinecraftChannelIdentifier;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Logger;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.yaml.snakeyaml.Yaml;

@Plugin(
    id = "uniredeem",
    name = "UniRedeem",
    version = "2.0.0",
    description = "Universal Minecraft Redeem Code Plugin",
    authors = {"Antigravity"})
public class VelocityUniRedeem implements UniRedeemPlugin {

  private final ProxyServer server;
  private final Logger logger;
  private final Path dataDirectory;

  private volatile Map<String, Object> configMap;
  private volatile Map<String, Object> messagesMap;
  private DatabaseManager databaseManager;
  private RedeemManager redeemManager;
  private RestServer restServer;

  public static final MinecraftChannelIdentifier PROXY_CHANNEL =
      MinecraftChannelIdentifier.from("uniredeem:proxy");

  @Inject
  public VelocityUniRedeem(
      ProxyServer server, org.slf4j.Logger logger, @DataDirectory Path dataDirectory) {
    this.server = server;
    this.logger = Logger.getLogger("UniRedeem");
    this.dataDirectory = dataDirectory;
  }

  @Subscribe
  public void onProxyInitialization(ProxyInitializeEvent event) {
    // 1. Load configs
    loadConfigs();

    // 2. Initialize Database & Managers
    databaseManager = new DatabaseManager(this);
    databaseManager.init();

    redeemManager = new RedeemManager(this);

    // 3. Start REST API HTTP Server
    restServer = new RestServer(this);
    restServer.start();

    // 4. Register Plugin Channel
    server.getChannelRegistrar().register(PROXY_CHANNEL);

    // 5. Register Commands
    CommandManager cmdManager = server.getCommandManager();

    CommandMeta redeemMeta = cmdManager.metaBuilder("redeem").plugin(this).build();
    cmdManager.register(redeemMeta, new com.uniredeem.velocity.command.VelocityRedeemCommand(this));

    CommandMeta adminMeta = cmdManager.metaBuilder("uniredeemadmin").plugin(this).build();
    cmdManager.register(
        adminMeta, new com.uniredeem.velocity.command.VelocityUniRedeemAdminCommand(this));

    com.uniredeem.common.runtime.PluginRuntime.get(this);
    logger.info("UniRedeem 2 enabled successfully!");
  }

  @Subscribe
  public void onProxyShutdown(ProxyShutdownEvent event) {
    com.uniredeem.common.runtime.PluginRuntime.stop(this);
    if (restServer != null) {
      restServer.stop();
    }

    if (databaseManager != null) {
      databaseManager.close();
    }

    server.getChannelRegistrar().unregister(PROXY_CHANNEL);
    logger.info("UniRedeem Velocity Plugin disabled.");
  }

  public void loadConfigs() {
    File folder = dataDirectory.toFile();
    if (!folder.exists()) {
      folder.mkdirs();
    }

    File configFile = new File(folder, "config.yml");
    if (!configFile.exists()) {
      try (InputStream in = getClass().getResourceAsStream("/config.yml")) {
        Files.copy(in, configFile.toPath());
      } catch (IOException e) {
        logger.severe("Could not create config.yml: " + e.getMessage());
      }
    }

    File messagesFile = new File(folder, "messages.yml");
    if (!messagesFile.exists()) {
      try (InputStream in = getClass().getResourceAsStream("/messages.yml")) {
        Files.copy(in, messagesFile.toPath());
      } catch (IOException e) {
        logger.severe("Could not create messages.yml: " + e.getMessage());
      }
    }

    Yaml yaml = new Yaml();
    try (java.io.FileReader fr = new java.io.FileReader(configFile)) {
      configMap = yaml.load(fr);
    } catch (IOException e) {
      e.printStackTrace();
    }

    try (java.io.FileReader fr = new java.io.FileReader(messagesFile)) {
      messagesMap = yaml.load(fr);
    } catch (IOException e) {
      e.printStackTrace();
    }
  }

  @Subscribe
  public void onPluginMessage(PluginMessageEvent event) {
    if (!event.getIdentifier().equals(PROXY_CHANNEL)) {
      return;
    }

    event.setResult(PluginMessageEvent.ForwardResult.handled());
    if (!(event.getSource() instanceof com.velocitypowered.api.proxy.ServerConnection)) return;
    try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(event.getData()))) {
      String command = in.readUTF();
      logger.info("Received proxy command execution request: " + command);
      executeProxyCommand(command);
    } catch (IOException e) {
      logger.severe("Failed to read proxy command from message: " + e.getMessage());
    }
  }

  @Override
  public UniRedeemPlatform getPlatform() {
    return UniRedeemPlatform.VELOCITY;
  }

  @Override
  public File getDataFolder() {
    return dataDirectory.toFile();
  }

  @Override
  public Logger getLogger() {
    return logger;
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
    server.getScheduler().buildTask(this, runnable).schedule();
  }

  @Override
  public void runTaskSync(Runnable runnable) {
    // Velocity handles all scheduler executions asynchronously or via executors
    server.getScheduler().buildTask(this, runnable).schedule();
  }

  @Override
  public void executeConsoleCommand(String command) {
    server.getCommandManager().executeAsync(server.getConsoleCommandSource(), command);
  }

  @Override
  public void executePlayerCommand(UUID playerUuid, String command) {
    server
        .getPlayer(playerUuid)
        .ifPresent(player -> server.getCommandManager().executeAsync(player, command));
  }

  @Override
  public void executeProxyCommand(String command) {
    executeConsoleCommand(command);
  }

  @Override
  public boolean hasPermission(UUID playerUuid, String permission) {
    return server
        .getPlayer(playerUuid)
        .map(player -> player.hasPermission(permission))
        .orElse(false);
  }

  @Override
  public String getPlayerName(UUID playerUuid) {
    return server.getPlayer(playerUuid).map(Player::getUsername).orElse(playerUuid.toString());
  }

  @Override
  public String getPlayerIp(UUID playerUuid) {
    return server
        .getPlayer(playerUuid)
        .map(player -> player.getRemoteAddress().getHostString())
        .orElse("offline");
  }

  @Override
  public int getPlayerPing(UUID playerUuid) {
    return server.getPlayer(playerUuid).map(player -> (int) player.getPing()).orElse(0);
  }

  @Override
  public boolean isPlayerOnline(UUID playerUuid) {
    return server.getPlayer(playerUuid).isPresent();
  }

  @SuppressWarnings("unchecked")
  private Object getNestedValue(Map<String, Object> map, String path) {
    if (map == null) return null;
    String[] parts = path.split("\\.");
    Map<String, Object> current = map;
    for (int i = 0; i < parts.length - 1; i++) {
      Object obj = current.get(parts[i]);
      if (obj instanceof Map) {
        current = (Map<String, Object>) obj;
      } else {
        return null;
      }
    }
    return current.get(parts[parts.length - 1]);
  }

  @Override
  public String getConfigString(String path, String def) {
    Object val = getNestedValue(configMap, path);
    return val != null ? val.toString() : def;
  }

  @Override
  public int getConfigInt(String path, int def) {
    Object val = getNestedValue(configMap, path);
    if (val instanceof Number) {
      return ((Number) val).intValue();
    }
    try {
      return val != null ? Integer.parseInt(val.toString()) : def;
    } catch (NumberFormatException e) {
      return def;
    }
  }

  @Override
  public boolean getConfigBoolean(String path, boolean def) {
    Object val = getNestedValue(configMap, path);
    if (val instanceof Boolean) {
      return (Boolean) val;
    }
    return val != null ? Boolean.parseBoolean(val.toString()) : def;
  }

  @SuppressWarnings("unchecked")
  @Override
  public List<String> getConfigStringList(String path) {
    Object val = getNestedValue(configMap, path);
    if (val instanceof List) {
      return (List<String>) val;
    }
    return Collections.emptyList();
  }

  @Override
  public String getMessage(String path, String def) {
    Object val = getNestedValue(messagesMap, path);
    return val != null ? val.toString() : def;
  }

  @SuppressWarnings("unchecked")
  public List<String> getMessageList(String path) {
    Object val = getNestedValue(messagesMap, path);
    if (val instanceof List) {
      return (List<String>) val;
    }
    String single = val != null ? val.toString() : null;
    if (single == null) return Collections.emptyList();
    return Collections.singletonList(single);
  }

  public Component deserialize(String text) {
    return LegacyComponentSerializer.legacyAmpersand().deserialize(text);
  }

  @Subscribe
  public void onJoin(com.velocitypowered.api.event.connection.PostLoginEvent event) {
    getRedeemManager().deliverPending(event.getPlayer().getUniqueId());
    String version =
        com.uniredeem.common.runtime.PluginRuntime.get(this).updates().availableVersion();
    if (version != null) sendUpdate(event.getPlayer(), version);
  }

  @Override
  public void notifyUpdate(String version) {
    for (Player player : server.getAllPlayers()) sendUpdate(player, version);
  }

  private void sendUpdate(Player player, String version) {
    if (!player.hasPermission("uniredeem.update") && !player.hasPermission("uniredeem.admin"))
      return;
    player.sendMessage(
        Component.text("UniRedeem " + version + " is available. [Stage update]")
            .clickEvent(
                net.kyori.adventure.text.event.ClickEvent.runCommand(
                    "/uniredeemadmin update install")));
  }

  @Override
  public java.util.concurrent.CompletableFuture<Boolean> dispatchReward(UUID id, String command) {
    java.util.Optional<Player> player = server.getPlayer(id);
    if (!player.isPresent()) return java.util.concurrent.CompletableFuture.completedFuture(false);
    boolean asPlayer = command.startsWith("[PLAYER]");
    String clean =
        command.startsWith("[CONSOLE]")
            ? command.substring(9).trim()
            : command.startsWith("[PROXY]")
                ? command.substring(7).trim()
                : asPlayer ? command.substring(8).trim() : command;
    return server
        .getCommandManager()
        .executeAsync(asPlayer ? player.get() : server.getConsoleCommandSource(), clean);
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
