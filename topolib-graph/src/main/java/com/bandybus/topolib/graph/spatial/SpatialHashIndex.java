package com.bandybus.topolib.graph.spatial;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 均匀网格空间索引。
 *
 * <p>把空间切成边长为 {@code cellSize} 的立方格，节点登记在它所在的格子里。
 * 范围查询只需遍历覆盖球体外接盒的那几个格子，再逐个做距离过滤。</p>
 *
 * <p><b>为什么用对象作格子的键</b>：设计文档提过"坐标打包成 long"，但 21 bit/轴
 * 只能表示约 ±100 万的格子下标；在小格子尺寸下装不下 Minecraft 的 ±3000 万坐标。
 * 打包必须额外约定坐标范围，越界时要么抛异常（会在游戏里炸）要么静默截断（结果是错的）。
 * 这里改用不可变格子键，任何坐标都正确，代价是每次查询多几次小对象分配。
 * 等基准数据证明它真的是瓶颈，再换成受检的打包方案。</p>
 *
 * <p><b>确定性</b>：查询结果的顺序由"格子遍历顺序 + 格内插入顺序"决定，
 * 不依赖哈希迭代顺序，因此同样的数据得到同样的结果序列。</p>
 *
 * <p><b>线程</b>：非线程安全。</p>
 *
 * @param <N> 节点键类型
 */
public final class SpatialHashIndex<N> {

    private static final class Cell {

        final int x;
        final int y;
        final int z;

        Cell(int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof Cell)) {
                return false;
            }
            Cell that = (Cell) other;
            return x == that.x && y == that.y && z == that.z;
        }

        @Override
        public int hashCode() {
            int result = x;
            result = 31 * result + y;
            result = 31 * result + z;
            return result;
        }

        @Override
        public String toString() {
            return "Cell{" + x + ", " + y + ", " + z + '}';
        }
    }

    private static final class Location {

        final Cell cell;
        final double x;
        final double y;
        final double z;

        Location(Cell cell, double x, double y, double z) {
            this.cell = cell;
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }

    private final double cellSize;
    private final Map<Cell, List<N>> cells = new LinkedHashMap<Cell, List<N>>();
    private final Map<N, Location> locationOf = new LinkedHashMap<N, Location>();

    /**
     * @param cellSize 格子边长，必须为正的有限值
     */
    public SpatialHashIndex(double cellSize) {
        if (!(cellSize > 0.0) || Double.isInfinite(cellSize)) {
            throw new IllegalArgumentException("cellSize 必须是正的有限值：" + cellSize);
        }
        this.cellSize = cellSize;
    }

    public double cellSize() {
        return cellSize;
    }

    /** 索引中的节点数。 */
    public int size() {
        return locationOf.size();
    }

    public boolean contains(N node) {
        return node != null && locationOf.containsKey(node);
    }

    /**
     * 插入或移动一个节点。
     *
     * @return 该节点此前不存在时为 {@code true}；已存在（可能换了位置）时为 {@code false}
     */
    public boolean update(N node, double x, double y, double z) {
        if (node == null) {
            throw new NullPointerException("node 不能为 null");
        }
        requireFinite(x, "x");
        requireFinite(y, "y");
        requireFinite(z, "z");
        Cell target = cellAt(x, y, z);
        Location previous = locationOf.get(node);
        if (previous != null) {
            if (previous.cell.equals(target)) {
                locationOf.put(node, new Location(target, x, y, z));
                return false;
            }
            detach(node, previous);
        }
        List<N> bucket = cells.get(target);
        if (bucket == null) {
            bucket = new ArrayList<N>(4);
            cells.put(target, bucket);
        }
        bucket.add(node);
        locationOf.put(node, new Location(target, x, y, z));
        return previous == null;
    }

    /**
     * 移除节点。
     *
     * @return 该节点此前存在时为 {@code true}
     */
    public boolean remove(N node) {
        if (node == null) {
            return false;
        }
        Location location = locationOf.remove(node);
        if (location == null) {
            return false;
        }
        detach(node, location);
        return true;
    }

    /** 清空索引。 */
    public void clear() {
        cells.clear();
        locationOf.clear();
    }

    /**
     * 查询以 {@code (x, y, z)} 为球心、{@code radius} 为半径的球内节点（含边界）。
     *
     * <p>返回顺序由格子遍历顺序与格内插入顺序决定，对同一状态可复现。</p>
     *
     * @param radius 非负有限值；{@code 0} 时返回恰好落在球心坐标上的节点
     */
    public List<N> query(double x, double y, double z, double radius) {
        requireFinite(x, "x");
        requireFinite(y, "y");
        requireFinite(z, "z");
        if (!(radius >= 0.0) || Double.isInfinite(radius)) {
            throw new IllegalArgumentException("radius 必须是非负的有限值：" + radius);
        }

        List<N> result = new ArrayList<N>();
        double radiusSquared = radius * radius;
        double minXd = (x - radius) / cellSize;
        double maxXd = (x + radius) / cellSize;
        double minYd = (y - radius) / cellSize;
        double maxYd = (y + radius) / cellSize;
        double minZd = (z - radius) / cellSize;
        double maxZd = (z + radius) / cellSize;

        boolean beyondIndexRange = minXd < Integer.MIN_VALUE || maxXd > Integer.MAX_VALUE
                || minYd < Integer.MIN_VALUE || maxYd > Integer.MAX_VALUE
                || minZd < Integer.MIN_VALUE || maxZd > Integer.MAX_VALUE;
        if (!beyondIndexRange) {
            int minX = (int) Math.floor(minXd);
            int maxX = (int) Math.floor(maxXd);
            int minY = (int) Math.floor(minYd);
            int maxY = (int) Math.floor(maxYd);
            int minZ = (int) Math.floor(minZd);
            int maxZ = (int) Math.floor(maxZd);
            long cellCount = (long) (maxX - minX + 1) * (maxY - minY + 1) * (maxZ - minZ + 1);
            // 覆盖的格子数超过已占用格子数时，逐个格子查反而更慢，
            // 直接扫全部已占用格子更省且不会因半径过大而扫天文数字个空格子。
            if (cellCount <= cells.size()) {
                for (int cx = minX; cx <= maxX; cx++) {
                    for (int cy = minY; cy <= maxY; cy++) {
                        for (int cz = minZ; cz <= maxZ; cz++) {
                            collect(cells.get(new Cell(cx, cy, cz)), x, y, z, radiusSquared, result);
                        }
                    }
                }
                return result;
            }
        }
        for (List<N> bucket : cells.values()) {
            collect(bucket, x, y, z, radiusSquared, result);
        }
        return result;
    }

    private void collect(List<N> bucket, double x, double y, double z,
                         double radiusSquared, List<N> result) {
        if (bucket == null) {
            return;
        }
        for (int i = 0; i < bucket.size(); i++) {
            N node = bucket.get(i);
            Location location = locationOf.get(node);
            double dx = location.x - x;
            double dy = location.y - y;
            double dz = location.z - z;
            if (dx * dx + dy * dy + dz * dz <= radiusSquared) {
                result.add(node);
            }
        }
    }

    // ------------------------------------------------------------------ 内部

    private void detach(N node, Location location) {
        List<N> bucket = cells.get(location.cell);
        if (bucket != null) {
            bucket.remove(node);
            if (bucket.isEmpty()) {
                cells.remove(location.cell);
            }
        }
    }

    private Cell cellAt(double x, double y, double z) {
        return new Cell(cellIndex(x), cellIndex(y), cellIndex(z));
    }

    /** 坐标 → 格子下标；超出 int 可表示范围时明确报错，不静默截断。 */
    private int cellIndex(double coordinate) {
        double scaled = Math.floor(coordinate / cellSize);
        if (scaled < Integer.MIN_VALUE || scaled > Integer.MAX_VALUE) {
            throw new IllegalArgumentException(
                    "坐标 " + coordinate + " 在格子尺寸 " + cellSize + " 下超出索引可表示范围");
        }
        return (int) scaled;
    }

    private static void requireFinite(double value, String name) {
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            throw new IllegalArgumentException(name + " 必须是有限值：" + value);
        }
    }
}
