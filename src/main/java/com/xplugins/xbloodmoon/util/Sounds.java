package com.xplugins.xbloodmoon.util;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;

/** Sonidos por clave de Minecraft (ej: entity.wither.spawn). Una clave invalida simplemente no suena. */
public final class Sounds {

    private Sounds() {
    }

    public static void play(Player p, String key, float volume, float pitch) {
        if (key == null || key.isEmpty()) {
            return;
        }
        p.playSound(p.getLocation(), key, volume, pitch);
    }

    public static void play(World w, Location loc, String key, float volume, float pitch) {
        if (key == null || key.isEmpty()) {
            return;
        }
        w.playSound(loc, key, volume, pitch);
    }
}
