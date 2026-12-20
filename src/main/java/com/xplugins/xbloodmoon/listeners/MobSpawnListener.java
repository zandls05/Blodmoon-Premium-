package com.xplugins.xbloodmoon.listeners;

import com.xplugins.xbloodmoon.XBloodMoon;
import java.util.Random;
import org.bukkit.Chunk;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Monster;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.inventory.ItemStack;

public class MobSpawnListener implements Listener {

    private final XBloodMoon plugin;
    private final Random random = new Random();

    public MobSpawnListener(XBloodMoon plugin) {
        this.plugin = plugin;
    }

    private boolean isEventWorld(World world) {
        return plugin.getBloodMoonManager().isBloodMoonActive(world)
                && !plugin.getConfig().getStringList("bloodmoon.blocked-worlds").contains(world.getName());
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onMobSpawn(CreatureSpawnEvent event) {
        LivingEntity entity = event.getEntity();
        if (!(entity instanceof Monster)) {
            return;
        }
        // Los mobs de horda y el boss se configuran en WaveManager / BossManager
        if (plugin.getWaveManager().isSpawningCustom()) {
            return;
        }
        World world = entity.getWorld();
        if (!isEventWorld(world)) {
            return;
        }
        if (!plugin.getWorldGuardHook().isMobSpawningAllowed(entity.getLocation())) {
            return;
        }
        int maxMobs = plugin.getConfig().getInt("anti-lag.max-mobs-per-chunk", 15);
        Chunk chunk = entity.getLocation().getChunk();
        long count = 0L;
        for (Entity e : chunk.getEntities()) {
            if (e instanceof Monster) {
                count++;
            }
        }
        if (count >= maxMobs) {
            event.setCancelled(true);
            return;
        }
        double speedMult = plugin.getConfig().getDouble("modifiers.speed-multiplier", 1.5);
        double damageMult = plugin.getConfig().getDouble("modifiers.damage-multiplier", 2.0);
        AttributeInstance speed = entity.getAttribute(Attribute.MOVEMENT_SPEED);
        if (speed != null) {
            speed.setBaseValue(speed.getBaseValue() * speedMult);
        }
        AttributeInstance damage = entity.getAttribute(Attribute.ATTACK_DAMAGE);
        if (damage != null) {
            damage.setBaseValue(damage.getBaseValue() * damageMult);
        }
    }

    @EventHandler
    public void onEntityExplode(EntityExplodeEvent event) {
        World world = event.getEntity().getWorld();
        if (isEventWorld(world) && plugin.getConfig().getBoolean("anti-lag.disable-explosion-block-damage", true)) {
            event.blockList().clear();
        }
    }

    @EventHandler
    public void onMobPickup(EntityPickupItemEvent event) {
        if (!(event.getEntity() instanceof Monster)) {
            return;
        }
        World world = event.getEntity().getWorld();
        if (isEventWorld(world) && plugin.getConfig().getBoolean("anti-lag.disable-mob-item-pickup", true)) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onMobDeath(EntityDeathEvent event) {
        LivingEntity entity = event.getEntity();
        if (!(entity instanceof Monster)) {
            return;
        }
        World world = entity.getWorld();
        if (!isEventWorld(world)) {
            return;
        }
        if (!plugin.getWorldGuardHook().isMobSpawningAllowed(entity.getLocation())) {
            return;
        }
        // El boss reparte sus propias recompensas
        if (!plugin.getBossManager().isBoss(entity)) {
            String itemPath = "items.blood-essence";
            double dropChance = plugin.getItemManager().getDropChance(itemPath);
            if (random.nextDouble() * 100.0 <= dropChance) {
                ItemStack essence = plugin.getItemManager().buildItem(itemPath);
                world.dropItemNaturally(entity.getLocation(), essence);
                plugin.getItemManager().playDropSound(itemPath, entity.getLocation());
            }
        }
        if (entity.getKiller() != null) {
            plugin.getBloodMoonManager().addKill(entity.getKiller(), world);
        }
    }
}
