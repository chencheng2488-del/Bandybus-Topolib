package com.bandybus.topolib.graph;

/**
 * 一条边的句柄。
 *
 * <p>本类型是<b>读取用的值</b>：它记录边在图内的编号与两端节点。把句柄交给
 * {@link MutableGraph#removeEdge(Edge)} 时，实现会同时校验编号与两端节点，
 * 因此一个过期的句柄不会误删别的边。</p>
 *
 * <p>{@code id} 只在产生它的那张图内唯一，不同图之间的 {@code id} 没有可比性。</p>
 *
 * @param <N> 节点键类型
 */
public final class Edge<N> {

    /** 图内编号。 */
    public final int id;

    /** 起点。 */
    public final N from;

    /** 终点。 */
    public final N to;

    /** 边属性。 */
    public final EdgeAttrs attrs;

    public Edge(int id, N from, N to, EdgeAttrs attrs) {
        this.id = id;
        this.from = from;
        this.to = to;
        this.attrs = attrs;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof Edge)) {
            return false;
        }
        Edge<?> that = (Edge<?>) other;
        return id == that.id && from.equals(that.from) && to.equals(that.to);
    }

    @Override
    public int hashCode() {
        int result = 17;
        result = 31 * result + id;
        result = 31 * result + from.hashCode();
        result = 31 * result + to.hashCode();
        return result;
    }

    @Override
    public String toString() {
        return "Edge{#" + id + ", " + from + " -> " + to + ", " + attrs + '}';
    }
}
