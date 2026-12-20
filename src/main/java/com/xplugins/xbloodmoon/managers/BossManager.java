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
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Zombie;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

/** Boss de la Blood Moon: BossBar, habilidades y recompensas. */
public class BossManager implements Listener {

    public static final String FILE = "boss.yml";

    private final XBloodMoon plugin;
    private final NamespacedKey bossKey;
    private final Random random = new Random();
    private YamlConfiguration cfg;
    private final Map<String, BossData> bosses = new HashMap<>();

    private static final class BossData {
        UUID id;
        String name;
        BossBar bar;
        BukkitTask task;
        int summonCd;
        int slamCd;
        boolean fury;
        final Map<UUID, Double> damage = new HashMap<>();
        final Set<UUID> viewers = new HashSet<>();
    }

    public BossManager(XBloodMoon plugin) {
        this.plugin = plugin;
        this.bossKey = new NamespacedKey(plugin, "boss");
        reload();
    }

    public void reload() {
        cfg = Cfg.load(plugin, FILE);
    }

    public YamlConfiguration getConfig() {
        return cfg;
    }

    public boolean isBoss(Entity e) {
        return e.getPersistentDataContainer().has(bossKey, PersistentDataType.BYTE);
    }

    public boolean hasBoss(World world) {
        return bosses.containsKey(world.getName());
    }

    // ------------------------------------------------------------------ aparicion

    /** Llamado por WaveManager al empezar cada oleada. */
    public void onWave(World world, int wave) {
        if (!cfg.getBoolean("enabled", true) || wave != cfg.getInt("spawn-wave", 5)) {
            return;
        }
        if (random.nextDouble() * 100.0 <= cfg.getDouble("chance", 100.0)) {
            spawn(world);
        }
    }

    public boolean spawn(World world) {
        if (!cfg.getBoolean("enabled", true) || bosses.containsKey(world.getName())) {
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
        Player anchor = candidates.get(random.nextInt(candidates.size()));
        Location loc = plugin.getWaveManager().findSpot(world, anchor.getLocation(), 14, 24);
        if (loc == null) {
            loc = anchor.getLocation();
        }

        EntityType type;
        try {
            type = EntityType.valueOf(cfg.getString("type", "ZOMBIE").toUpperCase());
        } catch (IllegalArgumentException e) {
            plugin.getLogger().warning("[Boss] Tipo invalido en boss.yml, usando ZOMBIE.");
            type = EntityType.ZOMBIE;
        }
        Entity spawned = plugin.getWaveManager().spawnCustom(world, loc, type);
        if (!(spawned instanceof Monster boss)) {
            if (spawned != null) {
                spawned.remove();
            }
            return false;
        }

        String name = cfg.getString("name", "&4Blood King");
        boss.getPersistentDataContainer().set(bossKey, PersistentDataType.BYTE, (byte) 1);
        boss.customName(Text.comp(name));
        boss.setCustomNameVisible(true);
        boss.setRemoveWhenFarAway(false);
        boss.setPersistent(false);
        boss.setGlowing(true);
        if (boss instanceof Zombie z) {
            z.setBaby(false);
        }
        applyStats(boss);
        equip(boss);
        boss.setTarget(anchor);

        BossData d = new BossData();
        d.id = boss.getUniqueId();
        d.name = name;
        d.bar = BossBar.bossBar(Text.comp(name), 1f, BossBar.Color.RED, BossBar.Overlay.NOTCHED_10);
        d.summonCd = cfg.getInt("abilities.summon.interval-seconds", 15);
        d.slamCd = cfg.getInt("abilities.slam.interval-seconds", 10);
        final String worldName = world.getName();
        d.task = Bukkit.getScheduler().runTaskTimer(plugin, () -> tick(worldName), 20L, 20L);
        bosses.put(worldName, d);

        String title = plugin.getLang().getString("boss.spawn-title", "").replace("%name%", name);
        String subtitle = plugin.getLang().getString("boss.spawn-subtitle", "");
        String chat = Text.color(plugin.getLang().getString("boss.spawn-chat", "").replace("%name%", name));
        for (Player p : world.getPlayers()) {
            Text.title(p, title, subtitle);
            Text.send(p, chat);
            Sounds.play(p, "entity.wither.spawn", 0.8f, 1f);
        }
        plugin.getDiscordWebhookManager().sendWebhook(plugin.getLang().getString("discord.boss-spawn", "")
                .replace("%world%", world.getName()).replace("%boss%", Text.plain(Text.comp(name))));
        return true;
    }

    private void applyStats(LivingEntity boss) {
        ConfigurationSection s = cfg.getConfigurationSection("stats");
        set(boss, Attribute.MAX_HEALTH, s.getDouble("health", 400.0));
        boss.setHealth(boss.getAttribute(Attribute.MAX_HEALTH).getValue());
        set(boss, Attribute.ATTACK_DAMAGE, s.getDouble("damage", 14.0));
        set(boss, Attribute.MOVEMENT_SPEED, s.getDouble("speed", 0.30));
        set(boss, Attribute.SCALE, s.getDouble("scale", 2.0));
        set(boss, Attribute.ARMOR, s.getDouble("armor", 10.0));
        set(boss, Attribute.KNOCKBACK_RESISTANCE, s.getDouble("knockback-resistance", 0.8));
        set(boss, Attribute.FOLLOW_RANGE, s.getDouble("follow-range", 64.0));
    }

    private static void set(LivingEntity e, Attribute attr, double value) {
        AttributeInstance inst = e.getAttribute(attr);
        if (inst != null) {
            inst.setBaseValue(value);
        }
    }

    private void equip(Monster boss) {
        EntityEquipment eq = boss.getEquipment();
        if (eq == null) {
            return;
        }
        String armor = cfg.getString("equipment.armor", "NETHERITE");
        int prot = cfg.getInt("equipment.protection", 4);
        eq.setHelmet(gear(armor + "_HELMET", "protection", prot));
        eq.setChestplate(gear(armor + "_CHESTPLATE", "protection", prot));
        eq.setLeggings(gear(armor + "_LEGGINGS", "protection", prot));
        eq.setBoots(gear(armor + "_BOOTS", "protection", prot));
        eq.setItemInMainHand(gear(cfg.getString("equipment.weapon", "NETHERITE_SWORD"), "sharpness",
                cfg.getInt("equipment.sharpness", 5)));
        eq.setDropChance(EquipmentSlot.HEAD, 0f);
        eq.setDropChance(EquipmentSlot.CHEST, 0f);
        eq.setDropChance(EquipmentSlot.LEGS, 0f);
        eq.setDropChance(EquipmentSlot.FEET, 0f);
        eq.setDropChance(EquipmentSlot.HAND, 0f);
    }

    private ItemStack gear(String material, String enchant, int level) {
        Material m = Material.matchMaterial(material);
        if (m == null || m.isAir()) {
            return null;
        }
        ItemStack it = new ItemStack(m);
        WaveManager.enchant(it, enchant, level);
        return it;
    }

    // ------------------------------------------------------------------ tick y habilidades

    private void tick(String worldName) {
        World world = Bukkit.getWorld(worldName);
        BossData d = bosses.get(worldName);
        if (world == null || d == null) {
            return;
        }
        Entity ent = Bukkit.getEntity(d.id);
        if (!(ent instanceof LivingEntity boss) || !boss.isValid()) {
            cleanup(worldName);
            return;
        }
        if (world.getPlayers().isEmpty()) {
            boss.remove();
            cleanup(worldName);
            return;
        }

        double max = boss.getAttribute(Attribute.MAX_HEALTH).getValue();
        double pct = Math.max(0, Math.min(1, boss.getHealth() / max));
        d.bar.progress((float) pct);
        updateViewers(world, boss, d);

        // retarget al jugador mas cercano si perdio el objetivo
        if (boss instanceof Monster m && m.getTarget() == null) {
            Player near = nearest(world, boss.getLocation(), 64);
            if (near != null) {
                m.setTarget(near);
            }
        }

        // furia
        if (!d.fury && cfg.getBoolean("abilities.fury.enabled", true)
                && pct * 100.0 <= cfg.getInt("abilities.fury.health-percent", 50)) {
            d.fury = true;
            set(boss, Attribute.MOVEMENT_SPEED, boss.getAttribute(Attribute.MOVEMENT_SPEED).getBaseValue()
                    * cfg.getDouble("abilities.fury.speed-multiplier", 1.4));
            AttributeInstance dmg = boss.getAttribute(Attribute.ATTACK_DAMAGE);
            if (dmg != null) {
                dmg.setBaseValue(dmg.getBaseValue() * cfg.getDouble("abilities.fury.damage-multiplier", 1.5));
            }
            String chat = Text.color(plugin.getLang().getString("boss.fury-chat", "").replace("%name%", d.name));
            for (Player p : world.getPlayers()) {
                Text.send(p, chat);
                Sounds.play(p, "entity.ender_dragon.growl", 0.8f, 1f);
            }
            redRing(boss.getLocation(), 4.0, 40);
        }

        // invocar siervos
        if (cfg.getBoolean("abilities.summon.enabled", true) && --d.summonCd <= 0) {
            d.summonCd = Math.max(3, cfg.getInt("abilities.summon.interval-seconds", 15));
            summon(world, boss, d);
        }

        // golpe de area
        if (cfg.getBoolean("abilities.slam.enabled", true) && --d.slamCd <= 0) {
            double trigger = cfg.getDouble("abilities.slam.trigger-radius", 5.0);
            if (!playersWithin(boss.getLocation(), trigger).isEmpty()) {
                d.slamCd = Math.max(3, cfg.getInt("abilities.slam.interval-seconds", 10));
                slam(world, boss);
            } else {
                d.slamCd = 0; // espera a tener a alguien cerca
            }
        }
    }

    private void updateViewers(World world, LivingEntity boss, BossData d) {
        double range = cfg.getDouble("bossbar.range", 100.0);
        Set<UUID> now = new HashSet<>();
        for (Player p : world.getPlayers()) {
            if (p.getLocation().distanceSquared(boss.getLocation()) <= range * range) {
                now.add(p.getUniqueId());
                if (d.viewers.add(p.getUniqueId())) {
                    p.showBossBar(d.bar);
                }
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

    private void summon(World world, LivingEntity boss, BossData d) {
        int count = cfg.getInt("abilities.summon.count", 4);
        int wave = Math.max(1, plugin.getWaveManager().getWave(world));
        Player target = nearest(world, boss.getLocation(), 64);
        WaveManager wm = plugin.getWaveManager();
        int maxMinions = cfg.getInt("abilities.summon.max-minions", 12);
        int near = wm.aliveNear(world, boss.getLocation(), 40);
        for (int i = 0; i < count; i++) {
            if (near >= maxMinions || !wm.hasRoom(world)) {
                break;
            }
            Location spot = wm.findSpot(world, boss.getLocation(), 3, 8);
            if (spot == null) {
                continue;
            }
            if (wm.spawnHordeMob(world, spot, wave, target) != null) {
                near++;
            }
        }
        String chat = Text.color(plugin.getLang().getString("boss.summon-chat", "").replace("%name%", d.name));
        for (Player p : world.getPlayers()) {
            if (p.getLocation().distanceSquared(boss.getLocation()) <= 60 * 60) {
                Text.send(p, chat);
            }
        }
        Sounds.play(world, boss.getLocation(), "entity.evoker.prepare_summon", 1.5f, 0.7f);
    }

    private void slam(World world, LivingEntity boss) {
        double radius = cfg.getDouble("abilities.slam.radius", 6.0);
        double damage = cfg.getDouble("abilities.slam.damage", 8.0);
        Location center = boss.getLocation();
        for (Player p : playersWithin(center, radius)) {
            p.damage(damage, boss);
            Vector dir = p.getLocation().toVector().subtract(center.toVector());
            dir.setY(0);
            if (dir.lengthSquared() < 0.0001) {
                dir = new Vector(random.nextDouble() - 0.5, 0, random.nextDouble() - 0.5);
            }
            dir.normalize().multiply(1.4).setY(0.6);
            p.setVelocity(dir);
        }
        redRing(center, radius, 48);
        Sounds.play(world, center, "entity.generic.explode", 1.5f, 0.6f);
    }

    private void redRing(Location center, double radius, int points) {
        World w = center.getWorld();
        Particle.DustOptions dust = new Particle.DustOptions(Color.RED, 2.0f);
        for (int i = 0; i < points; i++) {
            double a = 2 * Math.PI * i / points;
            w.spawnParticle(Particle.DUST, center.getX() + Math.cos(a) * radius, center.getY() + 0.3,
                    center.getZ() + Math.sin(a) * radius, 2, 0.1, 0.1, 0.1, 0.0, dust);
        }
    }

    private List<Player> playersWithin(Location loc, double radius) {
        List<Player> out = new ArrayList<>();
        for (Player p : loc.getWorld().getPlayers()) {
            GameMode gm = p.getGameMode();
            if ((gm == GameMode.SURVIVAL || gm == GameMode.ADVENTURE) && !p.isDead()
                    && p.getLocation().distanceSquared(loc) <= radius * radius) {
                out.add(p);
            }
        }
        return out;
    }

    private Player nearest(World world, Location loc, double maxDist) {
        Player best = null;
        double bestD = maxDist * maxDist;
        for (Player p : world.getPlayers()) {
            GameMode gm = p.getGameMode();
            if ((gm != GameMode.SURVIVAL && gm != GameMode.ADVENTURE) || p.isDead()) {
                continue;
            }
            double dist = p.getLocation().distanceSquared(loc);
            if (dist <= bestD) {
                bestD = dist;
                best = p;
            }
        }
        return best;
    }

    // ------------------------------------------------------------------ eventos

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBossDamaged(EntityDamageByEntityEvent event) {
        if (!isBoss(event.getEntity())) {
            return;
        }
        BossData d = bosses.get(event.getEntity().getWorld().getName());
        if (d == null) {
            return;
        }
        Entity damager = event.getDamager();
        Player player = null;
        if (damager instanceof Player p) {
            player = p;
        } else if (damager instanceof Projectile proj && proj.getShooter() instanceof Player p) {
            player = p;
        }
        if (player != null) {
            d.damage.merge(player.getUniqueId(), event.getFinalDamage(), Double::sum);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onBossDeath(EntityDeathEvent event) {
        LivingEntity entity = event.getEntity();
        if (!isBoss(entity)) {
            return;
        }
        World world = entity.getWorld();
        BossData d = bosses.get(world.getName());
        event.getDrops().clear();
        event.setDroppedExp(cfg.getInt("rewards.exp", 500));
        if (d == null) {
            return;
        }
        giveRewards(world, entity.getLocation(), d);
        cleanup(world.getName());
    }

    private void giveRewards(World world, Location at, BossData d) {
        ItemManager im = plugin.getItemManager();
        for (ItemStack s : im.essenceStacks(Math.max(0, cfg.getInt("rewards.essence-amount", 32)))) {
            world.dropItemNaturally(at, s);
        }
        for (ItemStack s : ItemSerializer.decodeList(cfg.getStringList("rewards.items"))) {
            world.dropItemNaturally(at, s);
        }

        String chat = Text.color(plugin.getLang().getString("boss.death-chat", "").replace("%name%", d.name));
        for (Player p : world.getPlayers()) {
            Text.send(p, chat);
            Sounds.play(p, "ui.toast.challenge_complete", 1f, 1f);
        }

        UUID top = null;
        double topDmg = 0;
        for (Map.Entry<UUID, Double> en : d.damage.entrySet()) {
            if (en.getValue() > topDmg) {
                topDmg = en.getValue();
                top = en.getKey();
            }
        }
        for (UUID id : d.damage.keySet()) {
            Player p = Bukkit.getPlayer(id);
            if (p == null) {
                continue;
            }
            for (String cmd : cfg.getStringList("rewards.commands-participants")) {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd.replace("%player%", p.getName()));
            }
        }
        if (top != null) {
            Player tp = Bukkit.getPlayer(top);
            if (tp != null) {
                String line = Text.color(plugin.getLang().getString("boss.top-damage", "")
                        .replace("%player%", tp.getName()).replace("%damage%", String.valueOf(Math.round(topDmg))));
                for (Player p : world.getPlayers()) {
                    Text.send(p, line);
                }
                int bonus = cfg.getInt("rewards.top-damager-bonus-essence", 0);
                if (bonus > 0) {
                    for (ItemStack s : im.essenceStacks(bonus)) {
                        for (ItemStack left : tp.getInventory().addItem(s).values()) {
                            tp.getWorld().dropItemNaturally(tp.getLocation(), left);
                        }
                    }
                    tp.sendMessage(plugin.msg("boss.reward-bonus"));
                }
                for (String cmd : cfg.getStringList("rewards.commands-top")) {
                    Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd.replace("%player%", tp.getName()));
                }
            }
        }
        plugin.getDiscordWebhookManager().sendWebhook(plugin.getLang().getString("discord.boss-death", "")
                .replace("%world%", world.getName()).replace("%boss%", Text.plain(Text.comp(d.name))));
    }

    // ------------------------------------------------------------------ limpieza

    private void cleanup(String worldName) {
        BossData d = bosses.remove(worldName);
        if (d == null) {
            return;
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
        d.viewers.clear();
    }

    /** Elimina al boss de un mundo sin recompensas (fin del evento o comando). */
    public boolean kill(World world) {
        BossData d = bosses.get(world.getName());
        if (d == null) {
            return false;
        }
        Entity e = Bukkit.getEntity(d.id);
        cleanup(world.getName());
        if (e != null) {
            e.remove();
        }
        return true;
    }

    public void stop(World world) {
        kill(world);
    }
}
