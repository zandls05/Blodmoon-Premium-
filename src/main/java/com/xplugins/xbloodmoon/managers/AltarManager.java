package com.xplugins.xbloodmoon.managers;

import com.xplugins.xbloodmoon.XBloodMoon;
import com.xplugins.xbloodmoon.util.Cfg;
import com.xplugins.xbloodmoon.util.ItemSerializer;
import com.xplugins.xbloodmoon.util.Sounds;
import com.xplugins.xbloodmoon.util.Text;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

/** Altar de sangre: hay que defenderlo unos minutos mientras llegan hordas extra. */
public class AltarManager implements Listener {

    public static final String FILE = "altar.yml";
    private static final String RESTORE_FILE = "data/altar-restore.yml";

    private final XBloodMoon plugin;
    private final Random random = new Random();
    private YamlConfiguration cfg;
    private final Map<String, AltarData> altars = new HashMap<>();
    private final Map<String, BukkitTask> pendingSpawn = new HashMap<>();

    private static final class AltarData {
        Location loc;
        BlockData old;
        String restoreId;
        UUID hologram;
        BossBar bar;
        BukkitTask task;
        int progress;
        int extraTimer;
        final Set<UUID> participants = new HashSet<>();
        final Set<UUID> viewers = new HashSet<>();
    }

    public AltarManager(XBloodMoon plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        cfg = Cfg.load(plugin, FILE);
    }

    public YamlConfiguration getConfig() {
        return cfg;
    }

    public boolean hasAltar(World world) {
        return altars.containsKey(world.getName());
    }

    // ------------------------------------------------------------------ ciclo de vida

    public void onBloodMoonStart(World world) {
        if (!cfg.getBoolean("enabled", true)) {
            return;
        }
        if (random.nextDouble() * 100.0 > cfg.getDouble("chance", 100.0)) {
            return;
        }
        long delay = Math.max(1, cfg.getInt("spawn-after-seconds", 120)) * 20L;
        final String name = world.getName();
        BukkitTask old = pendingSpawn.remove(name);
        if (old != null) {
            old.cancel();
        }
        pendingSpawn.put(name, Bukkit.getScheduler().runTaskLater(plugin, () -> {
            pendingSpawn.remove(name);
            World w = Bukkit.getWorld(name);
            if (w != null && plugin.getBloodMoonManager().isBloodMoonActive(w)) {
                spawn(w);
            }
        }, delay));
    }

    /** Fin de la Blood Moon en un mundo. */
    public void stop(World world) {
        BukkitTask pending = pendingSpawn.remove(world.getName());
        if (pending != null) {
            pending.cancel();
        }
        AltarData d = altars.get(world.getName());
        if (d != null) {
            String fail = Text.color(plugin.getLang().getString("altar.fail-chat", ""));
            for (Player p : world.getPlayers()) {
                Text.send(p, fail);
            }
            remove(world);
        }
    }

    public void stopAll() {
        for (String name : new ArrayList<>(pendingSpawn.keySet())) {
            BukkitTask t = pendingSpawn.remove(name);
            if (t != null) {
                t.cancel();
            }
        }
        for (String name : new ArrayList<>(altars.keySet())) {
            World w = Bukkit.getWorld(name);
            if (w != null) {
                remove(w);
            }
        }
    }

    // ------------------------------------------------------------------ aparicion

    public boolean spawn(World world) {
        if (altars.containsKey(world.getName())) {
            return false;
        }
        List<Player> candidates = new ArrayList<>();
        for (Player p : world.getPlayers()) {
            if ((p.getGameMode() == GameMode.SURVIVAL || p.getGameMode() == GameMode.ADVENTURE) && !p.isDead()) {
                candidates.add(p);
            }
        }
        if (candidates.isEmpty()) {
            return false;
        }
        Material mat = Material.matchMaterial(cfg.getString("block", "CRYING_OBSIDIAN"));
        if (mat == null || !mat.isBlock()) {
            mat = Material.CRYING_OBSIDIAN;
        }
        int min = cfg.getInt("distance.min", 30);
        int max = Math.max(min + 1, cfg.getInt("distance.max", 60));

        Block spot = null;
        for (int tries = 0; tries < 20 && spot == null; tries++) {
            Player anchor = candidates.get(random.nextInt(candidates.size()));
            double ang = random.nextDouble() * Math.PI * 2;
            double r = min + random.nextDouble() * (max - min);
            int x = anchor.getLocation().getBlockX() + (int) Math.round(Math.cos(ang) * r);
            int z = anchor.getLocation().getBlockZ() + (int) Math.round(Math.sin(ang) * r);
            if (!world.isChunkLoaded(x >> 4, z >> 4)) {
                continue;
            }
            Block ground = world.getBlockAt(x, world.getHighestBlockYAt(x, z), z);
            Material gt = ground.getType();
            if (!gt.isSolid() || ground.isLiquid() || Tag.LEAVES.isTagged(gt) || Tag.LOGS.isTagged(gt)) {
                continue;
            }
            Block altarBlock = ground.getRelative(0, 1, 0);
            if (!altarBlock.isPassable() || !altarBlock.getRelative(0, 1, 0).isPassable()) {
                continue;
            }
            if (plugin.getWorldGuardHook().isInsideRegion(altarBlock.getLocation())) {
                continue;
            }
            spot = altarBlock;
        }
        if (spot == null) {
            return false;
        }

        AltarData d = new AltarData();
        d.loc = spot.getLocation();
        d.old = spot.getBlockData();
        d.restoreId = world.getName() + "_" + spot.getX() + "_" + spot.getY() + "_" + spot.getZ();
        saveRestore(d, world);
        spot.setType(mat);

        final Location center = d.loc.clone().add(0.5, 1.9, 0.5);
        TextDisplay holo = world.spawn(center, TextDisplay.class, td -> {
            td.setBillboard(Display.Billboard.CENTER);
            td.setPersistent(false);
            td.text(hologramText(0));
        });
        d.hologram = holo.getUniqueId();
        d.bar = BossBar.bossBar(Text.comp(""), 0f, BossBar.Color.PURPLE, BossBar.Overlay.NOTCHED_10);
        final String name = world.getName();
        d.task = Bukkit.getScheduler().runTaskTimer(plugin, () -> tick(name), 20L, 20L);
        altars.put(name, d);

        String title = plugin.getLang().getString("altar.spawn-title", "");
        String subtitle = plugin.getLang().getString("altar.spawn-subtitle", "");
        String chat = Text.color(plugin.getLang().getString("altar.spawn-chat", "")
                .replace("%x%", String.valueOf(spot.getX())).replace("%z%", String.valueOf(spot.getZ())));
        for (Player p : world.getPlayers()) {
            Text.title(p, title, subtitle);
            Text.send(p, chat);
            Sounds.play(p, "block.end_portal.spawn", 0.6f, 1.2f);
        }
        return true;
    }

    private Component hologramText(int percent) {
        return Text.comp(plugin.getLang().getString("altar.hologram-title", ""))
                .append(Component.newline())
                .append(Text.comp(plugin.getLang().getString("altar.hologram-line", "")
                        .replace("%percent%", String.valueOf(percent))));
    }

    // ------------------------------------------------------------------ tick

    private void tick(String worldName) {
        World world = Bukkit.getWorld(worldName);
        AltarData d = altars.get(worldName);
        if (world == null || d == null) {
            return;
        }
        double radius = cfg.getDouble("radius", 8.0);
        Location center = d.loc.clone().add(0.5, 0.5, 0.5);
        List<Player> inRange = new ArrayList<>();
        for (Player p : world.getPlayers()) {
            GameMode gm = p.getGameMode();
            if ((gm == GameMode.SURVIVAL || gm == GameMode.ADVENTURE) && !p.isDead()
                    && p.getLocation().distanceSquared(center) <= radius * radius) {
                inRange.add(p);
            }
        }
        int duration = Math.max(10, cfg.getInt("duration-seconds", 180));
        if (!inRange.isEmpty()) {
            d.progress++;
            d.extraTimer++;
            for (Player p : inRange) {
                d.participants.add(p.getUniqueId());
            }
            if (d.extraTimer >= Math.max(5, cfg.getInt("extra-waves.interval-seconds", 20))) {
                d.extraTimer = 0;
                spawnExtras(world, d, center, inRange);
            }
        } else {
            d.progress = Math.max(0, d.progress - cfg.getInt("decay-per-second", 1));
        }

        if (d.progress >= duration) {
            complete(world, d);
            return;
        }

        int percent = (int) Math.round(100.0 * d.progress / duration);
        d.bar.progress(Math.max(0f, Math.min(1f, (float) d.progress / duration)));
        d.bar.name(Text.comp(plugin.getLang().getString("altar.bar", "")
                .replace("%percent%", String.valueOf(percent))
                .replace("%players%", String.valueOf(inRange.size()))));
        Entity holo = Bukkit.getEntity(d.hologram);
        if (holo instanceof TextDisplay td) {
            td.text(hologramText(percent));
        }
        syncViewers(world, d);

        // particulas del radio
        org.bukkit.Particle.DustOptions dust = new org.bukkit.Particle.DustOptions(org.bukkit.Color.fromRGB(150, 0, 200), 1.6f);
        for (int i = 0; i < 24; i++) {
            double a = 2 * Math.PI * i / 24;
            world.spawnParticle(org.bukkit.Particle.DUST, center.getX() + Math.cos(a) * radius, center.getY() + 0.2,
                    center.getZ() + Math.sin(a) * radius, 1, 0, 0, 0, 0, dust);
        }
    }

    private void spawnExtras(World world, AltarData d, Location center, List<Player> inRange) {
        WaveManager wm = plugin.getWaveManager();
        int count = cfg.getInt("extra-waves.base-mobs", 4)
                + cfg.getInt("extra-waves.per-extra-player", 2) * (inRange.size() - 1);
        int wave = Math.max(1, wm.getWave(world));
        for (int i = 0; i < count; i++) {
            if (!wm.hasRoom(world)) {
                return;
            }
            Location spot = wm.findSpot(world, center, 10, 18);
            if (spot == null) {
                continue;
            }
            wm.spawnHordeMob(world, spot, wave, inRange.get(random.nextInt(inRange.size())));
        }
    }

    private void syncViewers(World world, AltarData d) {
        Set<UUID> now = new HashSet<>();
        for (Player p : world.getPlayers()) {
            now.add(p.getUniqueId());
            if (d.viewers.add(p.getUniqueId())) {
                p.showBossBar(d.bar);
            }
        }
        for (UUID id : new HashSet<>(d.viewers)) {
            if (!now.contains(id)) {
                Player p = Bukkit.getPlayer(id);
                if (p != null) {
                    p.hideBossBar(d.bar);
                }
                d.viewers.remove(id);
            }
        }
    }

    // ------------------------------------------------------------------ recompensas

    private void complete(World world, AltarData d) {
        String chat = Text.color(plugin.getLang().getString("altar.complete-chat", ""));
        for (Player p : world.getPlayers()) {
            Text.send(p, chat);
            Sounds.play(p, "ui.toast.challenge_complete", 1f, 1f);
        }
        int essence = Math.max(0, cfg.getInt("rewards.essence-per-player", 20));
        List<ItemStack> extra = ItemSerializer.decodeList(cfg.getStringList("rewards.items"));
        for (UUID id : d.participants) {
            Player p = Bukkit.getPlayer(id);
            if (p == null || !p.getWorld().equals(world)) {
                continue;
            }
            if (essence > 0) {
                give(p, plugin.getItemManager().essenceStacks(essence));
                p.sendMessage(Text.color(plugin.getLang().getString("altar.reward-chat", "")
                        .replace("%essence%", String.valueOf(essence))));
            }
            List<ItemStack> copies = new ArrayList<>();
            for (ItemStack it : extra) {
                copies.add(it.clone());
            }
            give(p, copies);
            for (String cmd : cfg.getStringList("rewards.commands")) {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd.replace("%player%", p.getName()));
            }
        }
        remove(world);
    }

    private void give(Player p, List<ItemStack> items) {
        for (ItemStack it : items) {
            for (ItemStack left : p.getInventory().addItem(it).values()) {
                p.getWorld().dropItemNaturally(p.getLocation(), left);
            }
        }
    }

    // ------------------------------------------------------------------ eliminar / restaurar

    public boolean remove(World world) {
        AltarData d = altars.remove(world.getName());
        if (d == null) {
            return false;
        }
        if (d.task != null) {
            d.task.cancel();
        }
        for (UUID id : d.viewers) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) {
                p.hideBossBar(d.bar);
            }
        }
        Entity holo = Bukkit.getEntity(d.hologram);
        if (holo != null) {
            holo.remove();
        }
        d.loc.getBlock().setBlockData(d.old, false);
        clearRestore(d.restoreId);
        return true;
    }

    private void saveRestore(AltarData d, World world) {
        YamlConfiguration y = Cfg.file(plugin, RESTORE_FILE).exists()
                ? YamlConfiguration.loadConfiguration(Cfg.file(plugin, RESTORE_FILE)) : new YamlConfiguration();
        String base = "entries." + d.restoreId;
        y.set(base + ".world", world.getName());
        y.set(base + ".x", d.loc.getBlockX());
        y.set(base + ".y", d.loc.getBlockY());
        y.set(base + ".z", d.loc.getBlockZ());
        y.set(base + ".data", d.old.getAsString());
        writeRestore(y);
    }

    private void clearRestore(String id) {
        if (!Cfg.file(plugin, RESTORE_FILE).exists()) {
            return;
        }
        YamlConfiguration y = YamlConfiguration.loadConfiguration(Cfg.file(plugin, RESTORE_FILE));
        y.set("entries." + id, null);
        writeRestore(y);
    }

    private void writeRestore(YamlConfiguration y) {
        try {
            java.io.File f = Cfg.file(plugin, RESTORE_FILE);
            f.getParentFile().mkdirs();
            y.save(f);
        } catch (java.io.IOException e) {
            plugin.getLogger().warning("[Altar] No se pudo guardar altar-restore.yml: " + e.getMessage());
        }
    }

    /** Si el servidor se cerro con un altar puesto, devuelve el bloque original al arrancar. */
    public void restoreLeftovers() {
        java.io.File f = Cfg.file(plugin, RESTORE_FILE);
        if (!f.exists()) {
            return;
        }
        YamlConfiguration y = YamlConfiguration.loadConfiguration(f);
        ConfigurationSection entries = y.getConfigurationSection("entries");
        if (entries == null) {
            return;
        }
        for (String id : entries.getKeys(false)) {
            ConfigurationSection s = entries.getConfigurationSection(id);
            World w = s == null ? null : Bukkit.getWorld(s.getString("world", ""));
            if (w == null) {
                continue;
            }
            try {
                w.getBlockAt(s.getInt("x"), s.getInt("y"), s.getInt("z"))
                        .setBlockData(Bukkit.createBlockData(s.getString("data", "minecraft:air")), false);
                y.set("entries." + id, null);
            } catch (IllegalArgumentException e) {
                plugin.getLogger().warning("[Altar] No se pudo restaurar " + id + ": " + e.getMessage());
            }
        }
        writeRestore(y);
    }

    // ------------------------------------------------------------------ proteccion

    private boolean isAltarBlock(Block b) {
        AltarData d = altars.get(b.getWorld().getName());
        return d != null && d.loc.getBlockX() == b.getX() && d.loc.getBlockY() == b.getY()
                && d.loc.getBlockZ() == b.getZ();
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        if (isAltarBlock(event.getBlock())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        event.blockList().removeIf(this::isAltarBlock);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        event.blockList().removeIf(this::isAltarBlock);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent event) {
        for (Block b : event.getBlocks()) {
            if (isAltarBlock(b)) {
                event.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent event) {
        for (Block b : event.getBlocks()) {
            if (isAltarBlock(b)) {
                event.setCancelled(true);
                return;
            }
        }
    }
}
