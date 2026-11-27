package com.bandybus.topolib.api.screen;

import com.bandybus.topolib.api.LocalizedText;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * 界面上的一个可编辑字段。
 *
 * <p>这是"数据描述"，不是控件：它告诉通用界面"有这么一个设置项、它叫什么、取值范围多少"，
 * 具体长什么样由客户端决定。节点类型不需要认识任何 GUI 类，核心层也就不用背 Minecraft 依赖。</p>
 *
 * <p>三种形态：</p>
 * <ul>
 *   <li>{@link Kind#TOGGLE}：一个开关；</li>
 *   <li>{@link Kind#INTEGER}：一个整数框；</li>
 *   <li>{@link Kind#INTEGER_TRIPLE}：一行三个整数框（X/Y/Z），key 前缀后面自动拼 X、Y、Z。
 *       范围与偏移在真实界面里都是这种三连，所以做成一等公民而不是让每个附属自己摆。</li>
 * </ul>
 */
public final class FieldSpec {

    /** 字段种类。新增种类时要同步更新服务端的写回逻辑。 */
    public enum Kind {
        /** 开关。 */
        TOGGLE,
        /** 整数输入，受 {@link #min()} / {@link #max()} 约束。 */
        INTEGER,
        /** X/Y/Z 三连整数输入，共用一行标签。 */
        INTEGER_TRIPLE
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
        if (kind != Kind.TOGGLE && min > max) {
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

    /**
     * X/Y/Z 三连整数。
     *
     * @param keyPrefix 设置键前缀；实际键是 {@code prefixX} / {@code prefixY} / {@code prefixZ}
     */
    public static FieldSpec integerTriple(String keyPrefix, LocalizedText label, int min, int max) {
        return new FieldSpec(Kind.INTEGER_TRIPLE, keyPrefix, label, min, max);
    }

    public Kind kind() {
        return kind;
    }

    /** 字段主键；三连时是前缀。 */
    public String key() {
        return key;
    }

    /**
     * 该字段实际占用的设置键。
     *
     * <p>服务端按这些键写回，所以它们必须与 {@code NodeSettings} 里的名字完全一致。</p>
     */
    public List<String> keys() {
        if (kind == Kind.INTEGER_TRIPLE) {
            return Collections.unmodifiableList(Arrays.asList(key + "X", key + "Y", key + "Z"));
        }
        return Collections.singletonList(key);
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
