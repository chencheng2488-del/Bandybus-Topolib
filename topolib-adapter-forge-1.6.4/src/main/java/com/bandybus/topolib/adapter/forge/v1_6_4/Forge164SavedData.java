package com.bandybus.topolib.adapter.forge.v1_6_4;

import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.TypeId;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.WorldSavedData;

/** 1.6.4 世界存档：只保存节点坐标；拓扑连接/设置仍由 core 重建。 */
public final class Forge164SavedData extends WorldSavedData {

    public static final String NAME = "bandybus_topolib";

    public Forge164SavedData() {
        super(NAME);
    }

    public Forge164SavedData(String name) {
        super(name);
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        NBTTagList list = tag.getTagList("nodes");
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound entry = (NBTTagCompound) list.tagAt(i);
            String dimension = entry.getString("dimension");
            int x = entry.getInteger("x");
            int y = entry.getInteger("y");
            int z = entry.getInteger("z");
            String type = entry.getString("type");
            com.bandybus.topolib.api.NodeType resolved = Forge164Runtime.type(
                    TypeId.of(type.contains(":") ? type.substring(0, type.indexOf(':')) : "bandybus_topolib_test",
                            type.contains(":") ? type.substring(type.indexOf(':') + 1) : "source"));
            if (resolved != null) {
                Forge164Runtime.topology().register(new NodePos(parseDimension(dimension), x, y, z), resolved, null);
            }
        }
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        NBTTagList list = new NBTTagList();
        for (NodePos node : Forge164Runtime.topology().nodes()) {
            NBTTagCompound entry = new NBTTagCompound();
            entry.setString("dimension", node.dimension().namespace() + ":" + node.dimension().path());
            entry.setInteger("x", node.x());
            entry.setInteger("y", node.y());
            entry.setInteger("z", node.z());
            entry.setString("type", "bandybus_topolib_test:source");
            list.appendTag(entry);
        }
        tag.setTag("nodes", list);
    }

    private static TypeId parseDimension(String raw) {
        int colon = raw.indexOf(':');
        return colon < 0 ? TypeId.of("minecraft", raw)
                : TypeId.of(raw.substring(0, colon), raw.substring(colon + 1));
    }
}
