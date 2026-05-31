package com.uniredeem.common.api;

import com.sun.net.httpserver.HttpServer;
import com.uniredeem.common.UniRedeemPlugin;
import com.uniredeem.common.api.handler.GenerateHandler;
import com.uniredeem.common.api.handler.RevokeHandler;
import com.uniredeem.common.api.handler.StatusHandler;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.concurrent.Executors;

public class RestServer {
    private final UniRedeemPlugin plugin;
    private HttpServer server;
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

        try {
            server = HttpServer.create(new InetSocketAddress(port), 0);
            server.createContext("/api/generate", new GenerateHandler(plugin));
            server.createContext("/api/status/", new StatusHandler(plugin));
            server.createContext("/api/revoke/", new RevokeHandler(plugin));
            
            // Set thread pool executor for handles
            server.setExecutor(Executors.newCachedThreadPool());
            server.start();
            plugin.getLogger().info("REST API Server successfully started on port " + port);
        } catch (IOException e) {
            plugin.getLogger().severe("Failed to start REST API Server on port " + port + ": " + e.getMessage());
            e.printStackTrace();
        }
    }

    public void stop() {
        if (server != null) {
            server.stop(1); // Wait up to 1 second for active exchanges to complete
            plugin.getLogger().info("REST API Server stopped.");
        }
    }
}
