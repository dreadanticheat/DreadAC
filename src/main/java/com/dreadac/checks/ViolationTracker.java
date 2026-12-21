package com.dreadac.checks;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Counts violations per player and resets the count after a quiet period. */
final class ViolationTracker {

    private static final class State {
        int violations;
        long lastFlag;
    }

    private final Map<UUID, State> states = new ConcurrentHashMap<>();

    int next(UUID uuid, long resetMillis) {
        State state = states.computeIfAbsent(uuid, id -> new State());
        long now = System.currentTimeMillis();
        if (now - state.lastFlag > resetMillis) {
            state.violations = 0;
        }
        state.violations++;
        state.lastFlag = now;
        return state.violations;
    }

    void reset(UUID uuid) {
        states.remove(uuid);
    }

    void clear() {
        states.clear();
    }
}
