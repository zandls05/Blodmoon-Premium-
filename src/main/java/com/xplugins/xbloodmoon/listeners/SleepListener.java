package com.xplugins.xbloodmoon.listeners;

import com.xplugins.xbloodmoon.XBloodMoon;
import com.xplugins.xbloodmoon.util.Sounds;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerBedEnterEvent;

/** Impide dormir (y por tanto saltarse la noche) mientras dura la Blood Moon. */
public class SleepListener implements Listener {

    private final XBloodMoon plugin;
    private final Map<UUID, Long> lastMessage = new HashMap<>();

    public SleepListener(XBloodMoon plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onBedEnter(PlayerBedEnterEvent event) {
        if (!plugin.getConfig().getBoolean("sleep-block.enabled", true)) {
            return;
        }
        Player player = event.getPlayer();
        World world = player.getWorld();
        if (!plugin.getBloodMoonManager().isBloodMoonActive(world)) {
            return;
        }
        if (player.hasPermission("xbloodmoon.bypass.sleep")) {
            return;
        }
        event.setCancelled(true);

        long now = System.currentTimeMillis();
        long cooldown = plugin.getConfig().getLong("sleep-block.message-cooldown-seconds", 3) * 1000L;
        Long last = lastMessage.get(player.getUniqueId());
        if (last != null && now - last < cooldown) {
            return;
        }
        lastMessage.put(player.getUniqueId(), now);

        player.sendMessage(plugin.prefixed("sleep.blocked"));
        Sounds.play(player, plugin.getConfig().getString("sleep-block.sound", ""), 1f, 0.8f);
        double damage = plugin.getConfig().getDouble("sleep-block.damage", 0.0);
        if (damage > 0) {
            player.damage(damage);
        }
    }
}
