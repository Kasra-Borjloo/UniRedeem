// SPDX-License-Identifier: GPL-3.0-only
// Copyright (c) 2026 UniRedeem contributors

package com.uniredeem.common.runtime;

import com.uniredeem.common.UniRedeemPlugin;
import com.uniredeem.common.update.UpdateService;
import java.util.*;
import java.util.concurrent.*;

public final class PluginRuntime implements AutoCloseable {
  private static final Map<UniRedeemPlugin, PluginRuntime> INSTANCES = new ConcurrentHashMap<>();
  private final UniRedeemPlugin plugin;
  private final UpdateService updates;
  private final ScheduledExecutorService scheduler;

  private PluginRuntime(UniRedeemPlugin plugin) {
    this.plugin = plugin;
    updates = new UpdateService(plugin);
    scheduler =
        Executors.newSingleThreadScheduledExecutor(
            r -> {
              Thread t = new Thread(r, "UniRedeem-updates");
              t.setDaemon(true);
              return t;
            });
    if (plugin.getConfigBoolean("updates.check", true))
      scheduler.scheduleWithFixedDelay(
          () -> {
            updates.check();
            if (updates.availableVersion() != null) plugin.notifyUpdate(updates.availableVersion());
          },
          15,
          Math.max(1800, plugin.getConfigInt("updates.interval-seconds", 21600)),
          TimeUnit.SECONDS);
  }

  public static PluginRuntime get(UniRedeemPlugin plugin) {
    return INSTANCES.computeIfAbsent(plugin, PluginRuntime::new);
  }

  public UpdateService updates() {
    return updates;
  }

  public static void stop(UniRedeemPlugin plugin) {
    PluginRuntime runtime = INSTANCES.remove(plugin);
    if (runtime != null) runtime.close();
  }

  @Override
  public void close() {
    scheduler.shutdownNow();
  }
}
