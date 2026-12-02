package com.bandybus.topolib.adapter.forge.v1_7_10.data;

import com.bandybus.topolib.api.DataView;
import com.bandybus.topolib.core.DataStore;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;
import net.minecraft.world.WorldSavedData;

import java.io.File;
import java.io.FileInputStream;

/** 1.7.10 的世界存档数据。 */
public final class Forge1710SavedData extends WorldSavedData implements DataStore {

    public static final String DEFAULT_NAME = "bandybus_topolib_topology_v1";

    private NBTTagCompound root = new NBTTagCompound();
    private final Throwable corrupt;

    public Forge1710SavedData(String name) {
        this(name, null);
    }

    private Forge1710SavedData(String name, Throwable corrupt) {
        super(name);
        this.corrupt = corrupt;
    }

    public static Forge1710SavedData get(World world) {
        File dir = world.getSaveHandler().getWorldDirectory();
        File file = new File(dir, "data/" + DEFAULT_NAME + ".dat");
        if (file.isFile()) {
            try {
                FileInputStream in = new FileInputStream(file);
                try {
                    CompressedStreamTools.readCompressed(in);
                } finally {
                    in.close();
                }
            } catch (Exception exception) {
                org.apache.logging.log4j.LogManager.getLogger().error(
                        "检测到损坏的拓扑存档，已禁止读写以保护原文件：" + file, exception);
                return new Forge1710SavedData(DEFAULT_NAME, exception);
            }
        }
        WorldSavedData existing = world.mapStorage.loadData(
                Forge1710SavedData.class, DEFAULT_NAME);
        if (existing instanceof Forge1710SavedData) {
            return (Forge1710SavedData) existing;
        }
        Forge1710SavedData data = new Forge1710SavedData(DEFAULT_NAME);
        world.mapStorage.setData(DEFAULT_NAME, data);
        data.markDirty();
        return data;
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        this.root = (NBTTagCompound) nbt.copy();
    }

    @Override
    public void writeToNBT(NBTTagCompound nbt) {
        NBTTagCompound copy = (NBTTagCompound) root.copy();
        for (Object key : copy.getKeySet()) {
            nbt.setTag((String) key, copy.getTag((String) key));
        }
    }

    @Override
    public DataView load(String name) {
        requireUsable();
        if (!root.hasKey(name)) {
            return new Forge1710NbtDataView(new NBTTagCompound());
        }
        if (!(root.getTag(name) instanceof NBTTagCompound)) {
            return null;
        }
        return new Forge1710NbtDataView((NBTTagCompound) ((NBTTagCompound) root.getTag(name)).copy());
    }

    @Override
    public void save(String name, DataView data) {
        requireUsable();
        if (!(data instanceof Forge1710NbtDataView)) {
            throw new IllegalArgumentException("只接受 Forge1710NbtDataView，实际是 "
                    + data.getClass().getName());
        }
        root.setTag(name, ((Forge1710NbtDataView) data).tag().copy());
        markDirty();
    }

    @Override
    public void markChanged() {
        requireUsable();
        super.markDirty();
    }

    private void requireUsable() {
        if (corrupt != null) {
            throw new IllegalStateException("拓扑存档已损坏，拒绝读写以保护原文件：" + DEFAULT_NAME, corrupt);
        }
    }
}
