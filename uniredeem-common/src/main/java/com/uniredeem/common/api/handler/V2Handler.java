// SPDX-License-Identifier: GPL-3.0-only
// Copyright (c) 2026 UniRedeem contributors

package com.uniredeem.common.api.handler;

import com.sun.net.httpserver.HttpExchange;
import com.uniredeem.common.UniRedeemPlugin;
import java.util.*;
import java.util.stream.Collectors;

public final class V2Handler extends BaseHandler {
  public V2Handler(UniRedeemPlugin plugin) {
    super(plugin);
  }

  @Override
  protected void handleRequest(HttpExchange exchange) throws Exception {
    String path = exchange.getRequestURI().getPath().substring("/api/v2/".length());
    if (exchange.getRequestMethod().equals("POST") && path.startsWith("codes/")) {
      String[] parts = path.split("/");
      if (parts.length == 3 && (parts[2].equals("pause") || parts[2].equals("resume"))) {
        boolean updated = plugin.getDatabaseManager().setPaused(parts[1], parts[2].equals("pause"));
        if (updated) sendSuccess(exchange, 200, "Updated", null);
        else sendError(exchange, 404, "Code not found");
        return;
      }
    }
    if (!exchange.getRequestMethod().equals("GET")) {
      sendError(exchange, 405, "Use GET, or POST to pause/resume a code");
      return;
    }
    Object data;
    if (path.equals("stats") || path.equals("campaigns"))
      data = plugin.getDatabaseManager().stats();
    else if (path.equals("health")) {
      Map<String, Object> health = new LinkedHashMap<>();
      health.put("version", plugin.getPluginVersion());
      health.put("schemaVersion", plugin.getDatabaseManager().stats().get("schemaVersion"));
      data = health;
    } else if (path.equals("templates")) data = plugin.getDatabaseManager().templates();
    else if (path.startsWith("history/"))
      data = plugin.getDatabaseManager().history(UUID.fromString(path.substring(8)), 50);
    else if (path.startsWith("inbox/"))
      data = plugin.getDatabaseManager().deliveries(UUID.fromString(path.substring(6)), false);
    else if (path.equals("codes")) {
      int page = 0;
      String query = exchange.getRequestURI().getQuery();
      if (query != null)
        for (String pair : query.split("&"))
          if (pair.startsWith("page=")) page = Integer.parseInt(pair.substring(5));
      if (page < 0 || page > 100000) throw new IllegalArgumentException("Invalid page");
      data =
          plugin.getDatabaseManager().getAllCodes().stream()
              .skip((long) page * 50)
              .limit(50)
              .collect(Collectors.toList());
    } else {
      sendError(exchange, 404, "Endpoint not found");
      return;
    }
    sendSuccess(exchange, 200, null, data);
  }
}
