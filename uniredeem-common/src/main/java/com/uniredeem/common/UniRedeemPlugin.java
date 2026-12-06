// SPDX-License-Identifier: GPL-3.0-only
// Copyright (c) 2026 UniRedeem contributors

package com.uniredeem.common;

import com.uniredeem.common.database.DatabaseManager;
import com.uniredeem.common.manager.RedeemManager;
import java.io.File;
import java.util.UUID;
import java.util.logging.Logger;

public interface UniRedeemPlugin {

  UniRedeemPlatform getPlatform();

  Logger getLogger();

  File getDataFolder();

  DatabaseManager getDatabaseManager();

  RedeemManager getRedeemManager();

  void runTaskAsync(Runnable runnable);

  void runTaskSync(Runnable runnable);

  void executeConsoleCommand(String command);

  void executePlayerCommand(UUID playerUuid, String command);

  void executeProxyCommand(String command);

  boolean hasPermission(UUID playerUuid, String permission);

  String getPlayerName(UUID playerUuid);

  String getPlayerIp(UUID playerUuid);

  int getPlayerPing(UUID playerUuid);

  boolean isPlayerOnline(UUID playerUuid);

  String getConfigString(String path, String def);

  int getConfigInt(String path, int def);

  boolean getConfigBoolean(String path, boolean def);

  java.util.List<String> getConfigStringList(String path);

  String getMessage(String path, String def);

  default void runForPlayer(UUID player, Runnable task) {
    runTaskSync(task);
  }

  default java.util.concurrent.CompletableFuture<Boolean> dispatchReward(
      UUID player, String command) {
    java.util.concurrent.CompletableFuture<Boolean> result =
        new java.util.concurrent.CompletableFuture<>();
    runForPlayer(
        player,
        () -> {
          try {
            if (!isPlayerOnline(player)) {
              result.complete(false);
              return;
            }
            if (command.startsWith("[PLAYER]"))
              executePlayerCommand(player, command.substring(8).trim());
            else if (command.startsWith("[PROXY]"))
              executeProxyCommand(command.substring(7).trim());
            else
              executeConsoleCommand(
                  command.startsWith("[CONSOLE]") ? command.substring(9).trim() : command);
            result.complete(true);
          } catch (Exception e) {
            result.completeExceptionally(e);
          }
        });
    return result;
  }

  default String getPluginVersion() {
    return "2.0.0";
  }

  default String getGameVersion() {
    return "";
  }

  default java.io.File getUpdateDirectory() {
    return new java.io.File(getPluginFile().getParentFile(), "update");
  }

  default void notifyUpdate(String version) {
    getLogger().info("UniRedeem " + version + " is available. /uniredeemadmin update install");
  }

  default java.io.File getPluginFile() {
    try {
      return new java.io.File(
          getClass().getProtectionDomain().getCodeSource().getLocation().toURI());
    } catch (Exception e) {
      throw new IllegalStateException("Cannot locate plugin JAR", e);
    }
  }

  default void reloadServices() {
    throw new UnsupportedOperationException("Restart to apply storage changes");
  }
}
