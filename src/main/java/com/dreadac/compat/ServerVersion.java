package com.dreadac.compat;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Detects the running server version and knows every Minecraft Java release
 * from 1.8 up to 26.4.1. All methods are safe on every server version.
 */
public final class ServerVersion {

    public static final String MIN_SUPPORTED = "1.8.x";
    public static final String MAX_SUPPORTED = "26.4.1";

    private static final Pattern MC_TAG = Pattern.compile("\\(MC:\\s*([0-9]+(?:\\.[0-9]+)*)");
    private static final Pattern NUMBER = Pattern.compile("([0-9]+)\\.([0-9]+)(?:\\.([0-9]+))?");

    /** One entry of the full Minecraft version list. */
    public static final class Entry {
        private final int protocol;
        private final String name;
        private final String since;
        private final String until;

        Entry(int protocol, String name, String since, String until) {
            this.protocol = protocol;
            this.name = name;
            this.since = since;
            this.until = until;
        }

        public int getProtocol() {
            return protocol;
        }

        public String getName() {
            return name;
        }

        /** True when the given version text (like 1.12.2 or 26.3) is inside this group. */
        public boolean matches(String version) {
            int[] v = parse(version);
            if (v == null) {
                return false;
            }
            int[] a = parse(since);
            int[] b = parse(until);
            if (a == null || b == null) {
                return false;
            }
            return compare(v, a) >= 0 && compare(v, b) <= 0;
        }
    }

    /** Every Minecraft Java release from 1.8.x to 26.4.1, oldest first. */
    public static final List<Entry> VERSIONS;

    static {
        List<Entry> list = new ArrayList<Entry>();
        list.add(new Entry(47, "1.8.x", "1.8", "1.8.9"));
        list.add(new Entry(107, "1.9", "1.9", "1.9"));
        list.add(new Entry(108, "1.9.1", "1.9.1", "1.9.1"));
        list.add(new Entry(109, "1.9.2", "1.9.2", "1.9.2"));
        list.add(new Entry(110, "1.9.3/1.9.4", "1.9.3", "1.9.4"));
        list.add(new Entry(210, "1.10.x", "1.10", "1.10.2"));
        list.add(new Entry(315, "1.11", "1.11", "1.11"));
        list.add(new Entry(316, "1.11.1/1.11.2", "1.11.1", "1.11.2"));
        list.add(new Entry(335, "1.12", "1.12", "1.12"));
        list.add(new Entry(338, "1.12.1", "1.12.1", "1.12.1"));
        list.add(new Entry(340, "1.12.2", "1.12.2", "1.12.2"));
        list.add(new Entry(393, "1.13", "1.13", "1.13"));
        list.add(new Entry(401, "1.13.1", "1.13.1", "1.13.1"));
        list.add(new Entry(404, "1.13.2", "1.13.2", "1.13.2"));
        list.add(new Entry(477, "1.14", "1.14", "1.14"));
        list.add(new Entry(480, "1.14.1", "1.14.1", "1.14.1"));
        list.add(new Entry(485, "1.14.2", "1.14.2", "1.14.2"));
        list.add(new Entry(490, "1.14.3", "1.14.3", "1.14.3"));
        list.add(new Entry(498, "1.14.4", "1.14.4", "1.14.4"));
        list.add(new Entry(573, "1.15", "1.15", "1.15"));
        list.add(new Entry(575, "1.15.1", "1.15.1", "1.15.1"));
        list.add(new Entry(578, "1.15.2", "1.15.2", "1.15.2"));
        list.add(new Entry(735, "1.16", "1.16", "1.16"));
        list.add(new Entry(736, "1.16.1", "1.16.1", "1.16.1"));
        list.add(new Entry(751, "1.16.2", "1.16.2", "1.16.2"));
        list.add(new Entry(753, "1.16.3", "1.16.3", "1.16.3"));
        list.add(new Entry(754, "1.16.4/1.16.5", "1.16.4", "1.16.5"));
        list.add(new Entry(755, "1.17", "1.17", "1.17"));
        list.add(new Entry(756, "1.17.1", "1.17.1", "1.17.1"));
        list.add(new Entry(757, "1.18/1.18.1", "1.18", "1.18.1"));
        list.add(new Entry(758, "1.18.2", "1.18.2", "1.18.2"));
        list.add(new Entry(759, "1.19", "1.19", "1.19"));
        list.add(new Entry(760, "1.19.1/1.19.2", "1.19.1", "1.19.2"));
        list.add(new Entry(761, "1.19.3", "1.19.3", "1.19.3"));
        list.add(new Entry(762, "1.19.4", "1.19.4", "1.19.4"));
        list.add(new Entry(763, "1.20/1.20.1", "1.20", "1.20.1"));
        list.add(new Entry(764, "1.20.2", "1.20.2", "1.20.2"));
        list.add(new Entry(765, "1.20.3/1.20.4", "1.20.3", "1.20.4"));
        list.add(new Entry(766, "1.20.5/1.20.6", "1.20.5", "1.20.6"));
        list.add(new Entry(767, "1.21/1.21.1", "1.21", "1.21.1"));
        list.add(new Entry(768, "1.21.2/1.21.3", "1.21.2", "1.21.3"));
        list.add(new Entry(769, "1.21.4", "1.21.4", "1.21.4"));
        list.add(new Entry(770, "1.21.5", "1.21.5", "1.21.5"));
        list.add(new Entry(771, "1.21.6", "1.21.6", "1.21.6"));
        list.add(new Entry(772, "1.21.7/1.21.8", "1.21.7", "1.21.8"));
        list.add(new Entry(773, "1.21.9/1.21.10", "1.21.9", "1.21.10"));
        list.add(new Entry(774, "1.21.11", "1.21.11", "1.21.11"));
        list.add(new Entry(775, "26.1-26.1.2", "26.1", "26.1.2"));
        list.add(new Entry(776, "26.2", "26.2", "26.2"));
        list.add(new Entry(777, "26.3", "26.3", "26.3"));
        list.add(new Entry(778, "26.4", "26.4", "26.4"));
        list.add(new Entry(779, "26.4.1", "26.4.1", "26.4.1"));
        VERSIONS = Collections.unmodifiableList(list);
    }

    private static String detectedVersion = "unknown";
    private static int major;
    private static int minor;
    private static int patch;

    static {
        detect();
    }

    private ServerVersion() {
    }

    private static void detect() {
        String found = null;
        try {
            Method method = org.bukkit.Bukkit.class.getMethod("getMinecraftVersion");
            Object value = method.invoke(null);
            if (value instanceof String) {
                found = (String) value;
            }
        } catch (Throwable ignored) {
            // Method not present on this server version.
        }
        String bukkit = "";
        String server = "";
        try {
            bukkit = org.bukkit.Bukkit.getBukkitVersion();
            server = org.bukkit.Bukkit.getVersion();
        } catch (Throwable ignored) {
            // Bukkit is not available outside a running server.
        }
        if (found == null || found.trim().isEmpty()) {
            found = extract(bukkit);
        }
        if (found == null || found.trim().isEmpty()) {
            found = extract(server);
        }
        String text = clean(found == null ? "unknown" : found);
        int[] parts = parse(text);
        if (parts != null) {
            major = parts[0];
            minor = parts[1];
            patch = parts[2];
        }
        detectedVersion = text;
    }

    private static String clean(String value) {
        String text = value == null ? "" : value.trim();
        Matcher matcher = NUMBER.matcher(text);
        if (matcher.find()) {
            return matcher.group();
        }
        return text.isEmpty() ? "unknown" : text;
    }

    private static String extract(String raw) {
        if (raw == null) {
            return null;
        }
        Matcher matcher = MC_TAG.matcher(raw);
        if (matcher.find()) {
            return matcher.group(1);
        }
        matcher = NUMBER.matcher(raw);
        if (matcher.find()) {
            return matcher.group();
        }
        return null;
    }

    /** The Minecraft version of this server, for example 1.8.8 or 26.3. */
    public static String minecraftVersion() {
        return detectedVersion;
    }

    public static int major() {
        return major;
    }

    public static int minor() {
        return minor;
    }

    public static int patch() {
        return patch;
    }

    public static boolean atLeast(int wantMajor, int wantMinor) {
        return major > wantMajor || (major == wantMajor && minor >= wantMinor);
    }

    public static boolean isBefore(int wantMajor, int wantMinor) {
        return !atLeast(wantMajor, wantMinor);
    }

    public static boolean isLegacy() {
        return major == 1 && minor <= 8;
    }

    /** True when the server version is inside the supported range (1.8 and newer). */
    public static boolean isSupportedServer() {
        return major > 1 || (major == 1 && minor >= 8);
    }

    public static boolean isKnownServerVersion() {
        return findGroup(minecraftVersion()) != null;
    }

    /** Finds the version group that contains the given version text. */
    public static Entry findGroup(String version) {
        for (Entry entry : VERSIONS) {
            if (entry.matches(version)) {
                return entry;
            }
        }
        return null;
    }

    /** True when the text is a Minecraft version this plugin supports (1.8.x to 26.4.1). */
    public static boolean isSupportedVersion(String version) {
        return findGroup(version) != null;
    }

    /** Version name for a client protocol number, or "Unknown". */
    public static String versionFromProtocol(int protocol) {
        for (Entry entry : VERSIONS) {
            if (entry.getProtocol() == protocol) {
                return entry.getName();
            }
        }
        return "Unknown";
    }

    /** Protocol number of a version text, or -1 when it is not in the list. */
    public static int protocolOf(String version) {
        Entry entry = findGroup(version);
        return entry == null ? -1 : entry.getProtocol();
    }

    /** Parses "1.8.8", "26.3" and similar text. Returns null for bad text. */
    public static int[] parse(String version) {
        if (version == null) {
            return null;
        }
        Matcher matcher = NUMBER.matcher(version.trim());
        if (!matcher.find()) {
            return null;
        }
        try {
            int a = Integer.parseInt(matcher.group(1));
            int b = Integer.parseInt(matcher.group(2));
            int c = matcher.group(3) == null ? 0 : Integer.parseInt(matcher.group(3));
            return new int[]{a, b, c};
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private static int compare(int[] a, int[] b) {
        for (int i = 0; i < 3; i++) {
            if (a[i] != b[i]) {
                return a[i] < b[i] ? -1 : 1;
            }
        }
        return 0;
    }

    /** A short text that says if the running server is in the supported range. */
    public static String describeServerStatus() {
        if (!isSupportedServer()) {
            return "Unsupported (older than 1.8)";
        }
        if (isKnownServerVersion()) {
            return "Supported";
        }
        int[] current = parse(minecraftVersion());
        int[] last = parse(MAX_SUPPORTED);
        if (current != null && last != null && compare(current, last) > 0) {
            return "Newer than tested (likely works)";
        }
        return "Not in the version list";
    }

    /** Lowercase helper used in commands. */
    public static String lower(String text) {
        return text == null ? "" : text.toLowerCase(Locale.ROOT);
    }
}
