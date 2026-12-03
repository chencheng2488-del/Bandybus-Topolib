package com.bandybus.topolib.mc.storage;

import com.bandybus.topolib.api.DataView;
import com.bandybus.topolib.core.DataStore;
import com.bandybus.topolib.mc.convert.NbtDataView;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.PersistentStateManager;
import net.minecraft.util.WorldSavePath;
import net.minecraft.world.PersistentState;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/** 1.16.5 的 DataStore：挂在主世界 PersistentState 上。 */
public final class TopolibSavedData extends PersistentState {

    public static final String DEFAULT_NAME = "bandybus_topolib_topology_v1";
    private static final String KEY_PAYLOAD = "payload";

    private NbtCompound payload = new NbtCompound();

    public TopolibSavedData(String name) {
        super(name);
    }

    @Override
    public void fromTag(NbtCompound tag) {
        if (tag.contains(KEY_PAYLOAD, 10)) {
            this.payload = tag.getCompound(KEY_PAYLOAD).copy();
        }
    }

    @Override
    public NbtCompound writeNbt(NbtCompound tag) {
        tag.put(KEY_PAYLOAD, payload.copy());
        return tag;
    }

    public NbtCompound payload() {
        return payload;
    }

    public void payload(NbtCompound replacement) {
        if (replacement == null) {
            throw new NullPointerException("replacement 不能为 null");
        }
        this.payload = replacement;
        markDirty();
    }

    public static DataStore storeFor(ServerWorld anyWorld, String name) {
        if (anyWorld == null) {
            throw new NullPointerException("world 不能为 null");
        }
        if (name == null) {
            throw new NullPointerException("name 不能为 null");
        }
        ServerWorld overworld = anyWorld.getServer().getOverworld();
        Path file = overworld.getServer().getSavePath(WorldSavePath.ROOT)
                .resolve("data").resolve(name + ".dat");
        if (Files.exists(file)) {
            try (InputStream in = Files.newInputStream(file)) {
                NbtIo.readCompressed(in);
            } catch (Exception exception) {
                org.apache.logging.log4j.LogManager.getLogger().error(
                        "检测到损坏的拓扑存档，已禁止读写以保护原文件：" + file, exception);
                return new SavedDataStore(null, name, exception);
            }
        }
        PersistentStateManager manager = overworld.getPersistentStateManager();
        TopolibSavedData data = manager.get(() -> new TopolibSavedData(name), name);
        if (data == null) {
            data = new TopolibSavedData(name);
            manager.set(data);
            data.markDirty();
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
            data.markDirty();
        }

        private void requireSameName(String requested) {
            if (!name.equals(requested)) {
                throw new IllegalArgumentException("这个存储绑定在 " + name
                        + " 上，不能用于 " + requested);
            }
        }
    }
}
