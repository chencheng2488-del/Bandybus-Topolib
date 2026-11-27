package com.bandybus.topolib.api;

import java.util.regex.Pattern;

/**
 * 带命名空间的标识，用来代替 Minecraft 的 {@code ResourceLocation}。
 *
 * <p>格式为 {@code namespace:path}。命名空间与路径都只允许小写字母、数字、下划线与连字符；
 * 路径额外允许点与斜杠。这条规则比 Minecraft 的略严，理由是：这个类型会被持久化，
 * 也会出现在命令里，限制字符集能让"存进去读不出来"这类问题在构造时就暴露。</p>
 *
 * <p>不可变、线程安全。</p>
 */
public final class TypeId implements Comparable<TypeId> {

    private static final Pattern NAMESPACE = Pattern.compile("[a-z0-9_.-]+");
    private static final Pattern PATH = Pattern.compile("[a-z0-9_./-]+");
    private static final int MAX_LENGTH = 256;

    private final String namespace;
    private final String path;

    private TypeId(String namespace, String path) {
        this.namespace = namespace;
        this.path = path;
    }

    /**
     * 构造一个标识。
     *
     * @throws IllegalArgumentException 命名空间或路径为空、过长或含不允许的字符
     */
    public static TypeId of(String namespace, String path) {
        if (namespace == null) {
            throw new NullPointerException("namespace 不能为 null");
        }
        if (path == null) {
            throw new NullPointerException("path 不能为 null");
        }
        if (!NAMESPACE.matcher(namespace).matches()) {
            throw new IllegalArgumentException("非法的命名空间：" + namespace);
        }
        if (!PATH.matcher(path).matches()) {
            throw new IllegalArgumentException("非法的路径：" + path);
        }
        if (namespace.length() + path.length() + 1 > MAX_LENGTH) {
            throw new IllegalArgumentException("标识过长：" + namespace + ':' + path);
        }
        return new TypeId(namespace, path);
    }

    /**
     * 解析 {@code namespace:path}。
     *
     * @throws IllegalArgumentException 缺少冒号或格式非法
     */
    public static TypeId parse(String text) {
        if (text == null) {
            throw new NullPointerException("text 不能为 null");
        }
        int split = text.indexOf(':');
        if (split < 0) {
            throw new IllegalArgumentException("标识缺少命名空间：" + text);
        }
        if (text.indexOf(':', split + 1) >= 0) {
            throw new IllegalArgumentException("标识含有多个冒号：" + text);
        }
        return of(text.substring(0, split), text.substring(split + 1));
    }

    public String namespace() {
        return namespace;
    }

    public String path() {
        return path;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof TypeId)) {
            return false;
        }
        TypeId that = (TypeId) other;
        return namespace.equals(that.namespace) && path.equals(that.path);
    }

    @Override
    public int hashCode() {
        return 31 * namespace.hashCode() + path.hashCode();
    }

    @Override
    public int compareTo(TypeId other) {
        int byNamespace = namespace.compareTo(other.namespace);
        return byNamespace != 0 ? byNamespace : path.compareTo(other.path);
    }

    @Override
    public String toString() {
        return namespace + ':' + path;
    }
}
