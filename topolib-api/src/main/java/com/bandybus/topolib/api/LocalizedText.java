package com.bandybus.topolib.api;

import java.util.Arrays;

/**
 * 一段可翻译的文本：翻译键 + 参数。
 *
 * <p>刻意不实现 Minecraft {@code Component} 的富文本能力（颜色、点击事件、嵌套样式）。
 * 库只需要"给玩家看一句带参数的话"；要富文本时由消费者在自己的界面层处理。
 * 这个限制防止 {@code LocalizedText} 一路膨胀成 {@code Component} 的克隆。</p>
 *
 * <p>参数只允许 {@link String}、{@link Number}、{@link LocalizedText}，
 * 构造时逐项校验；数组会被复制，之后修改原数组不影响本对象。</p>
 */
public final class LocalizedText {

    private final String key;
    private final Object[] args;
    private final boolean literal;

    private LocalizedText(String key, Object[] args, boolean literal) {
        this.key = key;
        this.args = args;
        this.literal = literal;
    }

    /** 可翻译文本。 */
    public static LocalizedText translatable(String key, Object... args) {
        if (key == null) {
            throw new NullPointerException("key 不能为 null");
        }
        if (key.isEmpty()) {
            throw new IllegalArgumentException("翻译键不能为空");
        }
        return new LocalizedText(key, validateArgs(args), false);
    }

    /** 原样显示的文本（不查翻译表）。 */
    public static LocalizedText literal(String text) {
        if (text == null) {
            throw new NullPointerException("text 不能为 null");
        }
        return new LocalizedText(text, new Object[0], true);
    }

    public String key() {
        return key;
    }

    public boolean isLiteral() {
        return literal;
    }

    public int argumentCount() {
        return args.length;
    }

    public Object argument(int index) {
        if (index < 0 || index >= args.length) {
            throw new IndexOutOfBoundsException("index=" + index + ", args=" + args.length);
        }
        return args[index];
    }

    /** 参数数组的副本。 */
    public Object[] arguments() {
        return Arrays.copyOf(args, args.length);
    }

    private static Object[] validateArgs(Object[] source) {
        if (source == null || source.length == 0) {
            return new Object[0];
        }
        Object[] copy = new Object[source.length];
        for (int i = 0; i < source.length; i++) {
            Object value = source[i];
            if (value == null) {
                throw new NullPointerException("参数 " + i + " 为 null");
            }
            if (!(value instanceof String) && !(value instanceof Number)
                    && !(value instanceof LocalizedText)) {
                throw new IllegalArgumentException("参数 " + i + " 的类型不允许："
                        + value.getClass().getName());
            }
            copy[i] = value;
        }
        return copy;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof LocalizedText)) {
            return false;
        }
        LocalizedText that = (LocalizedText) other;
        return literal == that.literal && key.equals(that.key) && Arrays.equals(args, that.args);
    }

    @Override
    public int hashCode() {
        return 31 * (31 * key.hashCode() + (literal ? 1 : 0)) + Arrays.hashCode(args);
    }

    @Override
    public String toString() {
        if (literal) {
            return key;
        }
        return args.length == 0 ? key : key + Arrays.toString(args);
    }
}
