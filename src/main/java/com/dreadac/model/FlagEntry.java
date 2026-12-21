package com.dreadac.model;

/** One recorded violation for a player. */
public final class FlagEntry {

    private final String check;
    private final int violations;
    private final String detail;
    private final long time;

    public FlagEntry(String check, int violations, String detail, long time) {
        this.check = check;
        this.violations = violations;
        this.detail = detail;
        this.time = time;
    }

    public String getCheck() {
        return check;
    }

    public int getViolations() {
        return violations;
    }

    public String getDetail() {
        return detail;
    }

    public long getTime() {
        return time;
    }
}
