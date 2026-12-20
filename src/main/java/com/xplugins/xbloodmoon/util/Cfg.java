package com.xplugins.xbloodmoon.util;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import org.bukkit.configuration.Configuration;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

/** Carga un yml de la carpeta del plugin usando el del jar como valores por defecto. */
public final class Cfg {

    private Cfg() {
    }

    public static File file(JavaPlugin plugin, String name) {
        return new File(plugin.getDataFolder(), name);
    }

    public static YamlConfiguration load(JavaPlugin plugin, String name) {
        File f = file(plugin, name);
        if (!f.exists()) {
            plugin.saveResource(name, false);
        }
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(f);
        try (InputStream in = plugin.getResource(name)) {
            if (in != null) {
                yml.setDefaults(YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8)));
            }
        } catch (IOException ignored) {
            // sin valores por defecto
        }
        return yml;
    }

    /**
     * Como load(), pero ademas AGREGA al archivo del servidor las claves que le falten
     * (por ejemplo al actualizar el plugin). Asi getString(clave, "") nunca devuelve vacio
     * por una clave nueva que el archivo viejo no tiene.
     */
    public static YamlConfiguration loadMerged(JavaPlugin plugin, String name) {
        YamlConfiguration yml = load(plugin, name);
        Configuration defs = yml.getDefaults();
        if (defs == null) {
            return yml;
        }
        boolean changed = false;
        for (String key : defs.getKeys(true)) {
            Object val = defs.get(key);
            if (val instanceof ConfigurationSection) {
                continue;
            }
            if (!yml.contains(key, true)) {
                yml.set(key, val);
                changed = true;
            }
        }
        if (changed) {
            save(plugin, yml, name);
            plugin.getLogger().info("[Config] Se agregaron claves nuevas a " + name);
        }
        return yml;
    }

    public static void save(JavaPlugin plugin, YamlConfiguration yml, String name) {
        try {
            yml.save(file(plugin, name));
        } catch (IOException e) {
            plugin.getLogger().warning("No se pudo guardar " + name + ": " + e.getMessage());
        }
    }
}
