// SPDX-License-Identifier: GPL-3.0-only
// Copyright (c) 2026 UniRedeem contributors

package com.uniredeem.bukkit;

import java.lang.reflect.Method;
import java.util.UUID;
import java.util.function.Consumer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/** Reflection keeps the same JAR loadable on Spigot while using Folia's owning schedulers. */
final class BukkitTasks {
  private final Plugin plugin;
  private final boolean folia;

  BukkitTasks(Plugin plugin) {
    this.plugin = plugin;
    boolean found;
    try {
      Class.forName("io.papermc.paper.threadedregions.RegionizedServer");
      found = true;
    } catch (ClassNotFoundException e) {
      found = false;
    }
    folia = found;
  }

  void async(Runnable task) {
    if (!folia) {
      Bukkit.getScheduler().runTaskAsynchronously(plugin, task);
      return;
    }
    invokeScheduler(
        "getAsyncScheduler",
        "io.papermc.paper.threadedregions.scheduler.AsyncScheduler",
        "runNow",
        task);
  }

  void global(Runnable task) {
    if (!folia) {
      Bukkit.getScheduler().runTask(plugin, task);
      return;
    }
    invokeScheduler(
        "getGlobalRegionScheduler",
        "io.papermc.paper.threadedregions.scheduler.GlobalRegionScheduler",
        "run",
        task);
  }

  private void invokeScheduler(String getter, String type, String method, Runnable task) {
    try {
      Object scheduler = Bukkit.class.getMethod(getter).invoke(null);
      Class.forName(type)
          .getMethod(method, Plugin.class, Consumer.class)
          .invoke(scheduler, plugin, (Consumer<Object>) t -> task.run());
    } catch (Exception e) {
      throw new IllegalStateException("Cannot schedule Folia task", e);
    }
  }

  void player(UUID id, Runnable task) {
    if (!folia) {
      global(task);
      return;
    }
    Player player = Bukkit.getPlayer(id);
    if (player == null) {
      async(task);
      return;
    }
    try {
      Object scheduler = Player.class.getMethod("getScheduler").invoke(player);
      Method run =
          Class.forName("io.papermc.paper.threadedregions.scheduler.EntityScheduler")
              .getMethod("run", Plugin.class, Consumer.class, Runnable.class);
      run.invoke(
          scheduler, plugin, (Consumer<Object>) t -> task.run(), (Runnable) () -> async(task));
    } catch (Exception e) {
      throw new IllegalStateException("Cannot schedule player task", e);
    }
  }
}
