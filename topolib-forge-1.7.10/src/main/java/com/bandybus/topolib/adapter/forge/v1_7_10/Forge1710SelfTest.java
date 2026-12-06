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
            Forge1710Server.topology(server).saveTo(
                    com.bandybus.topolib.adapter.forge.v1_7_10.data.Forge1710SavedData.get(
                            server.worldServerForDimension(0)),
                    Forge1710Server.SAVE_NAME);
            log("saved");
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
            Forge1710Server.topology(server).saveTo(
                    com.bandybus.topolib.adapter.forge.v1_7_10.data.Forge1710SavedData.get(
                            server.worldServerForDimension(0)),
                    Forge1710Server.SAVE_NAME);
            log("saved");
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
        failures += stackViews(server);
        return failures;
    }

    private static int check(String name, boolean ok) {
        log(name + "   [" + (ok ? "OK" : "FAIL") + "]");
        return ok ? 0 : 1;
    }

    private static void log(String message) {
        org.apache.logging.log4j.LogManager.getLogger("TopolibSelfTest1710").warn(PREFIX + message);
    }
    private static int stackViews(MinecraftServer server) {
        int failures = 0;
        try {
            net.minecraft.world.WorldServer world = server.worldServerForDimension(0);
            world.setBlock(50, 100, 10, net.minecraft.init.Blocks.chest);
            net.minecraft.inventory.IInventory inv = (net.minecraft.inventory.IInventory) world.getTileEntity(50, 100, 10);
            com.bandybus.topolib.adapter.forge.v1_7_10.stack.InventoryStackStorageView items = new com.bandybus.topolib.adapter.forge.v1_7_10.stack.InventoryStackStorageView(inv);
            long inserted = items.insert(new com.bandybus.topolib.api.ResourceStack(com.bandybus.topolib.api.ResourceKey.of("minecraft", "diamond"), "", 3L), false);
            long extracted = items.extract(com.bandybus.topolib.api.ResourceKey.of("minecraft", "diamond"), "", 3L, false).amount();
            boolean discovered = com.bandybus.topolib.adapter.forge.v1_7_10.discovery.Forge1710NodeDiscovery.handlePlace(world, 50, 100, 10, null);
            com.bandybus.topolib.api.NodePos node = com.bandybus.topolib.adapter.forge.v1_7_10.discovery.Forge1710NodeBindings.nodePos(world, 50, 100, 10);
            boolean stackBound = Forge1710Server.topology(server).stackStorageAt(node) != null;
            log("stack_discovery=" + discovered + " bound=" + stackBound);
            failures += check("stack_discovery", stackBound);
            log("item_stack_view inserted=" + inserted + " extracted=" + extracted);
            failures += check("item_stack_view", inserted == 3L && extracted == 3L);
            final net.minecraftforge.fluids.FluidTank tank = new net.minecraftforge.fluids.FluidTank(1000);
            net.minecraftforge.fluids.IFluidHandler handler = new net.minecraftforge.fluids.IFluidHandler() {
                public int fill(net.minecraftforge.common.util.ForgeDirection from, net.minecraftforge.fluids.FluidStack resource, boolean doFill) { return tank.fill(resource, doFill); }
                public net.minecraftforge.fluids.FluidStack drain(net.minecraftforge.common.util.ForgeDirection from, net.minecraftforge.fluids.FluidStack resource, boolean doDrain) { return tank.drain(resource == null ? 0 : resource.amount, doDrain); }
                public net.minecraftforge.fluids.FluidStack drain(net.minecraftforge.common.util.ForgeDirection from, int maxDrain, boolean doDrain) { return tank.drain(maxDrain, doDrain); }
                public net.minecraftforge.fluids.FluidTankInfo[] getTankInfo(net.minecraftforge.common.util.ForgeDirection from) { return new net.minecraftforge.fluids.FluidTankInfo[]{ tank.getInfo() }; }
                public boolean canFill(net.minecraftforge.common.util.ForgeDirection from, net.minecraftforge.fluids.Fluid fluid) { return true; }
                public boolean canDrain(net.minecraftforge.common.util.ForgeDirection from, net.minecraftforge.fluids.Fluid fluid) { return true; }
            };
            tank.fill(new net.minecraftforge.fluids.FluidStack(net.minecraftforge.fluids.FluidRegistry.WATER, 3), true);
            com.bandybus.topolib.adapter.forge.v1_7_10.stack.FluidStackStorageView fluidView = new com.bandybus.topolib.adapter.forge.v1_7_10.stack.FluidStackStorageView(handler);
            long drained = fluidView.extract(com.bandybus.topolib.api.ResourceKey.of("forge", "water"), "", 3L, false).amount();
            log("fluid_stack_view drained=" + drained);
            failures += check("fluid_stack_view", drained == 3L);
        } catch (Throwable t) { log("stack_views_error=" + t); failures++; }
        return failures;
}
}
