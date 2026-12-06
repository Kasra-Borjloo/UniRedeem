// SPDX-License-Identifier: GPL-3.0-only
// Copyright (c) 2026 UniRedeem contributors

package com.uniredeem.common.api.handler;

import com.sun.net.httpserver.HttpExchange;
import com.uniredeem.common.UniRedeemPlugin;
import com.uniredeem.common.model.RedeemCode;
import java.util.HashMap;
import java.util.Map;

public class StatusHandler extends BaseHandler {

  public StatusHandler(UniRedeemPlugin plugin) {
    super(plugin);
  }

  @Override
  protected void handleRequest(HttpExchange exchange) throws Exception {
    if (!exchange.getRequestMethod().equalsIgnoreCase("GET")) {
      sendError(exchange, 405, "Method Not Allowed. Use GET.");
      return;
    }

    String path = exchange.getRequestURI().getPath();
    String prefix = "/api/status/";

    if (path.length() <= prefix.length()) {
      sendError(exchange, 400, "Bad Request: Missing redeem code in path.");
      return;
    }

    String codeValue = path.substring(prefix.length()).trim();
    if (codeValue.isEmpty()) {
      sendError(exchange, 400, "Bad Request: Missing redeem code in path.");
      return;
    }

    // Fetch from database
    RedeemCode code = plugin.getDatabaseManager().getRedeemCode(codeValue);
    if (code == null) {
      sendError(exchange, 404, "Redeem code not found.");
      return;
    }

    // Evaluate status
    boolean expired = code.isExpired();
    boolean globalLimitReached = code.isGlobalLimitReached();
    boolean active =
        !expired
            && !globalLimitReached
            && !code.isPaused()
            && code.getStartsAt() <= System.currentTimeMillis();

    int remainingUses =
        code.getMaxGlobalUses() > 0
            ? Math.max(0, code.getMaxGlobalUses() - code.getCurrentGlobalUses())
            : -1;

    Map<String, Object> data = new HashMap<>();
    data.put("code", code.getCode());
    data.put("active", active);
    data.put("expired", expired);
    data.put("globalLimitReached", globalLimitReached);
    data.put("maxGlobalUses", code.getMaxGlobalUses());
    data.put("currentGlobalUses", code.getCurrentGlobalUses());
    data.put("remainingGlobalUses", remainingUses >= 0 ? remainingUses : "unlimited");
    data.put("maxUsesPerPlayer", code.getMaxUsesPerPlayer());
    data.put("expiryTime", code.getExpiryTime());
    data.put("permission", code.getPermission());
    data.put("commands", code.getCommands());

    sendSuccess(exchange, 200, "Redeem code status retrieved.", data);
  }
}
