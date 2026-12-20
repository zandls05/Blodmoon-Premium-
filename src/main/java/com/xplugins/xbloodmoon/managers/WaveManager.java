package com.xplugins.xbloodmoon.managers;

import com.xplugins.xbloodmoon.XBloodMoon;
import com.xplugins.xbloodmoon.util.Cfg;
import com.xplugins.xbloodmoon.util.Text;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.AbstractSkeleton;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;

/** Hordas por oleadas durante la Blood Moon. */
public class WaveManager {

    private final XBloodMoon plugin;
    private final NamespacedKey hordeKey;
    private final Random random = new Random();
    private YamlConfiguration cfg;

    private final Map<String, WorldState> states = new HashMap<>();
    /** mobs de horda vivos: uuid -> nombre del mundo */
    private final Map<UUID, String> horde = new HashMap<>();
    private boolean spawningCustom = false;

    private static final class WorldState {
        int seconds = 0;
        int wave = 0;
        BossBar bar;
        BukkitTask task;
        final Set<UUID> viewers = new HashSet<>();
    }

    public WaveManager(XBloodMoon plugin) {
        this.plugin = plugin;
        this.hordeKey = new NamespacedKey(plugin, "horde");
        reload();
    }

    public void reload() {
        cfg = Cfg.load(plugin, "waves.yml");
    }

    // ------------------------------------------------------------------ ciclo de vida

    public void start(World world) {
        if (!cfg.getBoolean("enabled", true) || states.containsKey(world.getName())) {
            return;
        }
        WorldState st = new WorldState();
        if (cfg.getBoolean("bossbar.enabled", true)) {
            st.bar = BossBar.bossBar(Text.comp(""), 1f, BossBar.Color.RED, BossBar.Overlay.NOTCHED_10);
        }
        final String name = world.getName();
        st.task = Bukkit.getScheduler().runTaskTimer(plugin, () -> tick(name), 20L, 20L);
        states.put(name, st);
    }

    public void stop(World world) {
        WorldState st = states.remove(world.getName());
        if (st != null) {
            if (st.task != null) {
                st.task.cancel();
            }
            hideBar(st);
        }
        // eliminar los mobs de horda de este mundo
        for (UUID id : new HashSet<>(horde.keySet())) {
            if (world.getName().equals(horde.get(id))) {
                Entity e = Bukkit.getEntity(id);
                if (e != null) {
                    e.remove();
                }
                horde.remove(id);
            }
        }
    }

    private void hideBar(WorldState st) {
        if (st.bar == null) {
            return;
        }
        for (UUID id : st.viewers) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) {
                p.hideBossBar(st.bar);
            }
        }
        st.viewers.clear();
    }

    public int getWave(World world) {
        WorldState st = states.get(world.getName());
        return st == null ? 0 : st.wave;
    }

    /** Lanza la siguiente oleada ya mismo (para pruebas). */
    public boolean forceNextWave(World world) {
        WorldState st = states.get(world.getName());
        if (st == null) {
            return false;
        }
        nextWave(world, st);
        return true;
    }

    // ------------------------------------------------------------------ tick

    private void tick(String worldName) {
        World world = Bukkit.getWorld(worldName);
        WorldState st = states.get(worldName);
        if (world == null || st == null) {
            return;
        }
        st.seconds++;

        // limpiar mobs muertos
        horde.entrySet().removeIf(en -> {
            Entity e = Bukkit.getEntity(en.getKey());
            return e == null || !e.isValid() || e.isDead();
        });

        if (st.seconds % 5 == 0) {
            despawnFar(world);
        }

        int first = cfg.getInt("first-wave-delay-seconds", 30);
        int interval = Math.max(5, cfg.getInt("interval-seconds", 90));
        int max = cfg.getInt("max-waves", 0);

        boolean finished = max > 0 && st.wave >= max;
        if (!finished) {
            if (st.seconds == first || (st.seconds > first && (st.seconds - first) % interval == 0)) {
                nextWave(world, st);
            }
        }
        updateBar(world, st, first, interval, finished);
    }

    private void updateBar(World world, WorldState st, int first, int interval, boolean finished) {
        if (st.bar == null) {
            return;
        }
        String text;
        float progress;
        if (st.wave == 0) {
            int left = Math.max(0, first - st.seconds);
            text = plugin.getLang().getString("waves.bar-waiting", "").replace("%time%", String.valueOf(left));
            progress = clamp01(1f - (float) left / Math.max(1, first));
        } else {
            int sinceWave = (st.seconds - first) % interval;
            int left = interval - sinceWave;
            text = plugin.getLang().getString("waves.bar", "")
                    .replace("%wave%", String.valueOf(st.wave))
                    .replace("%time%", finished ? "-" : String.valueOf(left));
            progress = finished ? 1f : clamp01((float) left / interval);
        }
        st.bar.name(Text.comp(text));
        st.bar.progress(progress);

        Set<UUID> inWorld = new HashSet<>();
        for (Player p : world.getPlayers()) {
            inWorld.add(p.getUniqueId());
            if (st.viewers.add(p.getUniqueId())) {
                p.showBossBar(st.bar);
            }
        }
        for (UUID id : new HashSet<>(st.viewers)) {
            if (!inWorld.contains(id)) {
                Player p = Bukkit.getPlayer(id);
                if (p != null) {
                    p.hideBossBar(st.bar);
                }
                st.viewers.remove(id);
            }
        }
    }

    private static float clamp01(float v) {
        return Math.max(0f, Math.min(1f, v));
    }

    // ------------------------------------------------------------------ oleadas

    private void nextWave(World world, WorldState st) {
        st.wave++;
        final int wave = st.wave;
        String title = plugin.getLang().getString("waves.title", "").replace("%wave%", String.valueOf(wave));
        String subtitle = plugin.getLang().getString("waves.subtitle", "");
        for (Player p : world.getPlayers()) {
            Text.title(p, title, subtitle);
            if (isTargetable(p)) {
                spawnWaveFor(p, wave);
            }
        }
        plugin.getBossManager().onWave(world, wave);
    }

    private boolean isTargetable(Player p) {
        GameMode gm = p.getGameMode();
        return (gm == GameMode.SURVIVAL || gm == GameMode.ADVENTURE) && !p.isDead();
    }

    private void spawnWaveFor(Player player, int wave) {
        World world = player.getWorld();
        int base = cfg.getInt("mobs-per-player.base", 3);
        int perWave = cfg.getInt("mobs-per-player.per-wave", 1);
        int cap = cfg.getInt("mobs-per-player.max", 16);
        int count = Math.min(cap, base + perWave * (wave - 1));
        int min = cfg.getInt("spawn-radius.min", 12);
        int max = Math.max(min + 1, cfg.getInt("spawn-radius.max", 26));
        int maxAlive = cfg.getInt("max-alive-total", 60);
        int perPlayerCap = cfg.getInt("max-alive-per-player", 25);
        int near = aliveNear(world, player.getLocation(), 64);

        for (int i = 0; i < count; i++) {
            if (aliveIn(world) >= maxAlive || near >= perPlayerCap) {
                return;
            }
            Location spot = findSpot(world, player.getLocation(), min, max);
            if (spot == null) {
                continue;
            }
            if (spawnHordeMob(world, spot, wave, player) != null) {
                near++;
            }
        }
    }

    /** true si aun se pueden crear mobs de horda en este mundo (limite anti-lag). */
    public boolean hasRoom(World world) {
        return aliveIn(world) < cfg.getInt("max-alive-total", 60);
    }

    /** Mobs de horda vivos a menos de `radius` bloques de una ubicacion. */
    public int aliveNear(World world, Location loc, double radius) {
        double r2 = radius * radius;
        int n = 0;
        for (Map.Entry<UUID, String> en : horde.entrySet()) {
            if (!en.getValue().equals(world.getName())) {
                continue;
            }
            Entity e = Bukkit.getEntity(en.getKey());
            if (e != null && e.getWorld().equals(world) && e.getLocation().distanceSquared(loc) <= r2) {
                n++;
            }
        }
        return n;
    }

    /** Elimina los mobs de horda que quedaron lejos de todos los jugadores (evita acumulacion). */
    private void despawnFar(World world) {
        double dist = cfg.getDouble("despawn-distance", 96.0);
        double d2 = dist * dist;
        List<Player> players = world.getPlayers();
        java.util.Iterator<Map.Entry<UUID, String>> it = horde.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, String> en = it.next();
            if (!en.getValue().equals(world.getName())) {
                continue;
            }
            Entity e = Bukkit.getEntity(en.getKey());
            if (e == null) {
                it.remove();
                continue;
            }
            boolean near = false;
            for (Player p : players) {
                if (p.getLocation().distanceSquared(e.getLocation()) <= d2) {
                    near = true;
                    break;
                }
            }
            if (!near) {
                e.remove();
                it.remove();
            }
        }
    }

    public int aliveIn(World world) {
        int n = 0;
        for (String w : horde.values()) {
            if (w.equals(world.getName())) {
                n++;
            }
        }
        return n;
    }

    // ------------------------------------------------------------------ spawn de mobs

    public boolean isSpawningCustom() {
        return spawningCustom;
    }

    /** Hace aparecer una entidad evitando que MobSpawnListener le aplique los modificadores naturales. */
    public Entity spawnCustom(World world, Location loc, EntityType type) {
        spawningCustom = true;
        try {
            return world.spawnEntity(loc, type);
        } finally {
            spawningCustom = false;
        }
    }

    public boolean isHorde(Entity entity) {
        return entity.getPersistentDataContainer().has(hordeKey, PersistentDataType.BYTE);
    }

    /** Crea un mob de horda escalado a la oleada indicada. */
    public Monster spawnHordeMob(World world, Location loc, int wave, LivingEntity target) {
        EntityType type = pickType();
        Entity e = spawnCustom(world, loc, type);
        if (!(e instanceof Monster mob)) {
            if (e != null) {
                e.remove();
            }
            return null;
        }
        mob.getPersistentDataContainer().set(hordeKey, PersistentDataType.BYTE, (byte) 1);
        mob.setRemoveWhenFarAway(false);
        mob.setPersistent(false); // no se guardan si el servidor se apaga o el chunk se descarga
        horde.put(mob.getUniqueId(), world.getName());

        ConfigurationSection sc = cfg.getConfigurationSection("scaling");
        double extraHp = Math.min(sc.getDouble("max-extra-health", 30.0),
                sc.getDouble("extra-health-per-wave", 2.0) * (wave - 1));
        double dmgMult = Math.min(sc.getDouble("max-damage-multiplier", 3.0),
                1.0 + sc.getDouble("damage-multiplier-per-wave", 0.08) * (wave - 1));
        double speedMult = sc.getDouble("speed-multiplier", 1.15);

        AttributeInstance hp = mob.getAttribute(Attribute.MAX_HEALTH);
        if (hp != null) {
            hp.setBaseValue(hp.getBaseValue() + extraHp);
            mob.setHealth(hp.getValue());
        }
        AttributeInstance dmg = mob.getAttribute(Attribute.ATTACK_DAMAGE);
        if (dmg != null) {
            dmg.setBaseValue(dmg.getBaseValue() * dmgMult);
        }
        AttributeInstance spd = mob.getAttribute(Attribute.MOVEMENT_SPEED);
        if (spd != null) {
            spd.setBaseValue(spd.getBaseValue() * speedMult);
        }
        AttributeInstance follow = mob.getAttribute(Attribute.FOLLOW_RANGE);
        if (follow != null) {
            follow.setBaseValue(Math.max(follow.getBaseValue(), sc.getDouble("follow-range", 48.0)));
        }
        equip(mob, wave);
        if (target != null) {
            mob.setTarget(target);
        }
        return mob;
    }

    private EntityType pickType() {
        ConfigurationSection s = cfg.getConfigurationSection("mobs");
        if (s == null) {
            return EntityType.ZOMBIE;
        }
        double total = 0;
        for (String k : s.getKeys(false)) {
            total += Math.max(0, s.getDouble(k));
        }
        double roll = random.nextDouble() * total;
        for (String k : s.getKeys(false)) {
            roll -= Math.max(0, s.getDouble(k));
            if (roll <= 0) {
                try {
                    return EntityType.valueOf(k.toUpperCase());
                } catch (IllegalArgumentException ex) {
                    plugin.getLogger().warning("[Waves] Tipo de mob invalido: " + k);
                    return EntityType.ZOMBIE;
                }
            }
        }
        return EntityType.ZOMBIE;
    }

    private void equip(Monster mob, int wave) {
        EntityEquipment eq = mob.getEquipment();
        if (eq == null) {
            return;
        }
        Map<?, ?> tier = null;
        List<Map<?, ?>> tiers = cfg.getMapList("equipment-tiers");
        for (Map<?, ?> t : tiers) {
            if (num(t.get("from-wave"), 1) <= wave) {
                tier = t;
            }
        }
        if (tier == null) {
            return;
        }
        String armor = String.valueOf(tier.get("armor"));
        int prot = num(tier.get("protection"), 0);
        eq.setHelmet(piece(armor + "_HELMET", "protection", prot));
        eq.setChestplate(piece(armor + "_CHESTPLATE", "protection", prot));
        eq.setLeggings(piece(armor + "_LEGGINGS", "protection", prot));
        eq.setBoots(piece(armor + "_BOOTS", "protection", prot));
        if (mob instanceof AbstractSkeleton) {
            eq.setItemInMainHand(piece("BOW", "power", num(tier.get("power"), 0)));
        } else {
            eq.setItemInMainHand(piece(String.valueOf(tier.get("sword")), "sharpness", num(tier.get("sharpness"), 0)));
        }
        eq.setDropChance(EquipmentSlot.HEAD, 0f);
        eq.setDropChance(EquipmentSlot.CHEST, 0f);
        eq.setDropChance(EquipmentSlot.LEGS, 0f);
        eq.setDropChance(EquipmentSlot.FEET, 0f);
        eq.setDropChance(EquipmentSlot.HAND, 0f);
    }

    private static int num(Object o, int def) {
        return o instanceof Number n ? n.intValue() : def;
    }

    private ItemStack piece(String material, String enchantKey, int level) {
        Material mat = Material.matchMaterial(material);
        if (mat == null || mat.isAir()) {
            return null;
        }
        ItemStack it = new ItemStack(mat);
        enchant(it, enchantKey, level);
        return it;
    }

    /** Aplica un encantamiento por clave de Minecraft (protection, sharpness, power...). */
    public static void enchant(ItemStack item, String key, int level) {
        if (level <= 0) {
            return;
        }
        Enchantment e = Registry.ENCHANTMENT.get(NamespacedKey.minecraft(key.toLowerCase()));
        if (e != null) {
            item.addUnsafeEnchantment(e, level);
        }
    }

    // ------------------------------------------------------------------ busqueda de posicion

    /** Busca una posicion valida (suelo solido, 2 bloques libres) entre min y max bloques del centro. */
    public Location findSpot(World world, Location center, int min, int max) {
        for (int i = 0; i < 14; i++) {
            double ang = random.nextDouble() * Math.PI * 2;
            double r = min + random.nextDouble() * Math.max(1, max - min);
            int x = center.getBlockX() + (int) Math.round(Math.cos(ang) * r);
            int z = center.getBlockZ() + (int) Math.round(Math.sin(ang) * r);
            if (!world.isChunkLoaded(x >> 4, z >> 4)) {
                continue;
            }
            int top = world.getHighestBlockYAt(x, z);
            int y;
            if (center.getBlockY() < top - 4) {
                y = findNearY(world, x, center.getBlockY(), z);
                if (y == Integer.MIN_VALUE) {
                    continue;
                }
            } else {
                y = top + 1;
            }
            if (!validSpot(world, x, y, z)) {
                continue;
            }
            Location loc = new Location(world, x + 0.5, y, z + 0.5);
            if (!plugin.getWorldGuardHook().isMobSpawningAllowed(loc)) {
                continue;
            }
            return loc;
        }
        return null;
    }

    private int findNearY(World world, int x, int aroundY, int z) {
        for (int dy = 0; dy <= 5; dy++) {
            if (validSpot(world, x, aroundY + dy, z)) {
                return aroundY + dy;
            }
            if (validSpot(world, x, aroundY - dy, z)) {
                return aroundY - dy;
            }
        }
        return Integer.MIN_VALUE;
    }

    private boolean validSpot(World world, int x, int y, int z) {
        if (y <= world.getMinHeight() + 1 || y >= world.getMaxHeight() - 2) {
            return false;
        }
        Block feet = world.getBlockAt(x, y, z);
        Block head = feet.getRelative(0, 1, 0);
        Block ground = feet.getRelative(0, -1, 0);
        return ground.getType().isSolid() && !ground.isLiquid()
                && feet.isPassable() && head.isPassable() && !feet.isLiquid() && !head.isLiquid();
    }
}
