package com.xplugins.xbloodmoon.util;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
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

    public static void save(JavaPlugin plugin, YamlConfiguration yml, String name) {
        try {
            yml.save(file(plugin, name));
        } catch (IOException e) {
            plugin.getLogger().warning("No se pudo guardar " + name + ": " + e.getMessage());
        }
    }
}
