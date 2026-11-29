package com.bandybus.topolib.core;

import com.bandybus.topolib.api.DataView;

/**
 * 持久化 SPI。
 *
 * <p>引擎不关心数据最终存成 NBT 还是 JSON，只要求"按名字整块读、整块写"。
 * 生产实现包一层 Minecraft 的 {@code SavedData}；测试实现是一个内存 Map。</p>
 *
 * <p>名字由引擎提供，实现必须原样使用，不要自己加前缀——前缀由引擎负责，
 * 否则测试实现和生产实现会存到不同的键上。</p>
 */
public interface DataStore {

    /** 读取；不存在返回 {@code null}。 */
    DataView load(String name);

    /** 写入。实现必须复制传入数据，调用方之后仍会继续使用它。 */
    void save(String name, DataView data);

    /**
     * 标记有未保存的改动。
     *
     * <p>刻意不叫 {@code markDirty}：1.12.2 的 {@code WorldSavedData.markDirty()}
     * 会被 reobf 重命名为 SRG 方法，而 {@link DataStore} 是 core 接口、不会被
     * reobf；同名会造成运行时 {@code AbstractMethodError}。适配器在
     * {@code markChanged()} 内调用底层 {@code markDirty()}。</p>
     */
    void markChanged();
}
