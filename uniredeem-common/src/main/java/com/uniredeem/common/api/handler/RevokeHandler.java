package com.uniredeem.common.api.handler;

import com.sun.net.httpserver.HttpExchange;
import com.uniredeem.common.UniRedeemPlugin;

public class RevokeHandler extends BaseHandler {

    public RevokeHandler(UniRedeemPlugin plugin) {
        super(plugin);
    }

    @Override
    protected void handleRequest(HttpExchange exchange) throws Exception {
        if (!exchange.getRequestMethod().equalsIgnoreCase("DELETE")) {
            sendError(exchange, 405, "Method Not Allowed. Use DELETE.");
            return;
        }

        String path = exchange.getRequestURI().getPath();
        String prefix = "/api/revoke/";

        if (path.length() <= prefix.length()) {
            sendError(exchange, 400, "Bad Request: Missing redeem code in path.");
            return;
        }

        String codeValue = path.substring(prefix.length()).trim();
        if (codeValue.isEmpty()) {
            sendError(exchange, 400, "Bad Request: Missing redeem code in path.");
            return;
        }

        // Check if code exists
        if (plugin.getDatabaseManager().getRedeemCode(codeValue) == null) {
            sendError(exchange, 404, "Redeem code not found.");
            return;
        }

        // Delete from database
        boolean deleted = plugin.getRedeemManager().revokeCode(codeValue);
        if (deleted) {
            sendSuccess(exchange, 200, "Redeem code revoked successfully.", null);
        } else {
            sendError(exchange, 500, "Failed to revoke redeem code from the database.");
        }
    }
}
