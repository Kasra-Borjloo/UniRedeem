// SPDX-License-Identifier: GPL-3.0-only
// Copyright (c) 2026 UniRedeem contributors

package com.uniredeem.common.api;

import com.sun.net.httpserver.HttpServer;
import com.uniredeem.common.UniRedeemPlugin;
import com.uniredeem.common.api.handler.GenerateHandler;
import com.uniredeem.common.api.handler.RevokeHandler;
import com.uniredeem.common.api.handler.StatusHandler;
import com.uniredeem.common.api.handler.V2Handler;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.concurrent.*;

public class RestServer {
  private final UniRedeemPlugin plugin;
  private HttpServer server;
  private ExecutorService executor;
  private boolean enabled;
  private int port;

  public RestServer(UniRedeemPlugin plugin) {
    this.plugin = plugin;
    this.enabled = plugin.getConfigBoolean("api.enabled", false);
    this.port = plugin.getConfigInt("api.port", 8080);
  }

  public void start() {
    if (!enabled) {
      plugin.getLogger().info("REST API is disabled in configuration.");
      return;
    }

    String token = plugin.getConfigString("api.secret-token", "");
    if (token.length() < 32 || token.equals("change-me-secret-token")) {
      plugin
          .getLogger()
          .warning("REST API disabled: set a unique api.secret-token of at least 32 characters.");
      return;
    }
    try {
      server =
          HttpServer.create(
              new InetSocketAddress(plugin.getConfigString("api.bind", "127.0.0.1"), port), 32);
      server.createContext("/api/generate", new GenerateHandler(plugin));
      server.createContext("/api/status/", new StatusHandler(plugin));
      server.createContext("/api/revoke/", new RevokeHandler(plugin));

      server.createContext("/api/v2/", new V2Handler(plugin));
      // Bounded workers and queue prevent unbounded resource growth.
      executor =
          new ThreadPoolExecutor(
              2,
              4,
              30,
              TimeUnit.SECONDS,
              new ArrayBlockingQueue<Runnable>(32),
              r -> {
                Thread t = new Thread(r, "UniRedeem-API");
                t.setDaemon(true);
                return t;
              },
              new ThreadPoolExecutor.AbortPolicy());
      server.setExecutor(executor);
      server.start();
      plugin.getLogger().info("REST API Server successfully started on port " + port);
    } catch (IOException e) {
      plugin
          .getLogger()
          .severe("Failed to start REST API Server on port " + port + ": " + e.getMessage());
      e.printStackTrace();
    }
  }

  public void stop() {
    if (server != null) {
      server.stop(1);
      if (executor != null)
        executor.shutdownNow(); // Wait up to 1 second for active exchanges to complete
      plugin.getLogger().info("REST API Server stopped.");
    }
  }
}
