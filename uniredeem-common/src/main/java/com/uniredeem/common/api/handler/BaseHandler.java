package com.uniredeem.common.api.handler;

import com.google.gson.Gson;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.uniredeem.common.UniRedeemPlugin;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

public abstract class BaseHandler implements HttpHandler {
    protected final UniRedeemPlugin plugin;
    protected final Gson gson = new Gson();

    public BaseHandler(UniRedeemPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        // Enforce Content-Type as application/json
        exchange.getResponseHeaders().set("Content-Type", "application/json");

        // Validate Token (via Authorization header or query parameter)
        String secretToken = plugin.getConfigString("api.secret-token", "change-me-secret-token");
        String authHeader = exchange.getRequestHeaders().getFirst("Authorization");
        boolean authorized = false;

        if (authHeader != null && authHeader.startsWith("Bearer ") && authHeader.substring(7).equals(secretToken)) {
            authorized = true;
        }

        if (!authorized) {
            String query = exchange.getRequestURI().getQuery();
            if (query != null) {
                String[] params = query.split("&");
                for (String param : params) {
                    String[] kv = param.split("=");
                    if (kv.length == 2 && kv[0].equalsIgnoreCase("token") && kv[1].equals(secretToken)) {
                        authorized = true;
                        break;
                    }
                }
            }
        }

        if (!authorized) {
            sendError(exchange, 401, "Unauthorized: Invalid or missing API key.");
            return;
        }

        try {
            handleRequest(exchange);
        } catch (Exception e) {
            plugin.getLogger().severe("Error handling API request on " + exchange.getRequestURI().getPath() + ": " + e.getMessage());
            e.printStackTrace();
            sendError(exchange, 500, "Internal Server Error: " + e.getMessage());
        }
    }

    protected abstract void handleRequest(HttpExchange exchange) throws Exception;

    protected void sendResponse(HttpExchange exchange, int statusCode, Object data) throws IOException {
        String json = gson.toJson(data);
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(statusCode, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    protected void sendError(HttpExchange exchange, int statusCode, String message) throws IOException {
        Map<String, Object> errorResponse = new HashMap<>();
        errorResponse.put("success", false);
        errorResponse.put("error", message);
        sendResponse(exchange, statusCode, errorResponse);
    }

    protected void sendSuccess(HttpExchange exchange, int statusCode, String message, Object data) throws IOException {
        Map<String, Object> successResponse = new HashMap<>();
        successResponse.put("success", true);
        if (message != null) {
            successResponse.put("message", message);
        }
        if (data != null) {
            successResponse.put("data", data);
        }
        sendResponse(exchange, statusCode, successResponse);
    }
}
