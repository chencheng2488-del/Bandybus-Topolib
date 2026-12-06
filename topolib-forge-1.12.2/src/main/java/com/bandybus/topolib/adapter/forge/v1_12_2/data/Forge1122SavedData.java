package com.bandybus.topolib.adapter.forge.v1_12_2.data;

import com.bandybus.topolib.api.DataView;
import com.bandybus.topolib.core.DataStore;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;
import net.minecraft.world.storage.WorldSavedData;

import java.io.File;
import java.io.FileInputStream;

/**
 * 1.12.2 的 {@link DataStore}：把拓扑树挂在 {@link WorldSavedData} 下。
 *
 * <p>1.20.1 用 {@code SavedData}；1.12.2 用 {@code WorldSavedData} + 手动
 * {@code setDirty}。核心只看到 {@link DataStore}，不知道差异。</p>
 */
public final class Forge1122SavedData extends WorldSavedData implements DataStore {

    public static final String DEFAULT_NAME = "bandybus_topolib_topology_v1";

    private NBTTagCompound root = new NBTTagCompound();
    private final Throwable corrupt;

    public Forge1122SavedData(String name) {
        this(name, null);
    }

    private Forge1122SavedData(String name, Throwable corrupt) {
        super(name);
        this.corrupt = corrupt;
    }

    /** 取得主世界上的存档；不存在时创建并挂到世界。 */
    public static Forge1122SavedData get(World world) {
        File file = new File(world.getSaveHandler().getWorldDirectory(),
                "data/" + DEFAULT_NAME + ".dat");
        if (file.isFile()) {
            try {
                try (FileInputStream in = new FileInputStream(file)) {
                    CompressedStreamTools.readCompressed(in);
                }
            } catch (Exception exception) {
                org.apache.logging.log4j.LogManager.getLogger().error(
                        "检测到损坏的拓扑存档，已禁止读写以保护原文件：" + file, exception);
                return new Forge1122SavedData(DEFAULT_NAME, exception);
            }
        }
        WorldSavedData existing = world.getMapStorage().getOrLoadData(
                Forge1122SavedData.class, DEFAULT_NAME);
        if (existing instanceof Forge1122SavedData) {
            return (Forge1122SavedData) existing;
        }
        Forge1122SavedData data = new Forge1122SavedData(DEFAULT_NAME);
        world.getMapStorage().setData(DEFAULT_NAME, data);
        data.markDirty();
        return data;
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        this.root = nbt.copy();
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        // 交一份副本，避免 WorldSavedData 后续写盘改到引擎正在用的树。
        return root.copy();
    }

    @Override
    public DataView load(String name) {
        requireUsable();
        if (!root.hasKey(name)) {
            // 返回空视图而不是 null：Topology 首次保存时会把 load 到的根节点当作
            // rawRoot；null 会让它退化成 MemoryDataView，落盘时无法转成 NBT。
            return new Forge1122NbtDataView(new NBTTagCompound());
        }
        if (!(root.getTag(name) instanceof NBTTagCompound)) {
            return null;
        }
        return new Forge1122NbtDataView(((NBTTagCompound) root.getTag(name)).copy());
    }

    @Override
    public void save(String name, DataView data) {
        requireUsable();
        if (!(data instanceof Forge1122NbtDataView)) {
            throw new IllegalArgumentException("只接受 Forge1122NbtDataView，实际是 "
                    + data.getClass().getName());
        }
        root.setTag(name, ((Forge1122NbtDataView) data).tag().copy());
        markDirty();
    }

    @Override
    public void markChanged() {
        requireUsable();
        // WorldSavedData.markDirty() 会被 reobf 成 SRG 方法；core 接口方法必须
        // 保持不叫 markDirty，否则生产 jar 运行时会 AbstractMethodError。
        super.markDirty();
    }

    private void requireUsable() {
        if (corrupt != null) {
            throw new IllegalStateException(
                    "拓扑存档已损坏，拒绝读写以保护原文件：" + DEFAULT_NAME, corrupt);
        }
    }
}
