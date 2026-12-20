package com.xplugins.xbloodmoon.managers;

import com.xplugins.xbloodmoon.XBloodMoon;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;

public class DiscordWebhookManager {

    private final XBloodMoon plugin;
    private boolean enabled;
    private String webhookUrl;
    private String botName;
    private String avatarUrl;
    private String embedTitle;
    private int embedColor;

    public DiscordWebhookManager(XBloodMoon plugin) {
        this.plugin = plugin;
        reloadConfig();
    }

    public void reloadConfig() {
        enabled = plugin.getConfig().getBoolean("discord.enabled", false);
        webhookUrl = plugin.getConfig().getString("discord.webhook-url", "");
        botName = plugin.getConfig().getString("discord.bot-name", "xBloodMoon Logger");
        avatarUrl = plugin.getConfig().getString("discord.avatar-url", "");
        embedTitle = plugin.getConfig().getString("discord.embed-title", "Blood Moon!");
        embedColor = plugin.getConfig().getInt("discord.embed-color", 0x992D22);
    }

    public void sendWebhook(String message) {
        if (message == null || message.isEmpty()) {
            return;
        }
        if (!enabled || webhookUrl == null || webhookUrl.isEmpty() || webhookUrl.equalsIgnoreCase("YOUR_WEBHOOK_URL_HERE")) {
            return;
        }
        final String payload = "{\"username\":\"" + escape(botName) + "\",\"avatar_url\":\"" + escape(avatarUrl)
                + "\",\"embeds\":[{\"title\":\"" + escape(embedTitle) + "\",\"description\":\"" + escape(message)
                + "\",\"color\":" + embedColor + "}]}";
        CompletableFuture.runAsync(() -> {
            try {
                URL url = URI.create(webhookUrl).toURL();
                HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("POST");
                conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
                conn.setRequestProperty("User-Agent", "xBloodMoon");
                conn.setDoOutput(true);
                try (OutputStream os = conn.getOutputStream()) {
                    os.write(payload.getBytes(StandardCharsets.UTF_8));
                }
                int code = conn.getResponseCode();
                if (code < 200 || code >= 300) {
                    plugin.getLogger().warning("[Discord] Webhook devolvio HTTP " + code);
                }
            } catch (Exception e) {
                plugin.getLogger().warning("[Discord] Error enviando webhook: " + e.getMessage());
            }
        });
    }

    private String escape(String s) {
        return s == null ? "" : s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n");
    }
}
