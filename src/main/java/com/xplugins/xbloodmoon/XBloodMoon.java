package com.xplugins.xbloodmoon;

import com.xplugins.xbloodmoon.commands.BloodMoonCommand;
import com.xplugins.xbloodmoon.gui.RewardEditor;
import com.xplugins.xbloodmoon.hooks.WorldGuardHook;
import com.xplugins.xbloodmoon.listeners.MobSpawnListener;
import com.xplugins.xbloodmoon.listeners.SleepListener;
import com.xplugins.xbloodmoon.listeners.TimeCheckListener;
import com.xplugins.xbloodmoon.managers.AltarManager;
import com.xplugins.xbloodmoon.managers.BloodMoonManager;
import com.xplugins.xbloodmoon.managers.BossManager;
import com.xplugins.xbloodmoon.managers.DataManager;
import com.xplugins.xbloodmoon.managers.DiscordWebhookManager;
import com.xplugins.xbloodmoon.managers.ItemManager;
import com.xplugins.xbloodmoon.managers.ShopManager;
import com.xplugins.xbloodmoon.managers.WaveManager;
import com.xplugins.xbloodmoon.util.Cfg;
import com.xplugins.xbloodmoon.util.Text;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

public final class XBloodMoon extends JavaPlugin {

    private static XBloodMoon instance;
    private BloodMoonManager bloodMoonManager;
    private DiscordWebhookManager discordWebhookManager;
    private DataManager dataManager;
    private ItemManager itemManager;
    private WorldGuardHook worldGuardHook;
    private WaveManager waveManager;
    private BossManager bossManager;
    private AltarManager altarManager;
    private ShopManager shopManager;
    private RewardEditor rewardEditor;
    private YamlConfiguration langConfig;

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();
        langConfig = Cfg.loadMerged(this, "lang.yml");
        dataManager = new DataManager(this);
        itemManager = new ItemManager(this);
        worldGuardHook = new WorldGuardHook();
        discordWebhookManager = new DiscordWebhookManager(this);
        waveManager = new WaveManager(this);
        bossManager = new BossManager(this);
        altarManager = new AltarManager(this);
        bloodMoonManager = new BloodMoonManager(this);
        shopManager = new ShopManager(this);
        rewardEditor = new RewardEditor(this);

        BloodMoonCommand bmc = new BloodMoonCommand(this);
        getCommand("bloodmoon").setExecutor(bmc);
        getCommand("bloodmoon").setTabCompleter(bmc);

        var pm = getServer().getPluginManager();
        pm.registerEvents(new TimeCheckListener(this), this);
        pm.registerEvents(new MobSpawnListener(this), this);
        pm.registerEvents(new SleepListener(this), this);
        pm.registerEvents(bossManager, this);
        pm.registerEvents(altarManager, this);
        pm.registerEvents(shopManager, this);
        pm.registerEvents(rewardEditor, this);

        altarManager.restoreLeftovers();
        printBanner("&#FF0000", "&aEnabled successfully.");
    }

    @Override
    public void onDisable() {
        if (bloodMoonManager != null) {
            bloodMoonManager.stopAll();
        }
        if (altarManager != null) {
            altarManager.stopAll();
        }
        printBanner("&#555555", "&cDisabled.");
    }

    public void reloadPlugin() {
        reloadConfig();
        langConfig = Cfg.loadMerged(this, "lang.yml");
        itemManager.reload();
        discordWebhookManager.reloadConfig();
        waveManager.reload();
        bossManager.reload();
        altarManager.reload();
        shopManager.reload();
    }

    private void printBanner(String color, String status) {
        String[] lines = {
            "        ___ _                 _                          ",
            "__  __ / __\\ | ___   ___   __| | /\\/\\   ___   ___  _ __  ",
            "\\ \\/ //__\\// |/ _ \\ / _ \\ / _` |/    \\ / _ \\ / _ \\| '_ \\ ",
            " >  </ \\/  \\ | (_) | (_) | (_| / /\\/\\ \\ (_) | (_) | | | |",
            "/_/\\_\\_____/_|\\___/ \\___/ \\__,_\\/    \\/\\___/ \\___/|_| |_|",
            " "
        };
        for (String line : lines) {
            getServer().getConsoleSender().sendMessage(Text.color(color + line));
        }
        getServer().getConsoleSender().sendMessage(Text.color(color + " " + status));
    }

    /** Compatibilidad: delega en Text.color. */
    public static String color(String message) {
        return Text.color(message);
    }

    /** Mensaje de lang.yml ya coloreado. */
    public String msg(String key) {
        return Text.color(langConfig.getString(key, ""));
    }

    public String prefixed(String key) {
        return msg("prefix") + msg(key);
    }

    public static XBloodMoon getInstance() {
        return instance;
    }

    public BloodMoonManager getBloodMoonManager() { return bloodMoonManager; }
    public DiscordWebhookManager getDiscordWebhookManager() { return discordWebhookManager; }
    public DataManager getDataManager() { return dataManager; }
    public ItemManager getItemManager() { return itemManager; }
    public WorldGuardHook getWorldGuardHook() { return worldGuardHook; }
    public WaveManager getWaveManager() { return waveManager; }
    public BossManager getBossManager() { return bossManager; }
    public AltarManager getAltarManager() { return altarManager; }
    public ShopManager getShopManager() { return shopManager; }
    public RewardEditor getRewardEditor() { return rewardEditor; }
    public FileConfiguration getLang() { return langConfig; }
}
