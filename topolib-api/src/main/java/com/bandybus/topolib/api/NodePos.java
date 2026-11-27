package com.bandybus.topolib.api;

/**
 * 节点在世界中的位置：维度 + 三个整数坐标。
 *
 * <p>这是拓扑节点的身份。用它而不是用 Minecraft 的 {@code (Level, BlockPos)}，
 * 是为了让 api 层完全不依赖 Minecraft——同一份核心代码才能跨越所有 MC 版本。</p>
 *
 * <p>不可变、线程安全。</p>
 */
public final class NodePos implements Comparable<NodePos> {

    private final TypeId dimension;
    private final int x;
    private final int y;
    private final int z;

    public NodePos(TypeId dimension, int x, int y, int z) {
        if (dimension == null) {
            throw new NullPointerException("dimension 不能为 null");
        }
        this.dimension = dimension;
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public TypeId dimension() {
        return dimension;
    }

    public int x() {
        return x;
    }

    public int y() {
        return y;
    }

    public int z() {
        return z;
    }

    /** 同维度下按坐标平移得到新位置。 */
    public NodePos offset(TypeId dimension, int dx, int dy, int dz) {
        return new NodePos(dimension, x + dx, y + dy, z + dz);
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof NodePos)) {
            return false;
        }
        NodePos that = (NodePos) other;
        return x == that.x && y == that.y && z == that.z && dimension.equals(that.dimension);
    }

    @Override
    public int hashCode() {
        int result = dimension.hashCode();
        result = 31 * result + x;
        result = 31 * result + y;
        result = 31 * result + z;
        return result;
    }

    @Override
    public int compareTo(NodePos other) {
        int byDimension = dimension.compareTo(other.dimension);
        if (byDimension != 0) {
            return byDimension;
        }
        if (x != other.x) {
            return Integer.compare(x, other.x);
        }
        if (y != other.y) {
            return Integer.compare(y, other.y);
        }
        return Integer.compare(z, other.z);
    }

    @Override
    public String toString() {
        return dimension + "@" + x + "," + y + "," + z;
    }
}
