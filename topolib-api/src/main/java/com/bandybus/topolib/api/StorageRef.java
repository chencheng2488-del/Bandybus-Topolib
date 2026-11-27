package com.bandybus.topolib.api;

/**
 * 规则上下文里的一个"邻居容器"：位置 + 资源适配器。
 *
 * <p>为什么两个都要给：只给 {@link ResourceStorage} 的话，规则报不出"我搬的是哪个方块"，
 * 出问题时无法在诊断里指向具体端点；只给位置的话，规则拿不到读写能力。</p>
 */
public final class StorageRef {

    private final NodePos pos;
    private final ResourceStorage storage;

    public StorageRef(NodePos pos, ResourceStorage storage) {
        if (pos == null) {
            throw new NullPointerException("pos 不能为 null");
        }
        if (storage == null) {
            throw new NullPointerException("storage 不能为 null");
        }
        this.pos = pos;
        this.storage = storage;
    }

    public NodePos pos() {
        return pos;
    }

    public ResourceStorage storage() {
        return storage;
    }

    @Override
    public String toString() {
        return "StorageRef{" + pos + '}';
    }
}
