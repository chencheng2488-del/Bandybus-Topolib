package com.bandybus.topolib.mc.storage;

import com.bandybus.topolib.api.DataView;
import com.bandybus.topolib.core.DataStore;
import com.bandybus.topolib.mc.convert.NbtDataView;
import com.mojang.serialization.Codec;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.storage.LevelResource;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/**
 * 把库的数据塞进一个 {@link SavedData}。
 *
 * <p>1.21.8 起 SavedData 改为 Codec + SavedDataType，存档不再由
 * {@code save/load} 方法直接读写；这里用 {@link CompoundTag#CODEC} 包装旧的
 * {@code payload} 结构，对外仍然是同一个 DataStore 契约。</p>
 */
public final class TopolibSavedData extends SavedData {

    private static final String KEY_PAYLOAD = "payload";
    private static final Map<String, SavedDataType<TopolibSavedData>> TYPES = new HashMap<>();

    public static final Codec<TopolibSavedData> CODEC = CompoundTag.CODEC.xmap(
            tag -> {
                TopolibSavedData data = new TopolibSavedData();
                data.payload = tag.getCompoundOrEmpty(KEY_PAYLOAD);
                return data;
            },
            data -> {
                CompoundTag tag = new CompoundTag();
                tag.put(KEY_PAYLOAD, data.payload.copy());
                return tag;
            });

    private CompoundTag payload = new CompoundTag();

    public TopolibSavedData() {
    }

    /** 当前负载；调用方拿到的是引用，修改后必须调用 {@code setDirty()}。 */
    public CompoundTag payload() {
        return payload;
    }

    /** 替换负载并标记脏；不标记脏的话数据永远不会落盘。 */
    public void payload(CompoundTag replacement) {
        if (replacement == null) {
            throw new NullPointerException("replacement 不能为 null");
        }
        this.payload = replacement;
        setDirty();
    }

    private static SavedDataType<TopolibSavedData> type(String name) {
        return TYPES.computeIfAbsent(name,
                value -> new SavedDataType<TopolibSavedData>(net.minecraft.resources.Identifier.parse(value), TopolibSavedData::new, CODEC));
    }

    /**
     * 取得绑定到该名字的存储实现。
     *
     * @param anyLevel 任意维度的世界；内部会换成主世界的数据存储
     * @param name     数据名，必须带调用方的 modid 前缀
     */
    public static SavedDataStore storeFor(ServerLevel anyLevel, String name) {
        if (anyLevel == null) {
            throw new NullPointerException("level 不能为 null");
        }
        if (name == null) {
            throw new NullPointerException("name 不能为 null");
        }
        ServerLevel overworld = anyLevel.getServer().overworld();
        Path file = overworld.getServer().getWorldPath(LevelResource.ROOT)
                .resolve("data").resolve(name + ".dat");
        if (Files.exists(file)) {
            try (InputStream in = Files.newInputStream(file)) {
                // 先只读校验 NBT 根；损坏文件不交给 SavedData，避免下一次保存覆盖原文件。
                net.minecraft.nbt.NbtIo.readCompressed(in,
                        net.minecraft.nbt.NbtAccounter.unlimitedHeap());
            } catch (Exception exception) {
                org.apache.logging.log4j.LogManager.getLogger().error(
                        "检测到损坏的拓扑存档，已禁止读写以保护原文件：" + file, exception);
                return new SavedDataStore(null, name, exception);
            }
        }
        TopolibSavedData data = overworld.getDataStorage().computeIfAbsent(type(name));
        return new SavedDataStore(data, name);
    }

    /** 绑定到某个 {@link TopolibSavedData} 的 {@link DataStore} 视图。 */
    public static final class SavedDataStore implements DataStore {

        private final TopolibSavedData data;
        private final String name;
        private final Throwable corrupt;

        SavedDataStore(TopolibSavedData data, String name) {
            this(data, name, null);
        }

        SavedDataStore(TopolibSavedData data, String name, Throwable corrupt) {
            this.data = data;
            this.name = name;
            this.corrupt = corrupt;
        }

        private void requireUsable() {
            if (corrupt != null) {
                throw new IllegalStateException(
                        "拓扑存档已损坏，拒绝读写以保护原文件：" + name, corrupt);
            }
        }

        @Override
        public DataView load(String requested) {
            requireSameName(requested);
            requireUsable();
            return new NbtDataView(data.payload().copy());
        }

        @Override
        public void save(String requested, DataView view) {
            requireSameName(requested);
            requireUsable();
            if (!(view instanceof NbtDataView)) {
                throw new IllegalArgumentException("只接受 NbtDataView，实际是 "
                        + view.getClass().getName());
            }
            data.payload(((NbtDataView) view).tag().copy());
        }

        @Override
        public void markChanged() {
            requireUsable();
            data.setDirty();
        }

        private void requireSameName(String requested) {
            if (!name.equals(requested)) {
                throw new IllegalArgumentException("这个存储绑定在 " + name
                        + " 上，不能用于 " + requested);
            }
        }
    }
}
