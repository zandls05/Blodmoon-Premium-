package com.xplugins.xbloodmoon.managers;

import com.xplugins.xbloodmoon.XBloodMoon;
import com.xplugins.xbloodmoon.util.Cfg;
import com.xplugins.xbloodmoon.util.Sounds;
import com.xplugins.xbloodmoon.util.Text;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.profile.PlayerProfile;
import org.bukkit.profile.PlayerTextures;

public class ItemManager {

    public static final String ESSENCE_PATH = "items.blood-essence";

    private final XBloodMoon plugin;
    private final NamespacedKey itemKey;
    private YamlConfiguration itemsConfig;
    private Material essenceMaterial = Material.PLAYER_HEAD;
    private String essencePlainName = "";

    public ItemManager(XBloodMoon plugin) {
        this.plugin = plugin;
        this.itemKey = new NamespacedKey(plugin, "item_id");
        reload();
    }

    public void reload() {
        itemsConfig = Cfg.load(plugin, "items.yml");
        ItemStack ref = buildItem(ESSENCE_PATH);
        essenceMaterial = ref.getType();
        ItemMeta meta = ref.getItemMeta();
        essencePlainName = meta != null ? Text.plain(meta.displayName()) : "";
    }

    public YamlConfiguration getItemsConfig() {
        return itemsConfig;
    }

    public ItemStack buildItem(String path) {
        ConfigurationSection section = itemsConfig.getConfigurationSection(path);
        if (section == null) {
            plugin.getLogger().warning("[ItemManager] Seccion no encontrada: " + path);
            return new ItemStack(Material.REDSTONE);
        }
        String materialStr = section.getString("material", "REDSTONE");
        int amount = Math.max(1, section.getInt("amount", 1));
        ItemStack item;
        if (materialStr.toLowerCase().startsWith("basehead-")) {
            item = buildSkull(materialStr.substring(9), amount);
        } else {
            Material mat = Material.matchMaterial(materialStr);
            if (mat == null || mat.isAir()) {
                plugin.getLogger().warning("[ItemManager] Material invalido: " + materialStr);
                mat = Material.REDSTONE;
            }
            item = new ItemStack(mat, amount);
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return item;
        }
        String name = section.getString("name");
        if (name != null) {
            meta.displayName(Text.item(name));
        }
        List<String> rawLore = section.getStringList("lore");
        if (!rawLore.isEmpty()) {
            List<Component> lore = new ArrayList<>();
            for (String line : rawLore) {
                lore.add(Text.item(line));
            }
            meta.lore(lore);
        }
        int cmd = section.getInt("custom-model-data", -1);
        if (cmd >= 0) {
            CustomModelDataComponent comp = meta.getCustomModelDataComponent();
            comp.setFloats(List.of((float) cmd));
            meta.setCustomModelDataComponent(comp);
        }
        if (section.getBoolean("glow", false)) {
            meta.setEnchantmentGlintOverride(true);
        }
        ConfigurationSection ench = section.getConfigurationSection("enchantments");
        if (ench != null) {
            for (String key : ench.getKeys(false)) {
                Enchantment e = Registry.ENCHANTMENT.get(NamespacedKey.minecraft(key.toLowerCase()));
                if (e == null) {
                    plugin.getLogger().warning("[ItemManager] Encantamiento desconocido: " + key);
                    continue;
                }
                meta.addEnchant(e, ench.getInt(key, 1), true);
            }
        }
        for (String flag : section.getStringList("hide-flags")) {
            if (flag.equalsIgnoreCase("HIDE_ALL")) {
                meta.addItemFlags(ItemFlag.values());
                continue;
            }
            try {
                meta.addItemFlags(ItemFlag.valueOf(flag.toUpperCase()));
            } catch (IllegalArgumentException e) {
                plugin.getLogger().warning("[ItemManager] ItemFlag desconocido: " + flag);
            }
        }
        // Marca interna: no se puede falsificar renombrando en un yunque
        meta.getPersistentDataContainer().set(itemKey, PersistentDataType.STRING, path);
        item.setItemMeta(meta);
        return item;
    }

    /** Devuelve la Blood Essence con la cantidad indicada (puede ser > 64: usar giveEssence). */
    public ItemStack buildEssence(int amount) {
        ItemStack it = buildItem(ESSENCE_PATH);
        it.setAmount(Math.max(1, Math.min(amount, it.getMaxStackSize())));
        return it;
    }

    /** Lista de stacks de Blood Essence que suman la cantidad pedida. */
    public List<ItemStack> essenceStacks(int amount) {
        List<ItemStack> out = new ArrayList<>();
        int left = amount;
        while (left > 0) {
            ItemStack it = buildEssence(left);
            left -= it.getAmount();
            out.add(it);
        }
        return out;
    }

    /** true si el item es Blood Essence (por marca interna, o por nombre para items antiguos). */
    public boolean isEssence(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return false;
        }
        ItemMeta meta = item.getItemMeta();
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        String tag = pdc.get(itemKey, PersistentDataType.STRING);
        if (tag != null) {
            return tag.equals(ESSENCE_PATH);
        }
        // Compatibilidad con esencias de la version 1.0.x (sin marca)
        return item.getType() == essenceMaterial
                && !essencePlainName.isEmpty()
                && essencePlainName.equals(Text.plain(meta.displayName()));
    }

    public double getDropChance(String path) {
        return itemsConfig.getDouble(path + ".drop-chance", 10.0);
    }

    public void playDropSound(String path, Location location) {
        ConfigurationSection sound = itemsConfig.getConfigurationSection(path + ".drop-sound");
        if (sound == null || !sound.getBoolean("enabled", false) || location.getWorld() == null) {
            return;
        }
        String key = sound.getString("sound", "entity.experience_orb.pickup");
        if (!key.contains(".")) {
            plugin.getLogger().warning("[ItemManager] Sonido en formato viejo (" + key
                    + "). Usa la clave con puntos, ej: entity.experience_orb.pickup");
            return;
        }
        Sounds.play(location.getWorld(), location, key.toLowerCase(),
                (float) sound.getDouble("volume", 1.0), (float) sound.getDouble("pitch", 0.5));
    }

    private ItemStack buildSkull(String base64, int amount) {
        ItemStack skull = new ItemStack(Material.PLAYER_HEAD, amount);
        SkullMeta skullMeta = (SkullMeta) skull.getItemMeta();
        if (skullMeta == null) {
            return skull;
        }
        try {
            String decoded = new String(Base64.getDecoder().decode(base64), StandardCharsets.UTF_8);
            String urlStr = decoded.split("\"url\":\"")[1].split("\"")[0];
            PlayerProfile profile = Bukkit.createPlayerProfile(UUID.randomUUID());
            PlayerTextures textures = profile.getTextures();
            textures.setSkin(URI.create(urlStr).toURL());
            profile.setTextures(textures);
            skullMeta.setOwnerProfile(profile);
        } catch (Exception e) {
            plugin.getLogger().warning("[ItemManager] Textura basehead invalida: " + e.getMessage());
        }
        skull.setItemMeta(skullMeta);
        return skull;
    }
}
