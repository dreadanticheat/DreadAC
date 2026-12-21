package com.dreadac.checks;

import com.dreadac.DreadAC;
import com.dreadac.compat.Compat;
import com.dreadac.model.PlayerData;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerKickEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.lang.reflect.Method;
import java.net.InetSocketAddress;
import java.net.URL;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/** Misc modules: clients, accounts, chat, commands, ping, skins, capes and reconnects. */
public final class MiscCheck implements Listener {

    private static final Pattern VALID_NAME = Pattern.compile("^[A-Za-z0-9_]{1,16}$");

    private static final class State {
        final Deque<Long> chatTimes = new ArrayDeque<>();
        final Deque<Long> commandTimes = new ArrayDeque<>();
        long lastPingCheck;
        double lastYaw;
        double lastPitch;
        boolean hasRotation;
        long noRotationSince;
        double movedWithoutRotation;
        String initialSkin;
        String initialCape;
        boolean texturesChecked;
    }

    private static final class Textures {
        final URL skin;
        final URL cape;
        final boolean known;

        Textures(URL skin, URL cape, boolean known) {
            this.skin = skin;
            this.cape = cape;
            this.known = known;
        }
    }

    private final DreadAC plugin;
    private final Map<UUID, State> states = new ConcurrentHashMap<>();
    private final Map<UUID, Deque<Long>> kicks = new ConcurrentHashMap<>();

    public MiscCheck(DreadAC plugin) {
        this.plugin = plugin;
    }

    private State state(Player player) {
        return states.computeIfAbsent(player.getUniqueId(), id -> new State());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        states.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onKick(PlayerKickEvent event) {
        Deque<Long> list = kicks.computeIfAbsent(event.getPlayer().getUniqueId(), id -> new ArrayDeque<>());
        long now = System.currentTimeMillis();
        list.addLast(now);
        while (!list.isEmpty() && now - list.peekFirst() > 300_000L) {
            list.removeFirst();
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        State s = state(player);
        s.noRotationSince = System.currentTimeMillis();
        s.lastYaw = player.getLocation().getYaw();
        s.lastPitch = player.getLocation().getPitch();
        s.hasRotation = true;

        int waitTicks = Math.max(20, plugin.getConfig().getInt("checks.unknown-client.wait-ticks", 60));
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline()) {
                checkJoin(player, s);
            }
        }, waitTicks);
    }

    private void checkJoin(Player player, State s) {
        PlayerData data = plugin.updateData(player);
        String brand = data.getBrand() == null ? "" : data.getBrand().trim();
        String brandLower = brand.toLowerCase(Locale.ROOT);

        // BadClient.
        if (!brandLower.isEmpty() && !brandLower.equals("unknown")) {
            for (String blocked : plugin.getConfig().getStringList("checks.bad-client.blocked-brands")) {
                if (!blocked.isEmpty() && brandLower.contains(blocked.toLowerCase(Locale.ROOT))) {
                    CheckTrigger.hit(plugin, player, "bad-client",
                            "Blocked client brand '" + brand + "'");
                    break;
                }
            }

            // ClientBrand.
            List<String> allowedBrands = plugin.getConfig().getStringList("checks.client-brand.allowed-brands");
            boolean allowed = allowedBrands.isEmpty();
            for (String entry : allowedBrands) {
                String low = entry.toLowerCase(Locale.ROOT);
                if (brandLower.equals(low) || brandLower.contains(low)) {
                    allowed = true;
                    break;
                }
            }
            if (!allowed) {
                CheckTrigger.hit(plugin, player, "client-brand",
                        "Client brand '" + brand + "' is not in the allowed list");
            }
        }

        // UnknownClient.
        if (brandLower.isEmpty() || brandLower.equals("unknown")) {
            CheckTrigger.hit(plugin, player, "unknown-client",
                    "Client brand could not be read after join");
        }

        // LauncherCheck.
        String launcher = data.getLauncher() == null ? "Unknown" : data.getLauncher();
        if (!launcher.equalsIgnoreCase("Unknown") && !launcher.equalsIgnoreCase("Vanilla")) {
            List<String> allowedLaunchers = plugin.getConfig().getStringList("checks.launcher-check.allowed-launchers");
            boolean allowed = allowedLaunchers.isEmpty();
            for (String entry : allowedLaunchers) {
                if (launcher.equalsIgnoreCase(entry)) {
                    allowed = true;
                    break;
                }
            }
            if (!allowed) {
                CheckTrigger.hit(plugin, player, "launcher-check",
                        "Launcher '" + launcher + "' is not in the allowed list");
            }
        }

        // CrackedAccount: online-mode UUIDs are version 4.
        if (player.getUniqueId().version() != 4) {
            boolean flagOffline = plugin.getConfig().getBoolean("checks.cracked-account.flag-offline-mode", false);
            if (Bukkit.getOnlineMode() || flagOffline) {
                CheckTrigger.hit(plugin, player, "cracked-account",
                        "Account UUID is not premium (version " + player.getUniqueId().version() + ")");
            }
        }

        // AltAccount: too many different accounts on one IP.
        InetSocketAddress address = player.getAddress();
        if (address != null && address.getAddress() != null) {
            String ip = address.getAddress().getHostAddress();
            Set<UUID> accounts = new HashSet<>();
            for (Player online : Bukkit.getOnlinePlayers()) {
                InetSocketAddress other = online.getAddress();
                if (other != null && other.getAddress() != null
                        && other.getAddress().getHostAddress().equals(ip)) {
                    accounts.add(online.getUniqueId());
                }
            }
            int maxAccounts = plugin.getConfig().getInt("checks.alt-account.max-accounts-per-ip", 2);
            if (accounts.size() > maxAccounts) {
                CheckTrigger.hit(plugin, player, "alt-account",
                        accounts.size() + " accounts online from " + ip + " (max " + maxAccounts + ")");
            }
        }

        // NameSpoof: profile name must match the player name and be a valid Minecraft name.
        if (!VALID_NAME.matcher(player.getName()).matches()) {
            CheckTrigger.hit(plugin, player, "name-spoof",
                    "Player name '" + player.getName() + "' is not a valid Minecraft name");
        } else {
            String profileName = profileName(player);
            if (profileName != null && !profileName.isEmpty() && !profileName.equalsIgnoreCase(player.getName())) {
                CheckTrigger.hit(plugin, player, "name-spoof",
                        "Name '" + player.getName() + "' does not match profile name '" + profileName + "'");
            }
        }

        // SkinCheck and CapeCheck.
        checkTextures(player, s);

        // AutoReconnect: several kicks in a short time followed by a join.
        Deque<Long> recentKicks = kicks.get(player.getUniqueId());
        if (recentKicks != null) {
            long window = plugin.getConfig().getLong("checks.auto-reconnect.window-seconds", 60) * 1000L;
            long now = System.currentTimeMillis();
            recentKicks.removeIf(t -> now - t > window);
            int minReconnects = plugin.getConfig().getInt("checks.auto-reconnect.min-reconnects", 2);
            if (recentKicks.size() >= minReconnects) {
                CheckTrigger.hit(plugin, player, "auto-reconnect",
                        "Rejoined after " + recentKicks.size() + " kicks in " + (window / 1000) + "s");
                recentKicks.clear();
            }
        }
    }

    private void checkTextures(Player player, State s) {
        Textures textures = textures(player);
        if (!textures.known) {
            return;
        }
        boolean skipOffline = plugin.getConfig().getBoolean("checks.skin-check.skip-offline", true);
        if (!Bukkit.getOnlineMode() && skipOffline) {
            return;
        }
        if (!s.texturesChecked) {
            s.texturesChecked = true;
            s.initialSkin = textures.skin == null ? null : textures.skin.toString();
            s.initialCape = textures.cape == null ? null : textures.cape.toString();
        }

        // SkinCheck.
        if (plugin.getConfig().getBoolean("checks.skin-check.require-skin", true) && textures.skin == null) {
            CheckTrigger.hit(plugin, player, "skin-check", "Account has no skin texture");
        } else if (textures.skin != null && !validTextureUrl(textures.skin)) {
            CheckTrigger.hit(plugin, player, "skin-check",
                    "Skin URL host '" + textures.skin.getHost() + "' is not a Mojang texture host");
        } else if (textures.skin != null && s.initialSkin != null
                && !s.initialSkin.equals(textures.skin.toString())) {
            CheckTrigger.hit(plugin, player, "skin-check", "Skin texture changed during the session");
        }

        // CapeCheck.
        if (plugin.getConfig().getBoolean("checks.cape-check.require-cape", false) && textures.cape == null) {
            CheckTrigger.hit(plugin, player, "cape-check", "Account has no cape texture");
        } else if (textures.cape != null && !validTextureUrl(textures.cape)) {
            CheckTrigger.hit(plugin, player, "cape-check",
                    "Cape URL host '" + textures.cape.getHost() + "' is not a Mojang texture host");
        } else if (textures.cape != null && s.initialCape != null
                && !s.initialCape.equals(textures.cape.toString())) {
            CheckTrigger.hit(plugin, player, "cape-check", "Cape texture changed during the session");
        }
    }

    private static boolean validTextureUrl(URL url) {
        String protocol = url.getProtocol();
        String host = url.getHost() == null ? "" : url.getHost().toLowerCase(Locale.ROOT);
        if (!protocol.equalsIgnoreCase("http") && !protocol.equalsIgnoreCase("https")) {
            return false;
        }
        return host.equals("minecraft.net") || host.endsWith(".minecraft.net")
                || host.equals("mojang.com") || host.endsWith(".mojang.com");
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        Player player = event.getPlayer();
        State s = state(player);
        long now = System.currentTimeMillis();
        org.bukkit.Location from = event.getFrom();
        org.bukkit.Location to = event.getTo();
        if (to == null) {
            return;
        }

        // PingLimit.
        if (now - s.lastPingCheck >= 1000L) {
            s.lastPingCheck = now;
            int maxPing = plugin.getConfig().getInt("checks.ping-limit.max-ping", 600);
            int ping = Compat.ping(player);
            if (ping > maxPing) {
                CheckTrigger.hit(plugin, player, "ping-limit",
                        "Ping " + ping + " ms (max " + maxPing + ")");
            }
        }

        // Bot: long movement without any look change.
        double dx = to.getX() - from.getX();
        double dz = to.getZ() - from.getZ();
        double horizontal = Math.hypot(dx, dz);
        double dyaw = Math.abs(to.getYaw() - from.getYaw());
        if (dyaw > 180.0) {
            dyaw = 360.0 - dyaw;
        }
        double dpitch = Math.abs(to.getPitch() - from.getPitch());
        boolean rotated = dyaw > 0.05 || dpitch > 0.05;
        if (rotated) {
            s.noRotationSince = now;
            s.movedWithoutRotation = 0.0;
        } else if (horizontal > 0.01) {
            if (s.noRotationSince == 0) {
                s.noRotationSince = now;
            }
            s.movedWithoutRotation += horizontal;
            long minSeconds = plugin.getConfig().getLong("checks.bot.min-seconds", 20);
            double minDistance = plugin.getConfig().getDouble("checks.bot.min-distance", 30.0);
            if (now - s.noRotationSince >= minSeconds * 1000L
                    && s.movedWithoutRotation >= minDistance) {
                CheckTrigger.hit(plugin, player, "bot",
                        String.format(Locale.ROOT, "Moved %.1f blocks for %ds without turning",
                                s.movedWithoutRotation, minSeconds));
                s.noRotationSince = now;
                s.movedWithoutRotation = 0.0;
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onChat(AsyncPlayerChatEvent event) {
        Player player = event.getPlayer();
        State s = state(player);
        long now = System.currentTimeMillis();
        long window = Math.max(1, plugin.getConfig().getLong("checks.chat-flood.window-seconds", 4)) * 1000L;
        s.chatTimes.addLast(now);
        while (!s.chatTimes.isEmpty() && now - s.chatTimes.peekFirst() > window) {
            s.chatTimes.removeFirst();
        }
        int max = plugin.getConfig().getInt("checks.chat-flood.max-messages", 6);
        if (s.chatTimes.size() > max) {
            flagSync(player, "chat-flood",
                    "Sent " + s.chatTimes.size() + " chat messages in " + (window / 1000) + "s (max " + max + ")");
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        Player player = event.getPlayer();
        State s = state(player);
        long now = System.currentTimeMillis();
        long window = Math.max(1, plugin.getConfig().getLong("checks.command-spam.window-seconds", 5)) * 1000L;
        s.commandTimes.addLast(now);
        while (!s.commandTimes.isEmpty() && now - s.commandTimes.peekFirst() > window) {
            s.commandTimes.removeFirst();
        }
        int max = plugin.getConfig().getInt("checks.command-spam.max-commands", 10);
        if (s.commandTimes.size() > max) {
            flagSync(player, "command-spam",
                    "Sent " + s.commandTimes.size() + " commands in " + (window / 1000) + "s (max " + max + ")");
        }
    }

    private void flagSync(Player player, String id, String detail) {
        if (Bukkit.isPrimaryThread()) {
            CheckTrigger.hit(plugin, player, id, detail);
        } else {
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (player.isOnline()) {
                    CheckTrigger.hit(plugin, player, id, detail);
                }
            });
        }
    }

    private static String profileName(Player player) {
        try {
            Object profile = invoke(player, "getPlayerProfile");
            if (profile == null) {
                return null;
            }
            Object name = invoke(profile, "getName");
            return name instanceof String ? (String) name : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Textures textures(Player player) {
        try {
            Object profile = invoke(player, "getPlayerProfile");
            if (profile == null) {
                return new Textures(null, null, false);
            }
            Object textures;
            try {
                textures = invoke(profile, "getTextures");
            } catch (Throwable ignored) {
                return new Textures(null, null, false);
            }
            if (textures == null) {
                return new Textures(null, null, true);
            }
            Object skin = invoke(textures, "getSkin");
            Object cape = invoke(textures, "getCape");
            return new Textures(skin instanceof URL ? (URL) skin : null,
                    cape instanceof URL ? (URL) cape : null, true);
        } catch (Throwable ignored) {
            return new Textures(null, null, false);
        }
    }

    private static Object invoke(Object target, String method) throws Exception {
        Method m = target.getClass().getMethod(method);
        try {
            return m.invoke(target);
        } catch (IllegalAccessException e) {
            Method apiMethod = target.getClass().getInterfaces().length > 0
                    ? findInterfaceMethod(target.getClass(), method) : null;
            if (apiMethod != null) {
                return apiMethod.invoke(target);
            }
            throw e;
        }
    }

    private static Method findInterfaceMethod(Class<?> type, String name) {
        for (Class<?> iface : type.getInterfaces()) {
            try {
                return iface.getMethod(name);
            } catch (NoSuchMethodException ignored) {
                Method nested = findInterfaceMethod(iface, name);
                if (nested != null) {
                    return nested;
                }
            }
        }
        Class<?> parent = type.getSuperclass();
        if (parent != null && parent != Object.class) {
            return findInterfaceMethod(parent, name);
        }
        return null;
    }
}
