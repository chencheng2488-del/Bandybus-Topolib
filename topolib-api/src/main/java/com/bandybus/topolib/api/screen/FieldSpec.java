package com.bandybus.topolib.api.screen;

import com.bandybus.topolib.api.LocalizedText;

/**
 * 界面上的一个可编辑字段。
 *
 * <p>这是"数据描述"，不是控件：它告诉通用界面"有这么一个设置项、它叫什么、取值范围多少"，
 * 具体长什么样由客户端决定。节点类型不需要认识任何 GUI 类，核心层也就不用背 Minecraft 依赖。</p>
 *
 * <p>{@link #key()} 必须和 {@link com.bandybus.topolib.api.NodeSettings} 里的字段对应，
 * 服务端按 key 写回设置。</p>
 */
public final class FieldSpec {

    /** 字段种类。新增种类时要同步更新服务端的写回逻辑。 */
    public enum Kind {
        /** 开关。 */
        TOGGLE,
        /** 整数输入，受 {@link #min()} / {@link #max()} 约束。 */
        INTEGER
    }

    private final Kind kind;
    private final String key;
    private final LocalizedText label;
    private final int min;
    private final int max;

    private FieldSpec(Kind kind, String key, LocalizedText label, int min, int max) {
        if (kind == null) {
            throw new NullPointerException("kind 不能为 null");
        }
        if (key == null) {
            throw new NullPointerException("key 不能为 null");
        }
        if (key.isEmpty()) {
            throw new IllegalArgumentException("key 不能为空");
        }
        if (label == null) {
            throw new NullPointerException("label 不能为 null");
        }
        if (kind == Kind.INTEGER && min > max) {
            throw new IllegalArgumentException("min 不能大于 max：" + min + " > " + max);
        }
        this.kind = kind;
        this.key = key;
        this.label = label;
        this.min = min;
        this.max = max;
    }

    public static FieldSpec toggle(String key, LocalizedText label) {
        return new FieldSpec(Kind.TOGGLE, key, label, 0, 1);
    }

    public static FieldSpec integer(String key, LocalizedText label, int min, int max) {
        return new FieldSpec(Kind.INTEGER, key, label, min, max);
    }

    public Kind kind() {
        return kind;
    }

    public String key() {
        return key;
    }

    public LocalizedText label() {
        return label;
    }

    public int min() {
        return min;
    }

    public int max() {
        return max;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof FieldSpec)) {
            return false;
        }
        FieldSpec that = (FieldSpec) other;
        return kind == that.kind && min == that.min && max == that.max
                && key.equals(that.key) && label.equals(that.label);
    }

    @Override
    public int hashCode() {
        int result = kind.hashCode();
        result = 31 * result + key.hashCode();
        result = 31 * result + label.hashCode();
        result = 31 * result + min;
        result = 31 * result + max;
        return result;
    }

    @Override
    public String toString() {
        return "FieldSpec{" + kind + " " + key + "}";
    }
}
