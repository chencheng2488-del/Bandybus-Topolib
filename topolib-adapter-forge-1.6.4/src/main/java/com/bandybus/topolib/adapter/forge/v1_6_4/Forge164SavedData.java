package com.bandybus.topolib.adapter.forge.v1_6_4;

import com.bandybus.topolib.api.DataView;
import com.bandybus.topolib.core.DataStore;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.WorldSavedData;

/** 1.6.4 世界存档：完整保存 core 拓扑（节点/连接/过滤/方向）。 */
public final class Forge164SavedData extends WorldSavedData implements DataStore {

    public static final String NAME = "bandybus_topolib";

    private NBTTagCompound root = new NBTTagCompound();

    public Forge164SavedData() {
        super(NAME);
    }

    public Forge164SavedData(String name) {
        super(name);
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        this.root = (NBTTagCompound) nbt.copy();
    }

    @Override
    public void writeToNBT(NBTTagCompound nbt) {
        NBTTagCompound copy = (NBTTagCompound) root.copy();
        for (String name : Forge164NbtDataView.keySet(copy)) {
            nbt.setTag(name, copy.getTag(name));
        }
    }

    @Override
    public DataView load(String name) {
        if (!root.hasKey(name)) {
            return new Forge164NbtDataView(new NBTTagCompound());
        }
        if (!(root.getTag(name) instanceof NBTTagCompound)) {
            return null;
        }
        return new Forge164NbtDataView((NBTTagCompound) ((NBTTagCompound) root.getTag(name)).copy());
    }

    @Override
    public void save(String name, DataView data) {
        if (!(data instanceof Forge164NbtDataView)) {
            throw new IllegalArgumentException("只接受 Forge164NbtDataView，实际是 "
                    + data.getClass().getName());
        }
        root.setTag(name, ((Forge164NbtDataView) data).tag().copy());
        setDirty(true);
    }

    @Override
    public void markChanged() {
        setDirty(true);
    }
}
