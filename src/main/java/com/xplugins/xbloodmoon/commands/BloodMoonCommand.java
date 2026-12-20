package com.xplugins.xbloodmoon.commands;

import com.xplugins.xbloodmoon.XBloodMoon;
import com.xplugins.xbloodmoon.managers.AltarManager;
import com.xplugins.xbloodmoon.managers.BossManager;
import com.xplugins.xbloodmoon.util.Text;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

public class BloodMoonCommand implements CommandExecutor, TabCompleter {

    private final XBloodMoon plugin;
    private static final List<String> ADMIN_SUBS = Arrays.asList("start", "stop", "reload", "wave", "boss", "altar", "shop", "help");
    private static final List<String> DEFAULT_SUBS = Arrays.asList("shop", "help");

    public BloodMoonCommand(XBloodMoon plugin) {
        this.plugin = plugin;
    }

    private boolean hasAdmin(CommandSender sender) {
        String perm = plugin.getConfig().getString("permissions.admin", "xbloodmoon.admin");
        return perm.equalsIgnoreCase("default") || perm.equalsIgnoreCase("none") || sender.hasPermission(perm);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        boolean admin = hasAdmin(sender);
        if (args.length == 0 || args[0].equalsIgnoreCase("help")) {
            List<String> helpLines = plugin.getLang().getStringList(admin ? "help.admin" : "help.default");
            helpLines.forEach(line -> sender.sendMessage(Text.color(line)));
            return true;
        }
        String sub = args[0].toLowerCase();

        // ---- tienda (jugadores) ----
        if (sub.equals("shop")) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage(plugin.prefixed("messages.console-player-only"));
                return true;
            }
            if (args.length > 1 && args[1].equalsIgnoreCase("edit")) {
                if (!admin) {
                    sender.sendMessage(plugin.prefixed("messages.no-permission"));
                } else {
                    plugin.getShopManager().openEdit(player);
                }
            } else if (!admin && !player.hasPermission("xbloodmoon.shop")) {
                sender.sendMessage(plugin.prefixed("messages.no-permission"));
            } else {
                plugin.getShopManager().openBuy(player);
            }
            return true;
        }

        if (!admin) {
            sender.sendMessage(plugin.prefixed("messages.no-permission"));
            return true;
        }
        if (sub.equals("reload")) {
            plugin.reloadPlugin();
            sender.sendMessage(plugin.prefixed("messages.reloaded"));
            return true;
        }
        if (!(sender instanceof Player player)) {
            sender.sendMessage(plugin.prefixed("messages.console-player-only"));
            return true;
        }
        World world = player.getWorld();
        if (!plugin.getConfig().getStringList("bloodmoon.allowed-worlds").contains(world.getName())) {
            player.sendMessage(plugin.prefixed("messages.not-allowed-world"));
            return true;
        }
        boolean active = plugin.getBloodMoonManager().isBloodMoonActive(world);

        switch (sub) {
            case "start" -> {
                if (active) {
                    player.sendMessage(plugin.prefixed("messages.already-active"));
                } else {
                    world.setTime(plugin.getConfig().getLong("bloodmoon.start-time", 13000L));
                    plugin.getBloodMoonManager().startBloodMoon(world);
                    player.sendMessage(plugin.prefixed("messages.forced-start"));
                }
            }
            case "stop" -> {
                if (!active) {
                    player.sendMessage(plugin.prefixed("messages.not-active"));
                } else {
                    plugin.getBloodMoonManager().stopBloodMoon(world);
                    player.sendMessage(plugin.prefixed("messages.forced-stop"));
                }
            }
            case "wave" -> {
                if (!active) {
                    player.sendMessage(plugin.prefixed("messages.need-event"));
                } else if (plugin.getWaveManager().forceNextWave(world)) {
                    player.sendMessage(plugin.prefixed("messages.wave-skipped"));
                } else {
                    player.sendMessage(plugin.prefixed("messages.invalid-command"));
                }
            }
            case "boss" -> handleBoss(player, world, args, active);
            case "altar" -> handleAltar(player, world, args, active);
            default -> player.sendMessage(plugin.prefixed("messages.invalid-command"));
        }
        return true;
    }

    private void handleBoss(Player player, World world, String[] args, boolean active) {
        String action = args.length > 1 ? args[1].toLowerCase() : "";
        switch (action) {
            case "spawn" -> {
                if (!active) {
                    player.sendMessage(plugin.prefixed("messages.need-event"));
                } else if (!plugin.getBossManager().getConfig().getBoolean("enabled", true)) {
                    player.sendMessage(plugin.prefixed("messages.boss-disabled"));
                } else if (plugin.getBossManager().hasBoss(world)) {
                    player.sendMessage(plugin.prefixed("messages.boss-already"));
                } else if (plugin.getBossManager().spawn(world)) {
                    player.sendMessage(plugin.prefixed("messages.boss-spawned"));
                } else {
                    player.sendMessage(plugin.prefixed("messages.invalid-command"));
                }
            }
            case "kill" -> player.sendMessage(plugin.prefixed(
                    plugin.getBossManager().kill(world) ? "messages.boss-killed" : "messages.boss-none"));
            case "rewards" -> plugin.getRewardEditor().open(player, "boss.editor-title",
                    plugin.getBossManager().getConfig(), BossManager.FILE, "rewards.items");
            default -> player.sendMessage(plugin.prefixed("messages.invalid-command"));
        }
    }

    private void handleAltar(Player player, World world, String[] args, boolean active) {
        String action = args.length > 1 ? args[1].toLowerCase() : "";
        switch (action) {
            case "spawn" -> {
                if (!active) {
                    player.sendMessage(plugin.prefixed("messages.need-event"));
                } else if (plugin.getAltarManager().hasAltar(world)) {
                    player.sendMessage(plugin.prefixed("messages.already-active"));
                } else {
                    player.sendMessage(plugin.prefixed(
                            plugin.getAltarManager().spawn(world) ? "messages.altar-spawned" : "messages.altar-failed"));
                }
            }
            case "remove" -> player.sendMessage(plugin.prefixed(
                    plugin.getAltarManager().remove(world) ? "messages.altar-removed" : "messages.altar-none"));
            case "rewards" -> plugin.getRewardEditor().open(player, "altar.editor-title",
                    plugin.getAltarManager().getConfig(), AltarManager.FILE, "rewards.items");
            default -> player.sendMessage(plugin.prefixed("messages.invalid-command"));
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        boolean admin = hasAdmin(sender);
        if (args.length == 1) {
            String input = args[0].toLowerCase();
            return (admin ? ADMIN_SUBS : DEFAULT_SUBS).stream().filter(s -> s.startsWith(input)).collect(Collectors.toList());
        }
        if (args.length == 2 && admin) {
            String input = args[1].toLowerCase();
            List<String> opts = switch (args[0].toLowerCase()) {
                case "boss" -> Arrays.asList("spawn", "kill", "rewards");
                case "altar" -> Arrays.asList("spawn", "remove", "rewards");
                case "shop" -> Collections.singletonList("edit");
                default -> Collections.emptyList();
            };
            return opts.stream().filter(s -> s.startsWith(input)).collect(Collectors.toList());
        }
        return Collections.emptyList();
    }
}
