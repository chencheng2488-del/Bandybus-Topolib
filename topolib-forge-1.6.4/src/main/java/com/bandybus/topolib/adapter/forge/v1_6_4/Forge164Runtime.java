package com.bandybus.topolib.adapter.forge.v1_6_4;

import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NodeType;
import com.bandybus.topolib.api.TypeId;
import com.bandybus.topolib.core.Topology;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import java.lang.reflect.Field;

/** 1.6.4 运行时：一个服务端拓扑 + 真实世界方块实体扫描。 */
public final class Forge164Runtime {

    private static Topology topology;
    private static Forge164SavedData saved;
    private static boolean loaded;

    private Forge164Runtime() {
    }

    public static synchronized Topology topology() {
        if (topology == null) {
            topology = Forge164Core.newTopology();
        }
        return topology;
    }

    /**
     * 扫描以 (x,y,z) 为中心、半径 radius 的已加载方块实体，登记为节点。
     *
     * <p>这是真实 World 查询，不是反射或内存造数；仍未接区块事件与存档。</p>
     *
     * @return 本次新登记数量
     */
    public static int scan(World world, int x, int y, int z, int radius) {
        Topology topology = topology();
        NodeType type = Forge164Core.sourceType();
        TypeId dimension = dimensionId(world);
        int registered = 0;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dy = -radius; dy <= radius; dy++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    int bx = x + dx;
                    int by = y + dy;
                    int bz = z + dz;
                    if (by < 0 || by > 255) {
                        continue;
                    }
                    TileEntity tile = world.getBlockTileEntity(bx, by, bz);
                    if (tile == null) {
                        continue;
                    }
                    NodePos pos = new NodePos(dimension, bx, by, bz);
                    if (!topology.isRegistered(pos) && topology.register(pos, type, null)) {
                        registered++;
                    }
                }
            }
        }
        return registered;
    }

    /** 按玩家找真实 World 并绑定存档（反射按字段类型找，避开重混淆名）。 */
    public static Forge164SavedData bindFor(EntityPlayer player) {
        World world = worldOf(player);
        return world == null ? null : bind(world);
    }

    public static World worldOf(Object entity) {
        Class<?> type = entity.getClass();
        while (type != null && type != Object.class) {
            for (Field field : type.getDeclaredFields()) {
                if (World.class.isAssignableFrom(field.getType())) {
                    try {
                        field.setAccessible(true);
                        return (World) field.get(entity);
                    } catch (Exception exception) {
                        System.out.println("[SELFTEST164] world_reflect_error " + exception);
                    }
                }
            }
            type = type.getSuperclass();
        }
        return null;
    }

    public static Forge164SavedData bind(World world) {
        Forge164SavedData data = (Forge164SavedData) world.loadItemData(Forge164SavedData.class, Forge164SavedData.NAME);
        if (data == null) {
            data = new Forge164SavedData();
            world.setItemData(Forge164SavedData.NAME, data);
        }
        saved = data;
        if (!loaded) {
            loaded = true;
            try {
                topology().loadFrom(data, Forge164SavedData.NAME);
            } catch (RuntimeException exception) {
                System.out.println("[SELFTEST164] topology_load_error " + exception);
            }
        }
        return data;
    }

    public static void persist() {
        if (saved != null) {
            topology().saveTo(saved, Forge164SavedData.NAME);
            saved.markChanged();
        }
    }

    public static NodePos nodePos(World world, int x, int y, int z) {
        return new NodePos(dimensionId(world), x, y, z);
    }

    public static NodeType type(TypeId id) {
        return Forge164Core.type(id);
    }

    public static boolean unregisterAt(World world, int x, int y, int z) {
        NodePos pos = nodePos(world, x, y, z);
        if (!topology().isRegistered(pos)) {
            return false;
        }
        topology().unregister(pos);
        return true;
    }

    private static TypeId dimensionId(World world) {
        return TypeId.of("minecraft", "dim_" + world.provider.dimensionId);
    }
}
