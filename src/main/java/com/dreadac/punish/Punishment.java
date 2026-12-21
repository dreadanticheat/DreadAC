package com.dreadac.punish;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** One punishment rule for a check: when the violation level reaches a limit, run an action. */
public final class Punishment {

    private final int violations;
    private final String action;
    private final String duration;
    private final String reason;

    public Punishment(int violations, String action, String duration, String reason) {
        this.violations = Math.max(1, violations);
        this.action = action == null ? "kick" : action.toLowerCase(Locale.ROOT);
        this.duration = duration == null ? "" : duration;
        this.reason = reason == null ? "" : reason;
    }

    public int getViolations() {
        return violations;
    }

    /** "kick" or "ban". */
    public String getAction() {
        return action;
    }

    /** Duration text such as "30d". Empty or "perm" means permanent. */
    public String getDuration() {
        return duration;
    }

    public String getReason() {
        return reason;
    }

    public Map<String, Object> toMap() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("violations", violations);
        map.put("action", action);
        map.put("duration", duration);
        map.put("reason", reason);
        return map;
    }

    public static Punishment fromMap(Map<?, ?> map) {
        if (map == null) {
            return null;
        }
        Object vl = map.get("violations");
        int violations = vl instanceof Number ? ((Number) vl).intValue() : 0;
        Object action = map.get("action");
        if (violations < 1 || action == null) {
            return null;
        }
        Object duration = map.get("duration");
        Object reason = map.get("reason");
        return new Punishment(violations, String.valueOf(action),
                duration == null ? "" : String.valueOf(duration),
                reason == null ? "" : String.valueOf(reason));
    }
}
