package com.dreadac.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Runtime data kept for one player while the server is running. */
public final class PlayerData {

    private final UUID uuid;
    private String name;
    private String brand = "unknown";
    private String launcher = "Unknown";
    private String clientVersion = "Unknown";
    private String ip = "-";
    private long lastSeen;
    private boolean alerts = true;
    private final List<FlagEntry> flags = new ArrayList<>();
    /** Violation level per check id: [level, last flag in seconds]. */
    private final Map<String, long[]> violationLevels = new ConcurrentHashMap<>();

    public PlayerData(UUID uuid, String name) {
        this.uuid = uuid;
        this.name = name;
        this.lastSeen = System.currentTimeMillis();
    }

    public UUID getUuid() {
        return uuid;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getBrand() {
        return brand;
    }

    public void setBrand(String brand) {
        this.brand = brand;
    }

    public String getLauncher() {
        return launcher;
    }

    public void setLauncher(String launcher) {
        this.launcher = launcher;
    }

    public String getClientVersion() {
        return clientVersion;
    }

    public void setClientVersion(String clientVersion) {
        this.clientVersion = clientVersion;
    }

    public String getIp() {
        return ip;
    }

    public void setIp(String ip) {
        this.ip = ip;
    }

    public long getLastSeen() {
        return lastSeen;
    }

    public void setLastSeen(long lastSeen) {
        this.lastSeen = lastSeen;
    }

    public boolean isAlerts() {
        return alerts;
    }

    public void setAlerts(boolean alerts) {
        this.alerts = alerts;
    }

    public List<FlagEntry> getFlags() {
        return Collections.unmodifiableList(flags);
    }

    /** Raises the violation level for a check and returns the new level. */
    public int raiseViolation(String check, long resetMillis) {
        long[] state = violationLevels.computeIfAbsent(check.toLowerCase(Locale.ROOT), key -> new long[2]);
        long nowSeconds = System.currentTimeMillis() / 1000L;
        if (nowSeconds - state[1] > resetMillis / 1000L) {
            state[0] = 0;
        }
        state[0]++;
        state[1] = nowSeconds;
        return (int) state[0];
    }

    public void addFlag(FlagEntry entry, int limit) {
        flags.add(entry);
        while (flags.size() > Math.max(1, limit)) {
            flags.remove(0);
        }
    }
}
