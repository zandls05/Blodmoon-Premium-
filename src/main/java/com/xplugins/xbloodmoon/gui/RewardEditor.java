package com.xplugins.xbloodmoon.gui;

import com.xplugins.xbloodmoon.XBloodMoon;
import com.xplugins.xbloodmoon.util.Cfg;
import com.xplugins.xbloodmoon.util.ItemSerializer;
import com.xplugins.xbloodmoon.util.Text;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

/** Inventario donde el admin arrastra los items de recompensa (boss / altar). Se guarda al cerrar. */
public class RewardEditor implements Listener {

    private final XBloodMoon plugin;

    public RewardEditor(XBloodMoon plugin) {
        this.plugin = plugin;
    }

    private static final class Holder implements InventoryHolder {
        final YamlConfiguration yml;
        final String file;
        final String path;
        Inventory inventory;

        Holder(YamlConfiguration yml, String file, String path) {
            this.yml = yml;
            this.file = file;
            this.path = path;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    public void open(Player player, String titleKey, YamlConfiguration yml, String file, String path) {
        Holder holder = new Holder(yml, file, path);
        Inventory inv = Bukkit.createInventory(holder, 27, Text.comp(plugin.getLang().getString(titleKey, "Rewards")));
        holder.inventory = inv;
        for (ItemStack it : ItemSerializer.decodeList(yml.getStringList(path))) {
            inv.addItem(it);
        }
        player.openInventory(inv);
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (!(event.getInventory().getHolder() instanceof Holder holder)) {
            return;
        }
        List<String> encoded = new ArrayList<>();
        for (ItemStack it : event.getInventory().getContents()) {
            if (it != null && !it.getType().isAir()) {
                encoded.add(ItemSerializer.encode(it));
            }
        }
        holder.yml.set(holder.path, encoded);
        Cfg.save(plugin, holder.yml, holder.file);
        if (event.getPlayer() instanceof Player p) {
            p.sendMessage(plugin.prefixed("messages.editor-saved") + " (" + encoded.size() + ")");
        }
    }
}
