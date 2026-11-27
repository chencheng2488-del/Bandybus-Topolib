package com.bandybus.topolib.api;

/**
 * 一条"我允许和哪种类型建立什么方向的边"的声明。
 *
 * <p>方向以声明者自身为参照：{@link Direction#INBOUND} 表示"对方 → 我"，
 * {@link Direction#OUTBOUND} 表示"我 → 对方"，{@link Direction#BOTH} 表示双向。
 * 两个节点的声明会取并集，由 {@link DeclarativeConnectPolicy} 推导出实际的边。</p>
 *
 * <p>这套声明足以等价复现现有实现里那张写死的 3×3 方向表，但它不限制节点类型的数量。</p>
 */
public final class LinkRule {

    public enum Direction {
        /** 对方指向我。 */
        INBOUND,
        /** 我指向对方。 */
        OUTBOUND,
        /** 双向。 */
        BOTH
    }

    private final TypeId otherType;
    private final Direction direction;

    private LinkRule(TypeId otherType, Direction direction) {
        this.otherType = otherType;
        this.direction = direction;
    }

    public static LinkRule inbound(TypeId otherType) {
        return new LinkRule(otherType, Direction.INBOUND);
    }

    public static LinkRule outbound(TypeId otherType) {
        return new LinkRule(otherType, Direction.OUTBOUND);
    }

    public static LinkRule both(TypeId otherType) {
        return new LinkRule(otherType, Direction.BOTH);
    }

    public TypeId otherType() {
        return otherType;
    }

    public Direction direction() {
        return direction;
    }

    /** 本条声明是否允许"对方 → 我"。 */
    public boolean allowsInbound() {
        return direction == Direction.INBOUND || direction == Direction.BOTH;
    }

    /** 本条声明是否允许"我 → 对方"。 */
    public boolean allowsOutbound() {
        return direction == Direction.OUTBOUND || direction == Direction.BOTH;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof LinkRule)) {
            return false;
        }
        LinkRule that = (LinkRule) other;
        return otherType.equals(that.otherType) && direction == that.direction;
    }

    @Override
    public int hashCode() {
        return 31 * otherType.hashCode() + direction.hashCode();
    }

    @Override
    public String toString() {
        return direction + "(" + otherType + ')';
    }
}
