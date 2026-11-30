package com.bandybus.topolib.mc.storage;

import com.bandybus.topolib.api.DataView;
import com.bandybus.topolib.core.DataStore;
import com.bandybus.topolib.mc.convert.NbtDataView;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.LevelResource;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * 把库的数据塞进一个 {@link SavedData}。
 *
 * <p><b>命名</b>：{@code SavedData} 的 {@code .dat} 文件名没有 modid 保护，两个模组用同一个
 * 名字会互相拿到对方的实例并抛 {@code ClassCastException}。所以名字必须由调用方带上
 * 自己的 modid 前缀，本类不替调用方决定名字。</p>
 *
 * <p><b>挂在哪个维度</b>：跨维度共享的数据必须挂在主世界（overworld）的数据存储上，
 * 否则下界卸载时数据会跟着走。{@link #storeFor(ServerLevel, String)} 已经处理了这一点。</p>
 */
public final class TopolibSavedData extends SavedData {

    private static final String KEY_PAYLOAD = "payload";

    private CompoundTag payload = new CompoundTag();

    private static TopolibSavedData load(CompoundTag tag, HolderLookup.Provider registries) {
        TopolibSavedData data = new TopolibSavedData();
        if (tag.contains(KEY_PAYLOAD, net.minecraft.nbt.Tag.TAG_COMPOUND)) {
            data.payload = tag.getCompound(KEY_PAYLOAD);
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.put(KEY_PAYLOAD, payload.copy());
        return tag;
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
                // 先只读校验 NBT 根；损坏的文件一旦交给 computeIfAbsent，
                // 原版会回退成空实例，下一次自动保存就会把原文件覆盖。
                net.minecraft.nbt.NbtIo.readCompressed(in, net.minecraft.nbt.NbtAccounter.unlimitedHeap());
            } catch (Exception exception) {
                org.apache.logging.log4j.LogManager.getLogger().error(
                        "检测到损坏的拓扑存档，已禁止读写以保护原文件：" + file, exception);
                return new SavedDataStore(null, name, exception);
            }
        }
        TopolibSavedData data = overworld.getDataStorage()
                .computeIfAbsent(new SavedData.Factory<TopolibSavedData>(
                        TopolibSavedData::new,
                        (tag, provider) -> TopolibSavedData.load(tag, provider),
                        net.minecraft.util.datafix.DataFixTypes.LEVEL), name);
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
