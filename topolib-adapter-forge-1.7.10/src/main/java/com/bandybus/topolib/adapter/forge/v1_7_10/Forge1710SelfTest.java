package com.bandybus.topolib.adapter.forge.v1_7_10;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldServer;

/** 1.7.10 无头服务端自测。 */
public final class Forge1710SelfTest {

    private static final String PREFIX = "[SELFTEST1710] ";
    private static boolean finished;
    private static int ticks;

    private Forge1710SelfTest() {
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || finished) return;
        if (!Boolean.getBoolean("topolib.selftest")
                && !"true".equalsIgnoreCase(System.getenv("TOPOLIB_SELFTEST"))) return;
        ticks++;
        if (ticks < 40) return;
        finished = true;
        MinecraftServer server = MinecraftServer.getServer();
        if (server == null) return;
        try {
            Forge1710Server.ensureStarted(server);
            int failures = run(server);
            log("failures=" + failures);
            log("DONE");
        } catch (RuntimeException exception) {
            exception.printStackTrace();
            log("exception=" + exception);
        } finally {
            if (!Boolean.getBoolean("topolib.keepserver")) {
                server.initiateShutdown();
            }
        }
    }

    public static void runNow(MinecraftServer server) {
        try {
            Forge1710Server.ensureStarted(server);
            int failures = run(server);
            log("failures=" + failures);
            log("DONE");
        } catch (RuntimeException exception) {
            exception.printStackTrace();
            log("exception=" + exception);
        } finally {
            if (!Boolean.getBoolean("topolib.keepserver")) {
                server.initiateShutdown();
            }
        }
    }

    private static int run(MinecraftServer server) {
        WorldServer world = server.worldServerForDimension(0);
        if (world == null) return 1;
        Forge1710TestNodes.create(world, server);
        int failures = 0;
        failures += check("register_source", Forge1710TestNodes.sourceRegistered());
        failures += check("register_sink", Forge1710TestNodes.sinkRegistered());
        failures += check("connect", Forge1710TestNodes.connected());
        failures += check("nodes=2", Forge1710TestNodes.nodeCount() == 2);
        failures += check("discovery_place", Forge1710TestNodes.discoveryPlace(world, server));
        failures += check("linker_item", com.bandybus.topolib.adapter.forge.v1_7_10.item.Forge1710Items.LINKER != null);
        return failures;
    }

    private static int check(String name, boolean ok) {
        log(name + "   [" + (ok ? "OK" : "FAIL") + "]");
        return ok ? 0 : 1;
    }

    private static void log(String message) {
        org.apache.logging.log4j.LogManager.getLogger("TopolibSelfTest1710").warn(PREFIX + message);
    }
}
