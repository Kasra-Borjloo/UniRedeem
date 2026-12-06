package com.uniredeem.common.webhook;

import com.uniredeem.common.UniRedeemPlugin;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

public class DiscordWebhook {
    public static void sendRedeemNotification(UniRedeemPlugin plugin, String playerName, String code, String ip) {
        boolean enabled = plugin.getConfigBoolean("discord-webhook.enabled", false);
        if (!enabled) {
            return;
        }
        String webhookUrl = plugin.getConfigString("discord-webhook.url", "");
        if (webhookUrl == null || webhookUrl.trim().isEmpty() || !webhookUrl.startsWith("http")) {
            return;
        }
        plugin.runTaskAsync(() -> {
            try {
                JsonObject json = new JsonObject();
                json.addProperty("username", plugin.getConfigString("discord-webhook.bot-name", "UniRedeem"));
                String avatar = plugin.getConfigString("discord-webhook.avatar-url", "");
                if (avatar != null && !avatar.isEmpty()) {
                    json.addProperty("avatar_url", avatar);
                }
                JsonArray embeds = new JsonArray();
                JsonObject embed = new JsonObject();
                embed.addProperty("title", "\ud83c\udf81 Code Redeemed");
                embed.addProperty("color", (Number)5814783);
                JsonArray fields = new JsonArray();
                JsonObject fieldPlayer = new JsonObject();
                fieldPlayer.addProperty("name", "Player");
                fieldPlayer.addProperty("value", playerName);
                fieldPlayer.addProperty("inline", Boolean.valueOf(true));
                fields.add((JsonElement)fieldPlayer);
                JsonObject fieldCode = new JsonObject();
                fieldCode.addProperty("name", "Code");
                fieldCode.addProperty("value", "`" + code + "`");
                fieldCode.addProperty("inline", Boolean.valueOf(true));
                fields.add((JsonElement)fieldCode);
                boolean showIp = plugin.getConfigBoolean("discord-webhook.log-ip", false);
                if (showIp && ip != null && !ip.equalsIgnoreCase("offline")) {
                    JsonObject fieldIp = new JsonObject();
                    fieldIp.addProperty("name", "IP Address");
                    fieldIp.addProperty("value", ip);
                    fieldIp.addProperty("inline", Boolean.valueOf(true));
                    fields.add((JsonElement)fieldIp);
                }
                embed.add("fields", (JsonElement)fields);
                embeds.add((JsonElement)embed);
                json.add("embeds", (JsonElement)embeds);
                DiscordWebhook.postJson(webhookUrl, json.toString());
            }
            catch (Exception e) {
                plugin.getLogger().warning("Failed to send Discord webhook: " + e.getMessage());
            }
        });
    }

    public static void sendAdminAction(UniRedeemPlugin plugin, String title, String description, int color) {
        boolean enabled = plugin.getConfigBoolean("discord-webhook.enabled", false);
        if (!enabled) {
            return;
        }
        String webhookUrl = plugin.getConfigString("discord-webhook.url", "");
        if (webhookUrl == null || webhookUrl.trim().isEmpty() || !webhookUrl.startsWith("http")) {
            return;
        }
        plugin.runTaskAsync(() -> {
            try {
                JsonObject json = new JsonObject();
                json.addProperty("username", plugin.getConfigString("discord-webhook.bot-name", "UniRedeem"));
                JsonArray embeds = new JsonArray();
                JsonObject embed = new JsonObject();
                embed.addProperty("title", title);
                embed.addProperty("description", description);
                embed.addProperty("color", (Number)color);
                embeds.add((JsonElement)embed);
                json.add("embeds", (JsonElement)embeds);
                DiscordWebhook.postJson(webhookUrl, json.toString());
            }
            catch (Exception e) {
                plugin.getLogger().warning("Failed to send Discord webhook: " + e.getMessage());
            }
        });
    }

    private static void postJson(String webhookUrl, String jsonBody) throws Exception {
        URL url = new URL(webhookUrl);
        HttpURLConnection conn = (HttpURLConnection)url.openConnection();
        conn.setRequestMethod("POST");
        conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
        conn.setRequestProperty("User-Agent", "UniRedeem-Webhook");
        conn.setDoOutput(true);
        conn.setConnectTimeout(5000);
        conn.setReadTimeout(5000);
        byte[] output = jsonBody.getBytes(StandardCharsets.UTF_8);
        try (OutputStream os = conn.getOutputStream();){
            os.write(output);
            os.flush();
        }
        int responseCode = conn.getResponseCode();
        conn.disconnect();
    }
}

