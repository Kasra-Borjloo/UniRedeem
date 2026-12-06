// SPDX-License-Identifier: GPL-3.0-only
// Copyright (c) 2026 UniRedeem contributors

package com.uniredeem.common.api.handler;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpExchange;
import com.uniredeem.common.UniRedeemPlugin;
import com.uniredeem.common.model.RedeemCode;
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
    try (java.io.InputStream in = exchange.getRequestBody()) {
      java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
      byte[] buffer = new byte[4096];
      int n;
      while ((n = in.read(buffer)) != -1) {
        if (bytes.size() + n > 65536) {
          sendError(exchange, 413, "Body exceeds 64 KiB");
          return;
        }
        bytes.write(buffer, 0, n);
      }
      body =
          JsonParser.parseString(new String(bytes.toByteArray(), StandardCharsets.UTF_8))
              .getAsJsonObject();
    } catch (Exception e) {
      sendError(exchange, 400, "Invalid JSON object");
      return;
    }

    // Parse fields
    String code = body.has("code") ? body.get("code").getAsString().trim() : "";
    if (code.isEmpty()) {
      // Generate a random 8-character code
      code = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

    int maxGlobalUses =
        body.has("maxGlobalUses") ? body.get("maxGlobalUses").getAsBigDecimal().intValueExact() : 0;
    int maxUsesPerPlayer =
        body.has("maxUsesPerPlayer")
            ? body.get("maxUsesPerPlayer").getAsBigDecimal().intValueExact()
            : 1;
    long durationSeconds =
        body.has("durationSeconds")
            ? body.get("durationSeconds").getAsBigDecimal().longValueExact()
            : 0;
    String permission = body.has("permission") ? body.get("permission").getAsString().trim() : "";

    List<String> commands = new ArrayList<>();
    if (body.has("commands") && body.get("commands").isJsonArray()) {
      for (JsonElement el : body.getAsJsonArray("commands")) {
        commands.add(el.getAsString());
      }
    }

    if (plugin.getDatabaseManager().getRedeemCode(code) != null) {
      sendError(exchange, 409, "Code already exists");
      return;
    }
    // Call RedeemManager to generate code
    RedeemCode redeemCode =
        plugin
            .getRedeemManager()
            .generateCode(
                code, maxGlobalUses, maxUsesPerPlayer, durationSeconds, permission, commands);

    if (redeemCode != null) {
      sendSuccess(exchange, 201, "Redeem code generated successfully.", redeemCode);
    } else {
      sendError(exchange, 409, "Code already exists.");
    }
  }
}
