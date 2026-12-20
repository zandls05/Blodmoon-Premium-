package com.xplugins.xbloodmoon.listeners;

import com.xplugins.xbloodmoon.XBloodMoon;
import java.util.List;
import java.util.Random;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.event.Listener;
import org.bukkit.scheduler.BukkitRunnable;

public class TimeCheckListener implements Listener {

    private final XBloodMoon plugin;
    private final Random random = new Random();

    public TimeCheckListener(XBloodMoon plugin) {
        this.plugin = plugin;
        startTask();
    }

    private void startTask() {
        new BukkitRunnable() {
            @Override
            public void run() {
                List<String> allowed = plugin.getConfig().getStringList("bloodmoon.allowed-worlds");
                for (String worldName : allowed) {
                    World world = Bukkit.getWorld(worldName);
                    if (world == null) {
                        continue;
                    }
                    long time = world.getTime();
                    boolean active = plugin.getBloodMoonManager().isBloodMoonActive(world);

                    if (!active && time >= 13000L && time < 13100L) {
                        double chance = plugin.getConfig().getDouble("bloodmoon.chance", 25.0);
                        if (random.nextDouble() * 100.0 <= chance) {
                            plugin.getBloodMoonManager().startBloodMoon(world);
                        }
                    }
                    // Termina cuando llega el dia (tambien si un admin cambia la hora con /time)
                    if (active && time < 13000L) {
                        plugin.getBloodMoonManager().stopBloodMoon(world);
                    }
                }
            }
        }.runTaskTimer(plugin, 100L, 100L);
    }
}
