package com.xplugins.xbloodmoon.managers;

import com.xplugins.xbloodmoon.XBloodMoon;
import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

public class DataManager {

    private final XBloodMoon plugin;
    private File dataFile;
    private FileConfiguration dataConfig;

    public DataManager(XBloodMoon plugin) {
        this.plugin = plugin;
        setupFile();
    }

    private void setupFile() {
        File dir = new File(plugin.getDataFolder(), "data");
        if (!dir.exists()) {
            dir.mkdirs();
        }
        dataFile = new File(dir, "kills.yml");
        if (!dataFile.exists()) {
            try {
                dataFile.createNewFile();
            } catch (IOException e) {
                plugin.getLogger().warning("[DataManager] No se pudo crear data/kills.yml: " + e.getMessage());
            }
        }
        dataConfig = YamlConfiguration.loadConfiguration(dataFile);
    }

    public void saveKills(String world, Map<UUID, Integer> kills) {
        kills.forEach((uuid, count) -> dataConfig.set(world + "." + uuid, count));
        save();
    }

    public Map<UUID, Integer> loadKills(String world) {
        Map<UUID, Integer> kills = new HashMap<>();
        ConfigurationSection section = dataConfig.getConfigurationSection(world);
        if (section == null) {
            return kills;
        }
        for (String key : section.getKeys(false)) {
            try {
                kills.put(UUID.fromString(key), section.getInt(key));
            } catch (IllegalArgumentException ignored) {
                // clave invalida
            }
        }
        return kills;
    }

    public void clearKills(String world) {
        dataConfig.set(world, null);
        save();
    }

    private void save() {
        try {
            dataConfig.save(dataFile);
        } catch (IOException e) {
            plugin.getLogger().warning("[DataManager] No se pudo guardar data/kills.yml: " + e.getMessage());
        }
    }
}
