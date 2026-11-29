package com.bandybus.topolib.adapter.forge.v1_12_2;

import com.bandybus.topolib.api.DataView;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.TypeId;
import com.bandybus.topolib.core.Topology;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;

/** 无头服务端自测：只验证 1.12.2 适配层接缝，不依赖任何消费者。 */
final class Forge1122SelfTest {

    private static final String PREFIX = "[SELFTEST1122] ";

    private Forge1122SelfTest() {
    }

    static void run(MinecraftServer server, Topology topology,
                    Forge1122SavedData savedData, Forge1122WorldAccess worldAccess) {
        int failures = 0;
        try {
            failures += nbtRoundTrip(savedData);
            failures += topologyRoundTrip(topology, savedData);
            failures += worldAccessCheck(server, worldAccess);
        } catch (RuntimeException exception) {
            log("exception=" + exception);
            exception.printStackTrace();
            failures++;
        }
        log("failures=" + failures);
        log("DONE");
    }

    private static int nbtRoundTrip(Forge1122SavedData savedData) {
        int failures = 0;
        NBTTagCompound root = new NBTTagCompound();
        Forge1122NbtDataView view = new Forge1122NbtDataView(root);
        view.putString("name", "topolib");
        view.putInt("count", 42);
        view.putBoolean("enabled", true);
        view.putLongs("longs", new long[]{1L, 2L, 3L});
        DataView child = view.createChild("child");
        child.putString("nested", "yes");
        view.appendChild("list").putString("v", "entry");

        savedData.save("selftest", view);
        DataView loaded = savedData.load("selftest");
        failures += check("nbt_name", loaded != null
                && "topolib".equals(loaded.getString("name", "")));
        failures += check("nbt_int", loaded != null && loaded.getInt("count", -1) == 42);
        failures += check("nbt_bool", loaded != null && loaded.getBoolean("enabled", false));
        failures += check("nbt_longs", loaded != null
                && loaded.getLongs("longs", new long[0]).length == 3);
        failures += check("nbt_child", loaded != null
                && "yes".equals(loaded.child("child").getString("nested", "")));
        failures += check("nbt_list", loaded != null && loaded.childCount("list") == 1);
        return failures;
    }

    private static int topologyRoundTrip(Topology topology, Forge1122SavedData savedData) {
        int failures = 0;
        topology.saveTo(savedData, "topology_selftest");
        boolean loaded = topology.loadFrom(savedData, "topology_selftest");
        failures += check("topology_load", loaded);
        failures += check("topology_nodes", topology.nodeCount() == 0);
        return failures;
    }

    private static int worldAccessCheck(MinecraftServer server, Forge1122WorldAccess worldAccess) {
        BlockPos spawn = server.getWorld(0).getSpawnPoint();
        NodePos pos = new NodePos(TypeId.of("minecraft", "overworld"),
                spawn.getX(), spawn.getY(), spawn.getZ());
        return check("world_loaded", worldAccess.isLoaded(pos));
    }

    private static int check(String name, boolean condition) {
        log(name + (condition ? "   [OK]" : "   [FAIL]"));
        return condition ? 0 : 1;
    }

    private static void log(String message) {
        org.apache.logging.log4j.LogManager.getLogger("TopolibSelfTest1122")
                .info(PREFIX + message);
    }
}
