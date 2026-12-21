package com.dreadac.command;

import com.dreadac.DreadAC;
import com.dreadac.compat.Compat;
import com.dreadac.compat.ServerVersion;
import com.dreadac.gui.ConfigGui;
import com.dreadac.model.FlagEntry;
import com.dreadac.model.PlayerData;
import com.dreadac.vpn.VpnService;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public final class DreadCommand implements CommandExecutor, TabCompleter {

    private static final String PREFIX = "&8[&cDreadAC&8] &7";
    private static final List<String> SUBCOMMANDS = Arrays.asList(
            "alerts", "profile", "logs", "vpn", "reload", "help", "version", "gui");

    private final DreadAC plugin;
    private final SimpleDateFormat shortFormat = new SimpleDateFormat("MM-dd HH:mm", Locale.ROOT);

    public DreadCommand(DreadAC plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            sendHelp(sender, label);
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "alerts":
                return alerts(sender);
            case "profile":
                return profile(sender, args);
            case "logs":
                return logs(sender, args);
            case "vpn":
                return vpn(sender, args);
            case "reload":
                return reload(sender);
            case "help":
                sendHelp(sender, label);
                return true;
            case "version":
                return version(sender, args);
            case "gui":
                return gui(sender);
            default:
                msg(sender, "&cUnknown command. Use &f/" + label + " help&c.");
                return true;
        }
    }

    private boolean alerts(CommandSender sender) {
        if (!has(sender, "dreadac.alerts")) {
            return true;
        }
        if (!(sender instanceof Player)) {
            msg(sender, "Only players can toggle alerts.");
            return true;
        }
        Player player = (Player) sender;
        PlayerData data = plugin.dataOf(player);
        data.setAlerts(!data.isAlerts());
        msg(player, "Alerts are now " + (data.isAlerts() ? "&aON" : "&cOFF") + "&7.");
        return true;
    }

    private boolean profile(CommandSender sender, String[] args) {
        if (!has(sender, "dreadac.profile")) {
            return true;
        }
        Player target = target(sender, args);
        if (target == null) {
            msg(sender, args.length > 1
                    ? "&cPlayer &f" + args[1] + "&c is not online."
                    : "&cUsage: /dread profile [player]");
            return true;
        }
        PlayerData data = plugin.updateData(target);
        VpnService.Result vpn = plugin.getVpnService().getCached(target.getUniqueId());

        msg(sender, "&cProfile &8- &f" + target.getName());
        msg(sender, "&7Client version: &f" + data.getClientVersion());
        msg(sender, "&7Launcher: &f" + data.getLauncher());
        msg(sender, "&7Client brand: &f" + data.getBrand());
        msg(sender, "&7Address: &f" + data.getIp());
        msg(sender, "&7Ping: &f" + Compat.ping(target) + " ms");
        msg(sender, "&7VPN / Proxy: &f" + describeVpn(vpn));
        msg(sender, "&7Recorded flags: &f" + data.getFlags().size());
        return true;
    }

    private boolean logs(CommandSender sender, String[] args) {
        if (!has(sender, "dreadac.logs")) {
            return true;
        }
        String name;
        List<String[]> entries = new ArrayList<>();

        if (args.length > 1) {
            Player online = Bukkit.getPlayerExact(args[1]);
            if (online != null) {
                name = online.getName();
                for (FlagEntry entry : plugin.dataOf(online).getFlags()) {
                    entries.add(new String[]{
                            shortFormat.format(new Date(entry.getTime())),
                            entry.getCheck(),
                            String.valueOf(entry.getViolations()),
                            entry.getDetail()});
                }
            } else {
                OfflinePlayer offline = Bukkit.getOfflinePlayer(args[1]);
                name = offline.getName() != null ? offline.getName() : args[1];
                entries.addAll(readLogFile(name));
            }
        } else if (sender instanceof Player) {
            Player player = (Player) sender;
            name = player.getName();
            for (FlagEntry entry : plugin.dataOf(player).getFlags()) {
                entries.add(new String[]{
                        shortFormat.format(new Date(entry.getTime())),
                        entry.getCheck(),
                        String.valueOf(entry.getViolations()),
                        entry.getDetail()});
            }
        } else {
            msg(sender, "&cUsage: /dread logs <player>");
            return true;
        }

        msg(sender, "&cLogs &8- &f" + name + " &7(" + entries.size() + " recent)");
        if (entries.isEmpty()) {
            msg(sender, "&7No flags recorded.");
            return true;
        }
        int start = Math.max(0, entries.size() - 10);
        for (int i = start; i < entries.size(); i++) {
            String[] entry = entries.get(i);
            sender.sendMessage(color("&8 - &7" + entry[0] + " &c" + entry[1]
                    + " &8(VL " + entry[2] + ") &7" + entry[3]));
        }
        return true;
    }

    private List<String[]> readLogFile(String name) {
        List<String[]> result = new ArrayList<>();
        File file = new File(plugin.getDataFolder(), "logs/flags.log");
        if (!file.isFile()) {
            return result;
        }
        try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String[] parts = line.split(" \\| ", 5);
                if (parts.length == 5 && parts[1].equalsIgnoreCase(name)) {
                    String time = parts[0].length() >= 16 ? parts[0].substring(5, 16) : parts[0];
                    String vl = parts[3].replace("VL ", "");
                    result.add(new String[]{time, parts[2], vl, parts[4]});
                }
            }
        } catch (IOException ignored) {
            // Return what was read so far.
        }
        return result;
    }

    private boolean vpn(CommandSender sender, String[] args) {
        if (!has(sender, "dreadac.vpn")) {
            return true;
        }
        Player target = target(sender, args);
        if (target == null) {
            msg(sender, args.length > 1
                    ? "&cPlayer &f" + args[1] + "&c is not online."
                    : "&cUsage: /dread vpn [player]");
            return true;
        }
        VpnService.Result cached = plugin.getVpnService().getCached(target.getUniqueId());
        if (cached != null) {
            sendVpn(sender, target, cached);
            return true;
        }
        msg(sender, "&7Checking &f" + target.getName() + "&7...");
        plugin.getVpnService().checkAsync(target, result -> sendVpn(sender, target, result));
        return true;
    }

    private void sendVpn(CommandSender sender, Player target, VpnService.Result result) {
        msg(sender, "&cVPN Check &8- &f" + target.getName());
        if (result.isError()) {
            msg(sender, "&7Status: &c" + result.getError());
            return;
        }
        msg(sender, "&7Status: " + (result.isProxy() ? "&cVPN / Proxy detected" : "&aClean"));
        msg(sender, "&7Type: &f" + result.getType());
        msg(sender, "&7Country: &f" + result.getCountry());
    }

    private String describeVpn(VpnService.Result result) {
        if (result == null) {
            return "Not checked yet";
        }
        if (result.isError()) {
            return "Unavailable (" + result.getError() + ")";
        }
        return result.isProxy()
                ? "VPN / Proxy (" + result.getType() + ", " + result.getCountry() + ")"
                : "Clean (" + result.getType() + ", " + result.getCountry() + ")";
    }

    private boolean reload(CommandSender sender) {
        if (!has(sender, "dreadac.reload")) {
            return true;
        }
        plugin.reloadConfig();
        com.dreadac.checks.Checks.syncConfig(plugin);
        plugin.getVpnService().clearCache();
        msg(sender, "&aConfiguration reloaded.");
        return true;
    }

    private boolean gui(CommandSender sender) {
        if (!has(sender, "dreadac.gui")) {
            return true;
        }
        if (!(sender instanceof Player)) {
            msg(sender, "Only players can open the config GUI.");
            return true;
        }
        ConfigGui.open((Player) sender);
        return true;
    }

    /** Shows the plugin version, the server version and checks every Minecraft version in the list. */
    private boolean version(CommandSender sender, String[] args) {
        if (!has(sender, "dreadac.version")) {
            return true;
        }
        if (args.length > 1) {
            String arg = args[1].toLowerCase(Locale.ROOT);
            if (arg.equals("list") || arg.equals("all")) {
                sendVersionList(sender);
                return true;
            }
            ServerVersion.Entry group = ServerVersion.findGroup(args[1]);
            if (group == null) {
                msg(sender, "&cMinecraft &f" + args[1] + "&c is not supported. &7Supported: &f"
                        + ServerVersion.MIN_SUPPORTED + " &7to &f" + ServerVersion.MAX_SUPPORTED);
            } else {
                msg(sender, "&aMinecraft &f" + args[1] + " &ais supported. &7Group &f" + group.getName()
                        + " &8(protocol " + group.getProtocol() + "&8)");
            }
            return true;
        }

        int checked = ServerVersion.VERSIONS.size();
        int supported = 0;
        for (ServerVersion.Entry entry : ServerVersion.VERSIONS) {
            if (ServerVersion.isSupportedVersion(entry.getName())) {
                supported++;
            }
        }
        ServerVersion.Entry running = ServerVersion.findGroup(ServerVersion.minecraftVersion());
        String status = ServerVersion.describeServerStatus();
        String statusColor = status.equals("Supported") ? "&a" : status.startsWith("Newer") ? "&e" : "&c";

        msg(sender, "&cDreadAC &fv" + plugin.getDescription().getVersion()
                + " &8- &7running on &f" + Bukkit.getName() + " &7" + Bukkit.getBukkitVersion());
        msg(sender, "&7Server Minecraft: &f" + ServerVersion.minecraftVersion()
                + " &8- " + statusColor + status);
        if (running != null) {
            msg(sender, "&7Version group: &f" + running.getName() + " &7(protocol &f"
                    + running.getProtocol() + "&7)");
        }
        msg(sender, "&7Plugin build: &fJava 8 bytecode &7for Minecraft &f"
                + ServerVersion.MIN_SUPPORTED + " &7to &f" + ServerVersion.MAX_SUPPORTED);
        msg(sender, "&7Version check: &f" + checked + " &7versions checked, &a" + supported
                + " &7supported, &c" + (checked - supported) + " &7missing.");
        sendVersionLine(sender);
        msg(sender, "&7Use &f/dread version list &7for every version, or &f/dread version <version>&7.");
        return true;
    }

    private void sendVersionLine(CommandSender sender) {
        StringBuilder line = new StringBuilder();
        for (ServerVersion.Entry entry : ServerVersion.VERSIONS) {
            String next = entry.getName();
            if (line.length() > 0 && line.length() + next.length() + 2 > 62) {
                sender.sendMessage(color("&8 - &7" + line));
                line.setLength(0);
            }
            if (line.length() > 0) {
                line.append(", ");
            }
            line.append(next);
        }
        if (line.length() > 0) {
            sender.sendMessage(color("&8 - &7" + line));
        }
    }

    private void sendVersionList(CommandSender sender) {
        msg(sender, "&cMinecraft versions &8(&f" + ServerVersion.VERSIONS.size()
                + "&8, &f" + ServerVersion.MIN_SUPPORTED + " &7to &f" + ServerVersion.MAX_SUPPORTED + "&8)");
        String current = ServerVersion.minecraftVersion();
        for (ServerVersion.Entry entry : ServerVersion.VERSIONS) {
            boolean active = entry.matches(current);
            sender.sendMessage(color(" &8- " + (active ? "&a" : "&7") + entry.getName()
                    + " &8(protocol " + entry.getProtocol() + ")"
                    + (active ? " &a<-- this server" : "")));
        }
        msg(sender, "&7Checked &f" + ServerVersion.VERSIONS.size() + " &7versions. &7Running: &f" + current);
    }

    private void sendHelp(CommandSender sender, String label) {
        msg(sender, "&cDreadAC &fv" + plugin.getDescription().getVersion() + " &8- &7commands");
        sender.sendMessage(color(" &f/" + label + " alerts &8- &7Alerts admins of flags. &8(dreadac.alerts)"));
        sender.sendMessage(color(" &f/" + label + " profile [player] &8- &7Shows a player's client version, launcher and more. &8(dreadac.profile)"));
        sender.sendMessage(color(" &f/" + label + " logs [player] &8- &7Shows recent flags and detections for a player. &8(dreadac.logs)"));
        sender.sendMessage(color(" &f/" + label + " vpn [player] &8- &7Checks a player's VPN or proxy status. &8(dreadac.vpn)"));
        sender.sendMessage(color(" &f/" + label + " reload &8- &7Reloads the DreadAC configuration. &8(dreadac.reload)"));
        sender.sendMessage(color(" &f/" + label + " help &8- &7Lists every DreadAC command. &8(dreadac.help)"));
        sender.sendMessage(color(" &f/" + label + " version [list|version] &8- &7Shows the plugin version and checks every Minecraft version. &8(dreadac.version)"));
        sender.sendMessage(color(" &f/" + label + " gui &8- &7Displays Config GUI. &8(dreadac.gui)"));
    }

    private Player target(CommandSender sender, String[] args) {
        if (args.length > 1) {
            return Bukkit.getPlayerExact(args[1]);
        }
        return sender instanceof Player ? (Player) sender : null;
    }

    private boolean has(CommandSender sender, String permission) {
        if (sender.hasPermission(permission)) {
            return true;
        }
        msg(sender, "&cYou do not have permission to use this command. &7(" + permission + ")");
        return false;
    }

    private void msg(CommandSender sender, String text) {
        sender.sendMessage(color(PREFIX + text));
    }

    private static String color(String text) {
        return ChatColor.translateAlternateColorCodes('&', text);
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            for (String sub : SUBCOMMANDS) {
                if (sub.startsWith(prefix) && sender.hasPermission("dreadac." + sub)) {
                    out.add(sub);
                }
            }
        } else if (args.length == 2 && args[0].equalsIgnoreCase("version")) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            for (String option : new String[]{"list", "all"}) {
                if (option.startsWith(prefix)) {
                    out.add(option);
                }
            }
        } else if (args.length == 2
                && (args[0].equalsIgnoreCase("profile")
                || args[0].equalsIgnoreCase("logs")
                || args[0].equalsIgnoreCase("vpn"))) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            for (Player online : Bukkit.getOnlinePlayers()) {
                if (online.getName().toLowerCase(Locale.ROOT).startsWith(prefix)) {
                    out.add(online.getName());
                }
            }
        }
        return out;
    }
}
