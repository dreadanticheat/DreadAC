package com.dreadac;

import com.dreadac.checks.AimCheck;
import com.dreadac.checks.CheckSettings;
import com.dreadac.checks.CheckTrigger;
import com.dreadac.checks.Checks;
import com.dreadac.checks.CombatCheck;
import com.dreadac.checks.MiscCheck;
import com.dreadac.checks.MovementCheck;
import com.dreadac.checks.PlayerCheck;
import com.dreadac.checks.ReachCheck;
import com.dreadac.checks.VelocityCheck;
import com.dreadac.checks.WorldCheck;
import com.dreadac.compat.Compat;
import com.dreadac.compat.ServerVersion;
import com.dreadac.command.DreadCommand;
import com.dreadac.gui.ConfigGui;
import com.dreadac.model.FlagEntry;
import com.dreadac.model.PlayerData;
import com.dreadac.vpn.VpnService;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.lang.reflect.Method;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class DreadAC extends JavaPlugin implements Listener {

    private static DreadAC instance;

    private final Map<UUID, PlayerData> players = new ConcurrentHashMap<>();
    private final SimpleDateFormat logFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT);
    /** Channel used to send flag data to the DreadAC Client Mod. */
    private static final String ALERT_CHANNEL = "dreadac:alerts";
    private VpnService vpnService;

    public static DreadAC get() {
        return instance;
    }

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();
        Checks.syncConfig(this);
        new File(getDataFolder(), "logs").mkdirs();

        vpnService = new VpnService(this);

        Bukkit.getPluginManager().registerEvents(this, this);
        Bukkit.getPluginManager().registerEvents(new ReachCheck(this), this);
        Bukkit.getPluginManager().registerEvents(new AimCheck(this), this);
        Bukkit.getPluginManager().registerEvents(new VelocityCheck(this), this);
        CombatCheck combat = new CombatCheck(this);
        MovementCheck movement = new MovementCheck(this);
        WorldCheck world = new WorldCheck(this);
        PlayerCheck playerCheck = new PlayerCheck(this);
        Bukkit.getPluginManager().registerEvents(combat, this);
        Bukkit.getPluginManager().registerEvents(movement, this);
        Bukkit.getPluginManager().registerEvents(world, this);
        Bukkit.getPluginManager().registerEvents(playerCheck, this);
        Bukkit.getPluginManager().registerEvents(new MiscCheck(this), this);

        // Events that do not exist on 1.8 are in separate classes. They are loaded only
        // when the server version has them, so the same jar runs on 1.8 and 26.x.
        registerOptional(1, 9, "com.dreadac.checks.modern.SwapHandsListener", combat);
        registerOptional(1, 11, "com.dreadac.checks.modern.ResurrectListener", playerCheck);
        registerOptional(1, 18, "com.dreadac.checks.modern.BlockDamageAbortListener", world);
        registerOptional(1, 12, "com.dreadac.checks.modern.PickupListener", world);
        registerOptional(1, 13, "com.dreadac.checks.modern.RiptideListener", movement, world);
        registerOptional(1, 13, "com.dreadac.checks.modern.PotionEffectListener", playerCheck);
        ConfigGui.register(this);
        getServer().getMessenger().registerOutgoingPluginChannel(this, ALERT_CHANNEL);

        DreadCommand command = new DreadCommand(this);
        if (getCommand("dread") != null) {
            getCommand("dread").setExecutor(command);
            getCommand("dread").setTabCompleter(command);
        }

        getLogger().info("DreadAC v" + getDescription().getVersion() + " enabled. Server Minecraft: "
                + ServerVersion.minecraftVersion() + " (" + ServerVersion.describeServerStatus() + ")");
    }

    /** Registers a listener class that only exists on newer Minecraft versions. */
    private void registerOptional(int minMajor, int minMinor, String className, Object... args) {
        if (!ServerVersion.atLeast(minMajor, minMinor)) {
            return;
        }
        try {
            Class<?> type = Class.forName(className);
            Class<?>[] paramTypes = new Class<?>[args.length + 1];
            Object[] values = new Object[args.length + 1];
            paramTypes[0] = DreadAC.class;
            values[0] = this;
            for (int i = 0; i < args.length; i++) {
                paramTypes[i + 1] = args[i].getClass();
                values[i + 1] = args[i];
            }
            Listener listener = (Listener) type.getConstructor(paramTypes).newInstance(values);
            Bukkit.getPluginManager().registerEvents(listener, this);
        } catch (Throwable error) {
            getLogger().warning("Optional listener " + className
                    + " is not available on Minecraft " + ServerVersion.minecraftVersion() + ": " + error);
        }
    }

    @Override
    public void onDisable() {
        getServer().getMessenger().unregisterOutgoingPluginChannel(this, ALERT_CHANNEL);
        players.clear();
        CheckTrigger.clearAll();
        getLogger().info("DreadAC disabled.");
    }

    public VpnService getVpnService() {
        return vpnService;
    }

    /** Returns the stored data for an online player, or null. */
    public PlayerData getData(Player player) {
        return players.get(player.getUniqueId());
    }

    /** Refreshes stored client details for an online player. */
    public PlayerData updateData(Player player) {
        PlayerData data = players.computeIfAbsent(player.getUniqueId(),
                id -> new PlayerData(id, player.getName()));
        data.setName(player.getName());
        data.setLastSeen(System.currentTimeMillis());

        String brand = clientBrandOf(player);
        if (brand == null || brand.isEmpty()) {
            brand = "unknown";
        }
        data.setBrand(brand);
        data.setLauncher(launcherFromBrand(brand));
        data.setClientVersion(versionFromProtocol(protocolOf(player)));

        InetSocketAddress address = player.getAddress();
        if (address != null && address.getAddress() != null) {
            data.setIp(address.getAddress().getHostAddress());
        }
        return data;
    }

    /** Calls updateData, creating the entry when needed. */
    public PlayerData dataOf(Player player) {
        PlayerData data = getData(player);
        if (data == null) {
            data = updateData(player);
        }
        return data;
    }

    /** Records a detection, logs it, alerts staff, and runs the check's punishments. */
    public void flag(Player player, String check, String detail) {
        Checks.Def def = Checks.find(check);
        String id = def != null ? def.getId() : check.toLowerCase(Locale.ROOT);
        String display = def != null ? def.getName() : check;
        // Game mode list, creative/spectator default skip and bypass are checked here.
        if (!CheckSettings.gamemodeAllowed(this, player, id)) {
            return;
        }
        PlayerData data = updateData(player);
        long now = System.currentTimeMillis();
        long resetMillis = getConfig().getLong("violation-reset-seconds", 15) * 1000L;
        int violations = data.raiseViolation(id, resetMillis);
        data.addFlag(new FlagEntry(display, violations, detail, now),
                getConfig().getInt("logs.memory-limit", 50));
        writeLog(player.getName(), display, violations, detail, now);

        String line = ChatColor.translateAlternateColorCodes('&',
                "&8[&cDreadAC&8] &f" + player.getName() + " &7failed &c" + display
                        + " &8(&7VL " + violations + "&8) &7- " + detail);
        byte[] alertPayload = buildAlertPayload(player.getName(), display, violations, detail, now)
                .getBytes(StandardCharsets.UTF_8);
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (!online.hasPermission("dreadac.alerts")) {
                continue;
            }
            PlayerData adminData = dataOf(online);
            if (adminData.isAlerts()) {
                online.sendMessage(line);
                // Send the same flag to the DreadAC Client Mod, when the staff member has it.
                try {
                    online.sendPluginMessage(this, ALERT_CHANNEL, alertPayload);
                } catch (Exception ignored) {
                    // The client has no mod or the channel is not ready. Chat alerts still work.
                }
            }
        }
        getLogger().info(player.getName() + " failed " + display + " (VL " + violations + "): " + detail);

        com.dreadac.punish.Punishments.apply(this, player, id, violations);
    }

    /** Builds the JSON alert that the DreadAC Client Mod shows in its HUD. */
    private static String buildAlertPayload(String name, String check, int violations, String detail, long time) {
        return "{\"player\":\"" + jsonEscape(name)
                + "\",\"check\":\"" + jsonEscape(check)
                + "\",\"vl\":" + violations
                + ",\"detail\":\"" + jsonEscape(detail)
                + "\",\"time\":" + time + "}";
    }

    private static String jsonEscape(String value) {
        if (value == null) {
            return "";
        }
        StringBuilder out = new StringBuilder(value.length() + 16);
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"':
                    out.append("\\\"");
                    break;
                case '\\':
                    out.append("\\\\");
                    break;
                case '\n':
                    out.append("\\n");
                    break;
                case '\r':
                    out.append("\\r");
                    break;
                case '\t':
                    out.append("\\t");
                    break;
                default:
                    if (c < 0x20) {
                        out.append(String.format("\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
            }
        }
        return out.toString();
    }

    private void writeLog(String name, String check, int violations, String detail, long time) {
        if (!getConfig().getBoolean("logs.enabled", true)) {
            return;
        }
        File file = new File(getDataFolder(), "logs/flags.log");
        try (PrintWriter out = new PrintWriter(new FileWriter(file, true))) {
            out.println(logFormat.format(new Date(time)) + " | " + name + " | " + check
                    + " | VL " + violations + " | " + detail);
        } catch (IOException e) {
            getLogger().warning("Could not write flags.log: " + e.getMessage());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        PlayerData data = updateData(player);
        data.setAlerts(true);

        // The client brand arrives shortly after join, so refresh it next tick.
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (player.isOnline()) {
                updateData(player);
            }
        }, 20L);

        if (getConfig().getBoolean("vpn.check-on-join", true)) {
            Bukkit.getScheduler().runTaskLater(this, () -> {
                if (player.isOnline()) {
                    vpnService.checkAsync(player, null);
                }
            }, 40L);
        }

        if (getConfig().getBoolean("alerts.announce-join", true)
                && player.hasPermission("dreadac.alerts")) {
            Bukkit.getScheduler().runTaskLater(this, () -> {
                if (!player.isOnline()) {
                    return;
                }
                PlayerData fresh = dataOf(player);
                player.sendMessage(ChatColor.translateAlternateColorCodes('&',
                        "&8[&cDreadAC&8] &7Alerts are &a" + (fresh.isAlerts() ? "ON" : "OFF")
                                + "&7. Use &f/dread alerts &7to toggle them."));
            }, 45L);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        PlayerData data = players.get(event.getPlayer().getUniqueId());
        if (data != null) {
            data.setLastSeen(System.currentTimeMillis());
        }
        CheckTrigger.clear(event.getPlayer().getUniqueId());
    }

    // ------------------------------------------------------------------
    // Client detection helpers
    // ------------------------------------------------------------------

    public static String launcherFromBrand(String rawBrand) {
        if (rawBrand == null) {
            return "Unknown";
        }
        String brand = rawBrand.toLowerCase(Locale.ROOT);
        if (brand.isEmpty() || brand.equals("unknown") || brand.equals("vanilla")) {
            return "Vanilla";
        }
        if (brand.contains("lunar")) {
            return "Lunar Client";
        }
        if (brand.contains("badlion") || brand.equals("blc")) {
            return "Badlion Client";
        }
        if (brand.contains("labymod")) {
            return "LabyMod";
        }
        if (brand.contains("feather")) {
            return "Feather Client";
        }
        if (brand.contains("neoforge")) {
            return "NeoForge";
        }
        if (brand.contains("fabric")) {
            return "Fabric";
        }
        if (brand.contains("quilt")) {
            return "Quilt";
        }
        if (brand.contains("forge")) {
            return "Forge";
        }
        if (brand.contains("optifine")) {
            return "OptiFine";
        }
        if (brand.contains("lunarclient")) {
            return "Lunar Client";
        }
        return rawBrand;
    }

    /** Reads the client brand. Paper has this method; old Spigot does not. */
    public static String clientBrandOf(Player player) {
        return Compat.clientBrand(player);
    }

    /** Reads the protocol version with reflection so it works across server builds. */
    public static int protocolOf(Player player) {
        return Compat.protocol(player);
    }

    public static String versionFromProtocol(int protocol) {
        String known = ServerVersion.versionFromProtocol(protocol);
        if (!"Unknown".equals(known)) {
            return known;
        }
        if (protocol <= 0 && ServerVersion.isLegacy()) {
            return "1.8.x";
        }
        return "Unknown";
    }
}
