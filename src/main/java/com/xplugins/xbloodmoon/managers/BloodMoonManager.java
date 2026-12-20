package com.xplugins.xbloodmoon.managers;

import com.xplugins.xbloodmoon.XBloodMoon;
import com.xplugins.xbloodmoon.util.Text;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

public class BloodMoonManager {

    private final XBloodMoon plugin;
    private final Set<String> activeWorlds = new HashSet<>();
    private final Map<String, Map<UUID, Integer>> worldKills = new HashMap<>();

    public BloodMoonManager(XBloodMoon plugin) {
        this.plugin = plugin;
        startParticleTask();
    }

    private void startParticleTask() {
        final Particle.DustOptions dust = new Particle.DustOptions(Color.RED, 1.5f);
        new BukkitRunnable() {
            @Override
            public void run() {
                if (activeWorlds.isEmpty()) {
                    return;
                }
                for (String worldName : activeWorlds) {
                    World world = Bukkit.getWorld(worldName);
                    if (world == null) {
                        continue;
                    }
                    for (Player p : world.getPlayers()) {
                        for (int i = 0; i < 20; i++) {
                            double x = p.getLocation().getX() + (Math.random() - 0.5) * 30.0;
                            double y = p.getLocation().getY() + Math.random() * 15.0 - 2.0;
                            double z = p.getLocation().getZ() + (Math.random() - 0.5) * 30.0;
                            p.spawnParticle(Particle.DUST, x, y, z, 1, 0.0, 0.0, 0.0, 0.0, dust);
                        }
                    }
                }
            }
        }.runTaskTimer(plugin, 0L, 20L);
    }

    public boolean isBloodMoonActive(World world) {
        return activeWorlds.contains(world.getName());
    }

    public Set<String> getActiveWorlds() {
        return activeWorlds;
    }

    public void startBloodMoon(World world) {
        if (isBloodMoonActive(world)) {
            return;
        }
        activeWorlds.add(world.getName());
        worldKills.put(world.getName(), plugin.getDataManager().loadKills(world.getName()));
        String title = plugin.getLang().getString("announcements.start.title", "");
        String subtitle = plugin.getLang().getString("announcements.start.subtitle", "");
        String chat = Text.color(plugin.getLang().getString("announcements.start.chat", ""));
        for (Player p : world.getPlayers()) {
            Text.title(p, title, subtitle);
            Text.send(p, chat);
        }
        plugin.getDiscordWebhookManager().sendWebhook(plugin.getLang().getString("discord.start", "").replace("%world%", world.getName()));
        plugin.getWaveManager().start(world);
        plugin.getAltarManager().onBloodMoonStart(world);
    }

    public void stopBloodMoon(World world) {
        if (!isBloodMoonActive(world)) {
            return;
        }
        activeWorlds.remove(world.getName());
        plugin.getWaveManager().stop(world);
        plugin.getBossManager().stop(world);
        plugin.getAltarManager().stop(world);
        String title = plugin.getLang().getString("announcements.end.title", "");
        String subtitle = plugin.getLang().getString("announcements.end.subtitle", "");
        String chat = Text.color(plugin.getLang().getString("announcements.end.chat", ""));
        for (Player p : world.getPlayers()) {
            Text.title(p, title, subtitle);
            Text.send(p, chat);
        }
        plugin.getDiscordWebhookManager().sendWebhook(plugin.getLang().getString("discord.end", "").replace("%world%", world.getName()));
        if (plugin.getConfig().getBoolean("top-killers.enabled", true)) {
            broadcastTopKillers(world);
        }
        plugin.getDataManager().clearKills(world.getName());
        worldKills.remove(world.getName());
    }

    public void stopAll() {
        for (String worldName : new HashSet<>(activeWorlds)) {
            World world = Bukkit.getWorld(worldName);
            if (world != null) {
                stopBloodMoon(world);
            }
        }
    }

    public void addKill(Player player, World world) {
        if (!isBloodMoonActive(world)) {
            return;
        }
        Map<UUID, Integer> kills = worldKills.get(world.getName());
        if (kills == null) {
            return;
        }
        kills.merge(player.getUniqueId(), 1, Integer::sum);
        plugin.getDataManager().saveKills(world.getName(), kills);
    }

    private void broadcastTopKillers(World world) {
        Map<UUID, Integer> kills = worldKills.get(world.getName());
        if (kills == null || kills.isEmpty()) {
            String none = plugin.getLang().getString("announcements.top-killers.none", "");
            if (!none.isEmpty()) {
                world.getPlayers().forEach(p -> Text.send(p, Text.color(none)));
            }
            return;
        }
        List<Map.Entry<UUID, Integer>> sorted = new ArrayList<>(kills.entrySet());
        sorted.sort((a, b) -> b.getValue().compareTo(a.getValue()));
        String emptyPlayer = plugin.getLang().getString("announcements.top-killers.empty-player", "Nobody");
        String emptyKills = plugin.getLang().getString("announcements.top-killers.empty-kills", "0");
        List<String> lines = plugin.getLang().getStringList("announcements.top-killers.lines");
        for (Player viewer : world.getPlayers()) {
            for (String line : lines) {
                String processed = line;
                for (int i = 1; i <= 10; i++) {
                    String name = emptyPlayer;
                    String count = emptyKills;
                    if (i <= sorted.size()) {
                        Map.Entry<UUID, Integer> entry = sorted.get(i - 1);
                        Player online = Bukkit.getPlayer(entry.getKey());
                        name = online != null ? online.getName() : Bukkit.getOfflinePlayer(entry.getKey()).getName();
                        if (name == null) {
                            name = plugin.getLang().getString("announcements.top-killers.unknown-player", "Unknown");
                        }
                        count = String.valueOf(entry.getValue());
                    }
                    processed = processed.replace("%top_player_" + i + "%", name)
                            .replace("%top_kills_" + i + "%", count);
                }
                Text.send(viewer, Text.color(processed));
            }
        }
    }
}
