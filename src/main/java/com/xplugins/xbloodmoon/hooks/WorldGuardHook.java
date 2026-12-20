package com.xplugins.xbloodmoon.hooks;

import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.protection.ApplicableRegionSet;
import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.flags.StateFlag;
import com.sk89q.worldguard.protection.regions.RegionContainer;
import com.sk89q.worldguard.protection.regions.RegionQuery;
import org.bukkit.Bukkit;
import org.bukkit.Location;

public class WorldGuardHook {

    private final boolean worldGuardEnabled = Bukkit.getPluginManager().getPlugin("WorldGuard") != null;

    public boolean isWorldGuardEnabled() {
        return worldGuardEnabled;
    }

    /** false si la region tiene mob-spawning en DENY. */
    public boolean isMobSpawningAllowed(Location loc) {
        if (!worldGuardEnabled) {
            return true;
        }
        try {
            RegionContainer container = WorldGuard.getInstance().getPlatform().getRegionContainer();
            RegionQuery query = container.createQuery();
            ApplicableRegionSet set = query.getApplicableRegions(BukkitAdapter.adapt(loc));
            return set.queryState(null, Flags.MOB_SPAWNING) != StateFlag.State.DENY;
        } catch (Exception ignored) {
            return true;
        }
    }

    /** true si la ubicacion esta dentro de cualquier region protegida. */
    public boolean isInsideRegion(Location loc) {
        if (!worldGuardEnabled) {
            return false;
        }
        try {
            RegionContainer container = WorldGuard.getInstance().getPlatform().getRegionContainer();
            RegionQuery query = container.createQuery();
            return !query.getApplicableRegions(BukkitAdapter.adapt(loc)).getRegions().isEmpty();
        } catch (Exception ignored) {
            return false;
        }
    }
}
