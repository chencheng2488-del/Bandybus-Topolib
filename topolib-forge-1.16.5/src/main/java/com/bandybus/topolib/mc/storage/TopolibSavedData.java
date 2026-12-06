package com.bandybus.topolib.mc.storage;

import com.bandybus.topolib.api.DataView;
import com.bandybus.topolib.core.DataStore;
import com.bandybus.topolib.mc.convert.NbtDataView;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.world.server.ServerWorld;
import net.minecraft.world.storage.DimensionSavedDataManager;
import net.minecraft.world.storage.FolderName;
import net.minecraft.world.storage.WorldSavedData;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/** 1.16.5 的 DataStore：挂在主世界 WorldSavedData 上。 */
public final class TopolibSavedData extends WorldSavedData {

    public static final String DEFAULT_NAME = "bandybus_topolib_topology_v1";
    private static final String KEY_PAYLOAD = "payload";

    private CompoundNBT payload = new CompoundNBT();

    public TopolibSavedData(String name) {
        super(name);
    }

    @Override
    public void load(CompoundNBT tag) {
        if (tag.contains(KEY_PAYLOAD, 10)) {
            this.payload = tag.getCompound(KEY_PAYLOAD).copy();
        }
    }

    @Override
    public CompoundNBT save(CompoundNBT tag) {
        tag.put(KEY_PAYLOAD, payload.copy());
        return tag;
    }

    public CompoundNBT payload() {
        return payload;
    }

    public void payload(CompoundNBT replacement) {
        if (replacement == null) {
            throw new NullPointerException("replacement 不能为 null");
        }
        this.payload = replacement;
        setDirty();
    }

    public static DataStore storeFor(ServerWorld anyWorld, String name) {
        if (anyWorld == null) {
            throw new NullPointerException("world 不能为 null");
        }
        if (name == null) {
            throw new NullPointerException("name 不能为 null");
        }
        ServerWorld overworld = anyWorld.getServer().overworld();
        Path file = overworld.getServer().getWorldPath(FolderName.ROOT)
                .resolve("data").resolve(name + ".dat");
        if (Files.exists(file)) {
            try (InputStream in = Files.newInputStream(file)) {
                CompressedStreamTools.readCompressed(in);
            } catch (Exception exception) {
                org.apache.logging.log4j.LogManager.getLogger().error(
                        "检测到损坏的拓扑存档，已禁止读写以保护原文件：" + file, exception);
                return new SavedDataStore(null, name, exception);
            }
        }
        DimensionSavedDataManager manager = overworld.getDataStorage();
        TopolibSavedData data = manager.get(() -> new TopolibSavedData(name), name);
        if (data == null) {
            data = new TopolibSavedData(name);
            manager.set(data);
            data.setDirty();
        }
        return new SavedDataStore(data, name);
    }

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
