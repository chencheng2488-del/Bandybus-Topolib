package com.bandybus.topolib.core;

import com.bandybus.topolib.api.NodePos;

/**
 * 一条诊断结果。
 *
 * <p>诊断是引擎的一等输出，不是事后加的调试开关：服务器管理员需要知道
 * "哪一段堵了、哪个端点断了"，而不只是"能不能传"。</p>
 */
public final class Diagnostic {

    public enum Kind {
        /** 位置上有节点登记，但世界侧取不到资源容器。 */
        INVALID_CONTAINER,
        /** 节点没有任何连接。 */
        ORPHAN_NODE,
        /** 同一网络里的容器承载了不同资源。 */
        RESOURCE_MISMATCH,

        /**
         * 同一网络里出现了多个无限源。
         *
         * <p>正常路径下连边时就会被拒绝，所以这条通常意味着数据是读档恢复的、
         * 或者容器在运行期间变成了无限源。结算只会让位置最小的那个参与。</p>
         */
        STRONG_SOURCE_MULTIPLE,

        /**
         * 存在被停用（{@code enabled = false}）的边。
         *
         * <p>这是玩家自己关掉的，不是故障。诊断里单列出来是为了回答"为什么这一段不传"——
         * 不列的话，"被停用"和"根本没连"在界面上看起来完全一样。</p>
         */
        BLOCKED_EDGE
    }

    private final Kind kind;
    private final NodePos pos;
    private final String detail;

    public Diagnostic(Kind kind, NodePos pos, String detail) {
        if (kind == null) {
            throw new NullPointerException("kind 不能为 null");
        }
        if (detail == null) {
            throw new NullPointerException("detail 不能为 null");
        }
        this.kind = kind;
        this.pos = pos;
        this.detail = detail;
    }

    public Kind kind() {
        return kind;
    }

    /** 相关节点；可能为 null（例如整网络级别的问题）。 */
    public NodePos pos() {
        return pos;
    }

    public String detail() {
        return detail;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof Diagnostic)) {
            return false;
        }
        Diagnostic that = (Diagnostic) other;
        return kind == that.kind
                && (pos == null ? that.pos == null : pos.equals(that.pos))
                && detail.equals(that.detail);
    }

    @Override
    public int hashCode() {
        int result = kind.hashCode();
        result = 31 * result + (pos == null ? 0 : pos.hashCode());
        result = 31 * result + detail.hashCode();
        return result;
    }

    @Override
    public String toString() {
        return kind + (pos == null ? "" : "@" + pos) + ": " + detail;
    }
}
