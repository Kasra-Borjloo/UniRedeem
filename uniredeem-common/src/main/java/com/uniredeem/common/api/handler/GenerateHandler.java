package com.uniredeem.common.api.handler;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpExchange;
import com.uniredeem.common.UniRedeemPlugin;
import com.uniredeem.common.model.RedeemCode;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class GenerateHandler extends BaseHandler {

    public GenerateHandler(UniRedeemPlugin plugin) {
        super(plugin);
    }

    @Override
    protected void handleRequest(HttpExchange exchange) throws Exception {
        if (!exchange.getRequestMethod().equalsIgnoreCase("POST")) {
            sendError(exchange, 405, "Method Not Allowed. Use POST.");
            return;
        }

        JsonObject body;
        try (InputStreamReader isr = new InputStreamReader(exchange.getRequestBody(), StandardCharsets.UTF_8)) {
            body = JsonParser.parseReader(isr).getAsJsonObject();
        } catch (Exception e) {
            sendError(exchange, 400, "Bad Request: Invalid JSON body.");
            return;
        }

        // Parse fields
        String code = body.has("code") ? body.get("code").getAsString().trim() : "";
        if (code.isEmpty()) {
            // Generate a random 8-character code
            code = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        }

        int maxGlobalUses = body.has("maxGlobalUses") ? body.get("maxGlobalUses").getAsInt() : 0;
        int maxUsesPerPlayer = body.has("maxUsesPerPlayer") ? body.get("maxUsesPerPlayer").getAsInt() : 1;
        long durationSeconds = body.has("durationSeconds") ? body.get("durationSeconds").getAsLong() : 0;
        String permission = body.has("permission") ? body.get("permission").getAsString().trim() : "";

        List<String> commands = new ArrayList<>();
        if (body.has("commands") && body.get("commands").isJsonArray()) {
            for (JsonElement el : body.getAsJsonArray("commands")) {
                commands.add(el.getAsString());
            }
        }

        // Call RedeemManager to generate code
        RedeemCode redeemCode = plugin.getRedeemManager().generateCode(
                code, maxGlobalUses, maxUsesPerPlayer, durationSeconds, permission, commands
        );

        if (redeemCode != null) {
            sendSuccess(exchange, 201, "Redeem code generated successfully.", redeemCode);
        } else {
            sendError(exchange, 500, "Failed to generate redeem code in the database.");
        }
    }
}
