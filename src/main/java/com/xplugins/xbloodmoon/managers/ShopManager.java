package com.xplugins.xbloodmoon.managers;

import com.xplugins.xbloodmoon.XBloodMoon;
import com.xplugins.xbloodmoon.util.Cfg;
import com.xplugins.xbloodmoon.util.ItemSerializer;
import com.xplugins.xbloodmoon.util.Sounds;
import com.xplugins.xbloodmoon.util.Text;
import io.papermc.paper.event.player.AsyncChatEvent;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

/** Tienda de Blood Essence. Se edita dentro del juego (/bm shop edit). */
public class ShopManager implements Listener {

    private static final String FILE = "shop.yml";
    private static final int EDIT_LORE_LINES = 3;

    private final XBloodMoon plugin;
    private final NamespacedKey idKey;
    private final NamespacedKey priceKey;
    private final NamespacedKey loreKey;
    private YamlConfiguration cfg;
    private File dataFile;
    private YamlConfiguration data;

    private final Map<String, Entry> entries = new LinkedHashMap<>();
    private final Map<UUID, Integer> pendingSlot = new HashMap<>();
    private final Map<UUID, String> pendingPrice = new HashMap<>();

    private static final class Entry {
        String id;
        int slot;
        int price;
        ItemStack item;
        int limit = -1;
        int cooldown = 0;
        String permission = "";
        List<String> commands = new ArrayList<>();
    }

    private static final class ShopHolder implements InventoryHolder {
        final boolean edit;
        Inventory inventory;

        ShopHolder(boolean edit) {
            this.edit = edit;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    public ShopManager(XBloodMoon plugin) {
        this.plugin = plugin;
        this.idKey = new NamespacedKey(plugin, "shop_id");
        this.priceKey = new NamespacedKey(plugin, "shop_price");
        this.loreKey = new NamespacedKey(plugin, "shop_edit_lore");
        reload();
    }

    public void reload() {
        cfg = Cfg.load(plugin, FILE);
        File dir = new File(plugin.getDataFolder(), "data");
        dir.mkdirs();
        dataFile = new File(dir, "shop-data.yml");
        data = YamlConfiguration.loadConfiguration(dataFile);
        loadEntries();
    }

    private void loadEntries() {
        entries.clear();
        ConfigurationSection items = cfg.getConfigurationSection("items");
        if (items == null) {
            return;
        }
        for (String id : items.getKeys(false)) {
            ConfigurationSection s = items.getConfigurationSection(id);
            if (s == null) {
                continue;
            }
            ItemStack it = ItemSerializer.decode(s.getString("item", ""));
            if (it == null) {
                plugin.getLogger().warning("[Shop] Item invalido en shop.yml: " + id);
                continue;
            }
            Entry e = new Entry();
            e.id = id;
            e.slot = s.getInt("slot", 0);
            e.price = Math.max(1, s.getInt("price", cfg.getInt("settings.default-price", 10)));
            e.item = it;
            e.limit = s.getInt("limit", -1);
            e.cooldown = s.getInt("cooldown", 0);
            e.permission = s.getString("permission", "");
            e.commands = s.getStringList("commands");
            entries.put(id, e);
        }
    }

    private int rows() {
        return Math.max(1, Math.min(6, cfg.getInt("settings.rows", 5)));
    }

    private Entry bySlot(int slot) {
        for (Entry e : entries.values()) {
            if (e.slot == slot) {
                return e;
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ abrir

    public void openBuy(Player p) {
        ShopHolder holder = new ShopHolder(false);
        Inventory inv = Bukkit.createInventory(holder, rows() * 9,
                Text.comp(plugin.getLang().getString("shop.title", "Shop")));
        holder.inventory = inv;
        populateBuy(p, inv);
        p.openInventory(inv);
        sendBalance(p);
    }

    public void openEdit(Player p) {
        ShopHolder holder = new ShopHolder(true);
        Inventory inv = Bukkit.createInventory(holder, rows() * 9,
                Text.comp(plugin.getLang().getString("shop.editor-title", "Shop editor")));
        holder.inventory = inv;
        for (Entry e : entries.values()) {
            if (e.slot >= 0 && e.slot < inv.getSize()) {
                inv.setItem(e.slot, decorateEdit(e));
            }
        }
        p.openInventory(inv);
    }

    private void populateBuy(Player p, Inventory inv) {
        inv.clear();
        Material filler = Material.matchMaterial(cfg.getString("settings.filler", "NONE"));
        if (filler != null && !filler.isAir()) {
            ItemStack f = new ItemStack(filler);
            ItemMeta m = f.getItemMeta();
            m.displayName(Component.text(" "));
            f.setItemMeta(m);
            for (int i = 0; i < inv.getSize(); i++) {
                inv.setItem(i, f);
            }
        }
        for (Entry e : entries.values()) {
            if (e.slot >= 0 && e.slot < inv.getSize()) {
                inv.setItem(e.slot, decorateBuy(p, e));
            }
        }
    }

    private ItemStack decorateBuy(Player p, Entry e) {
        ItemStack it = e.item.clone();
        ItemMeta meta = it.getItemMeta();
        List<Component> lore = meta.lore() != null ? new ArrayList<>(meta.lore()) : new ArrayList<>();
        lore.add(Text.item(""));
        lore.add(Text.item(plugin.getLang().getString("shop.price-line", "").replace("%price%", String.valueOf(e.price))));
        if (e.limit >= 0) {
            int used = data.getInt("players." + p.getUniqueId() + "." + e.id + ".count", 0);
            lore.add(Text.item(plugin.getLang().getString("shop.limit-line", "")
                    .replace("%used%", String.valueOf(used)).replace("%limit%", String.valueOf(e.limit))));
        }
        if (e.cooldown > 0) {
            lore.add(Text.item(plugin.getLang().getString("shop.cooldown-line", "")
                    .replace("%seconds%", String.valueOf(e.cooldown))));
        }
        if (!e.permission.isEmpty() && !p.hasPermission(e.permission)) {
            lore.add(Text.item(plugin.getLang().getString("shop.no-permission-line", "")));
        }
        meta.lore(lore);
        it.setItemMeta(meta);
        return it;
    }

    private ItemStack decorateEdit(Entry e) {
        ItemStack it = e.item.clone();
        ItemMeta meta = it.getItemMeta();
        List<Component> lore = meta.lore() != null ? new ArrayList<>(meta.lore()) : new ArrayList<>();
        lore.add(Text.item(""));
        lore.add(Text.item(plugin.getLang().getString("shop.editor-price", "").replace("%price%", String.valueOf(e.price))));
        lore.add(Text.item(plugin.getLang().getString("shop.editor-hint", "")));
        meta.lore(lore);
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(idKey, PersistentDataType.STRING, e.id);
        pdc.set(priceKey, PersistentDataType.INTEGER, e.price);
        pdc.set(loreKey, PersistentDataType.INTEGER, EDIT_LORE_LINES);
        it.setItemMeta(meta);
        return it;
    }

    /** Quita las marcas y lineas del editor, dejando el item original. */
    private ItemStack strip(ItemStack source) {
        ItemStack c = source.clone();
        ItemMeta m = c.getItemMeta();
        if (m == null) {
            return c;
        }
        PersistentDataContainer pdc = m.getPersistentDataContainer();
        Integer n = pdc.get(loreKey, PersistentDataType.INTEGER);
        if (n != null && n > 0 && m.lore() != null) {
            List<Component> lore = new ArrayList<>(m.lore());
            int keep = Math.max(0, lore.size() - n);
            lore = new ArrayList<>(lore.subList(0, keep));
            m.lore(lore.isEmpty() ? null : lore);
        }
        pdc.remove(loreKey);
        pdc.remove(idKey);
        pdc.remove(priceKey);
        c.setItemMeta(m);
        return c;
    }

    private boolean isTagged(ItemStack it) {
        return it != null && !it.getType().isAir() && it.hasItemMeta()
                && it.getItemMeta().getPersistentDataContainer().has(idKey, PersistentDataType.STRING);
    }

    // ------------------------------------------------------------------ guardar desde el editor

    private void saveFromInventory(Inventory inv, Player p) {
        Map<String, Entry> old = new HashMap<>(entries);
        cfg.set("items", null);
        int count = 0;
        int defaultPrice = cfg.getInt("settings.default-price", 10);
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack it = inv.getItem(i);
            if (it == null || it.getType().isAir()) {
                continue;
            }
            PersistentDataContainer pdc = it.getItemMeta().getPersistentDataContainer();
            String id = pdc.get(idKey, PersistentDataType.STRING);
            Integer price = pdc.get(priceKey, PersistentDataType.INTEGER);
            if (id == null || id.isEmpty()) {
                id = UUID.randomUUID().toString().substring(0, 8);
            }
            Entry prev = old.get(id);
            String base = "items." + id + ".";
            cfg.set(base + "slot", i);
            cfg.set(base + "price", price != null ? price : (prev != null ? prev.price : defaultPrice));
            cfg.set(base + "item", ItemSerializer.encode(strip(it)));
            cfg.set(base + "limit", prev != null ? prev.limit : -1);
            cfg.set(base + "cooldown", prev != null ? prev.cooldown : 0);
            cfg.set(base + "permission", prev != null ? prev.permission : "");
            cfg.set(base + "commands", prev != null ? prev.commands : new ArrayList<String>());
            count++;
        }
        Cfg.save(plugin, cfg, FILE);
        loadEntries();

        // limpiar items marcados que el admin pudo sacar al inventario propio
        PlayerInventory pi = p.getInventory();
        ItemStack[] contents = pi.getContents();
        for (int i = 0; i < contents.length; i++) {
            if (isTagged(contents[i])) {
                contents[i] = strip(contents[i]);
            }
        }
        pi.setContents(contents);
        p.sendMessage(plugin.msg("prefix") + Text.color(plugin.getLang().getString("shop.saved", "")
                .replace("%count%", String.valueOf(count))));
    }

    // ------------------------------------------------------------------ eventos

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof ShopHolder holder)) {
            return;
        }
        if (!(e.getWhoClicked() instanceof Player p)) {
            return;
        }
        if (!holder.edit) {
            e.setCancelled(true);
            if (e.getClickedInventory() == e.getInventory()) {
                Entry entry = bySlot(e.getRawSlot());
                if (entry != null) {
                    buy(p, entry, holder.inventory);
                }
            }
            return;
        }
        // modo editor: todo se permite, salvo Q sobre un item = fijar precio
        if (e.getClick() == ClickType.DROP || e.getClick() == ClickType.CONTROL_DROP) {
            e.setCancelled(true);
            if (e.getClickedInventory() == e.getInventory()) {
                ItemStack it = e.getCurrentItem();
                if (it != null && !it.getType().isAir()) {
                    pendingSlot.put(p.getUniqueId(), e.getRawSlot());
                    Bukkit.getScheduler().runTask(plugin, () -> p.closeInventory());
                }
            }
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof ShopHolder holder && !holder.edit) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (!(e.getInventory().getHolder() instanceof ShopHolder holder) || !holder.edit) {
            return;
        }
        if (!(e.getPlayer() instanceof Player p)) {
            return;
        }
        saveFromInventory(e.getInventory(), p);
        Integer slot = pendingSlot.remove(p.getUniqueId());
        if (slot != null) {
            Entry entry = bySlot(slot);
            if (entry != null) {
                pendingPrice.put(p.getUniqueId(), entry.id);
                p.sendMessage(plugin.prefixed("shop.price-prompt"));
            }
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncChatEvent e) {
        final Player p = e.getPlayer();
        final String id = pendingPrice.get(p.getUniqueId());
        if (id == null) {
            return;
        }
        e.setCancelled(true);
        final String text = Text.plain(e.message()).trim();
        Bukkit.getScheduler().runTask(plugin, () -> {
            pendingPrice.remove(p.getUniqueId());
            if (text.equalsIgnoreCase("cancelar") || text.equalsIgnoreCase("cancel")) {
                p.sendMessage(plugin.prefixed("shop.price-cancelled"));
            } else {
                try {
                    int price = Integer.parseInt(text);
                    if (price <= 0) {
                        throw new NumberFormatException();
                    }
                    cfg.set("items." + id + ".price", price);
                    Cfg.save(plugin, cfg, FILE);
                    loadEntries();
                    p.sendMessage(plugin.msg("prefix") + Text.color(plugin.getLang().getString("shop.price-set", "")
                            .replace("%price%", String.valueOf(price))));
                } catch (NumberFormatException ex) {
                    p.sendMessage(plugin.prefixed("shop.price-invalid"));
                }
            }
            openEdit(p);
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        pendingSlot.remove(e.getPlayer().getUniqueId());
        pendingPrice.remove(e.getPlayer().getUniqueId());
    }

    // ------------------------------------------------------------------ compra

    private void buy(Player p, Entry en, Inventory view) {
        if (!en.permission.isEmpty() && !p.hasPermission(en.permission)) {
            p.sendMessage(plugin.prefixed("shop.no-perm"));
            return;
        }
        String base = "players." + p.getUniqueId() + "." + en.id;
        int used = data.getInt(base + ".count", 0);
        if (en.limit >= 0 && used >= en.limit) {
            p.sendMessage(plugin.prefixed("shop.limit-reached"));
            return;
        }
        long now = System.currentTimeMillis();
        if (en.cooldown > 0) {
            long remain = en.cooldown * 1000L - (now - data.getLong(base + ".last", 0L));
            if (remain > 0) {
                p.sendMessage(plugin.msg("prefix") + Text.color(plugin.getLang().getString("shop.on-cooldown", "")
                        .replace("%seconds%", String.valueOf((remain + 999) / 1000))));
                return;
            }
        }
        if (countEssence(p) < en.price) {
            p.sendMessage(plugin.msg("prefix") + Text.color(plugin.getLang().getString("shop.not-enough", "")
                    .replace("%price%", String.valueOf(en.price))));
            return;
        }
        boolean giveItem = en.commands.isEmpty();
        if (giveItem && !canFit(p.getInventory(), en.item)) {
            p.sendMessage(plugin.prefixed("shop.inventory-full"));
            return;
        }

        removeEssence(p, en.price);
        if (giveItem) {
            p.getInventory().addItem(en.item.clone());
        } else {
            for (String cmd : en.commands) {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd.replace("%player%", p.getName()));
            }
        }
        data.set(base + ".count", used + 1);
        data.set(base + ".last", now);
        saveData();

        ItemMeta meta = en.item.getItemMeta();
        String name = meta != null && meta.displayName() != null ? Text.plain(meta.displayName()) : en.item.getType().name();
        p.sendMessage(plugin.msg("prefix") + Text.color(plugin.getLang().getString("shop.bought", "")
                .replace("%item%", name).replace("%price%", String.valueOf(en.price))));
        Sounds.play(p, cfg.getString("settings.buy-sound", ""), 1f, 1f);
        populateBuy(p, view);
        sendBalance(p);
    }

    private void sendBalance(Player p) {
        p.sendActionBar(Text.comp(plugin.getLang().getString("shop.balance", "")
                .replace("%amount%", String.valueOf(countEssence(p)))));
    }

    private int countEssence(Player p) {
        int n = 0;
        for (ItemStack it : p.getInventory().getStorageContents()) {
            if (plugin.getItemManager().isEssence(it)) {
                n += it.getAmount();
            }
        }
        return n;
    }

    private void removeEssence(Player p, int amount) {
        ItemStack[] contents = p.getInventory().getStorageContents();
        int left = amount;
        for (int i = 0; i < contents.length && left > 0; i++) {
            ItemStack it = contents[i];
            if (!plugin.getItemManager().isEssence(it)) {
                continue;
            }
            int take = Math.min(left, it.getAmount());
            left -= take;
            if (it.getAmount() - take <= 0) {
                contents[i] = null;
            } else {
                it.setAmount(it.getAmount() - take);
            }
        }
        p.getInventory().setStorageContents(contents);
    }

    private boolean canFit(PlayerInventory inv, ItemStack item) {
        int need = item.getAmount();
        for (ItemStack s : inv.getStorageContents()) {
            if (s == null || s.getType().isAir()) {
                return true;
            }
            if (s.isSimilar(item)) {
                need -= s.getMaxStackSize() - s.getAmount();
                if (need <= 0) {
                    return true;
                }
            }
        }
        return false;
    }

    private void saveData() {
        try {
            data.save(dataFile);
        } catch (IOException ex) {
            plugin.getLogger().warning("[Shop] No se pudo guardar shop-data.yml: " + ex.getMessage());
        }
    }
}
