package com.dreadac.compat;

/** Small bounding box that works on every Bukkit version (Bukkit's BoundingBox is 1.13+). */
public final class Box {

    private final double minX;
    private final double minY;
    private final double minZ;
    private final double maxX;
    private final double maxY;
    private final double maxZ;

    public Box(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
        this.minX = minX;
        this.minY = minY;
        this.minZ = minZ;
        this.maxX = maxX;
        this.maxY = maxY;
        this.maxZ = maxZ;
    }

    public double getMinX() {
        return minX;
    }

    public double getMinY() {
        return minY;
    }

    public double getMinZ() {
        return minZ;
    }

    public double getMaxX() {
        return maxX;
    }

    public double getMaxY() {
        return maxY;
    }

    public double getMaxZ() {
        return maxZ;
    }

    public Box clone() {
        return new Box(minX, minY, minZ, maxX, maxY, maxZ);
    }

    public Box expand(double x, double y, double z) {
        return new Box(minX - x, minY - y, minZ - z, maxX + x, maxY + y, maxZ + z);
    }

    public double getVolume() {
        return Math.max(0.0, maxX - minX) * Math.max(0.0, maxY - minY) * Math.max(0.0, maxZ - minZ);
    }

    public boolean overlaps(Box other) {
        return other != null
                && minX < other.maxX && maxX > other.minX
                && minY < other.maxY && maxY > other.minY
                && minZ < other.maxZ && maxZ > other.minZ;
    }
}
