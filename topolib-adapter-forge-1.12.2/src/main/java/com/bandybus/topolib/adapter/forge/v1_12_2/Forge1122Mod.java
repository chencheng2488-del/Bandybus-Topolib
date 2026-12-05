package com.bandybus.topolib.adapter.forge.v1_12_2;

import com.bandybus.topolib.adapter.forge.v1_12_2.api.Forge1122Api;
import com.bandybus.topolib.adapter.forge.v1_12_2.api.Forge1122Discovery;
import com.bandybus.topolib.adapter.forge.v1_12_2.api.Forge1122Interaction;
import com.bandybus.topolib.adapter.forge.v1_12_2.command.Forge1122Command;
import com.bandybus.topolib.adapter.forge.v1_12_2.item.Forge1122Items;
import com.bandybus.topolib.adapter.forge.v1_12_2.net.Forge1122Network;
import com.bandybus.topolib.adapter.forge.v1_12_2.data.Forge1122SavedData;
import com.bandybus.topolib.adapter.forge.v1_12_2.selftest.Forge1122SelfTest;
import com.bandybus.topolib.adapter.forge.v1_12_2.selftest.Forge1122TestNodes;
import com.bandybus.topolib.adapter.forge.v1_12_2.world.Forge1122WorldAccess;
import com.bandybus.topolib.api.DeclarativeConnectPolicy;
import com.bandybus.topolib.core.Topology;
import com.bandybus.topolib.core.TopologySettings;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.event.FMLServerStartingEvent;
import net.minecraftforge.fml.common.event.FMLServerStoppingEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import org.apache.logging.log4j.Logger;

/**
 * Forge 1.12.2 适配器入口。
 *
 * <p>这是第一批骨架：已经接上 DataStore、WorldAccess、服务端 tick 和存档，
 * 但节点类型/容器解析仍为空白，等待具体附属注册。它证明 1.12.2 的启动、
 * tick、保存链路能跑，而不是只有编译通过。</p>
 */
@Mod(
        modid = Forge1122Mod.MOD_ID,
        name = "BandyBus's Topolib",
        version = "0.2.0-beta.3",
        acceptableRemoteVersions = "*"
)
public final class Forge1122Mod {

    public static final String MOD_ID = "bandybus_topolib";

    @Mod.Instance(MOD_ID)
    private static Forge1122Mod instance;

    @net.minecraftforge.fml.common.SidedProxy(
            clientSide = "com.bandybus.topolib.adapter.forge.v1_12_2.Forge1122ClientProxy",
            serverSide = "com.bandybus.topolib.adapter.forge.v1_12_2.Forge1122CommonProxy")
    private static Forge1122CommonProxy proxy;

    private Logger logger;
    private MinecraftServer server;
    private Topology topology;
    private Forge1122SavedData savedData;
    private Forge1122WorldAccess worldAccess;
    private int ticksSinceScan;
    private int ticksSinceSave;
    private int ticksAlive;
    private boolean selftestDone;
    private boolean loadFailed;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        this.logger = event.getModLog();
        com.bandybus.topolib.adapter.forge.v1_12_2.api.Forge1122ContainerDiscovery.init();
        com.bandybus.topolib.adapter.forge.v1_12_2.selftest.Forge1122TestNodes.ensureTypes();
        Forge1122Items.register();
        MinecraftForge.EVENT_BUS.register(Forge1122Items.class);
        Forge1122Network.register();
        MinecraftForge.EVENT_BUS.register(new Forge1122Interaction());
        MinecraftForge.EVENT_BUS.register(this);
        MinecraftForge.EVENT_BUS.register(new Forge1122Discovery());
        if (proxy != null) {
            proxy.preInit();
        }
        logger.info("Topolib 1.12.2 adapter loaded (skeleton)");
    }

    @Mod.EventHandler
    public void serverStarting(FMLServerStartingEvent event) {
        MinecraftServer server = event.getServer();
        this.server = server;
        savedData = Forge1122SavedData.get(server.getWorld(0));
        Forge1122WorldAccess world = new Forge1122WorldAccess(server,
                Forge1122Api::storageAt);
        worldAccess = world;
        topology = new Topology(Forge1122Api.nodeTypes(),
                DeclarativeConnectPolicy.INSTANCE, world,
                Forge1122Api.engineSettingsOrDefault());
        loadFailed = false;
        try {
            if (topology.loadFrom(savedData, Forge1122SavedData.DEFAULT_NAME)) {
                logger.info("Topolib 1.12.2 loaded {} nodes", topology.nodeCount());
            }
        } catch (RuntimeException exception) {
            loadFailed = true;
            logger.error("Topolib 1.12.2 load failed; starting empty and disabling saves", exception);
        }
        event.registerServerCommand(new Forge1122Command(this));
    }

    @Mod.EventHandler
    public void serverStopping(FMLServerStoppingEvent event) {
        save();
        topology = null;
        savedData = null;
    }

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || topology == null) {
            return;
        }
        ticksAlive++;
        if (!selftestDone && Boolean.getBoolean("topolib.selftest1122") && ticksAlive >= 40) {
            selftestDone = true;
            Forge1122SelfTest.run(server, topology, savedData, worldAccess);
            if (server != null) {
                server.initiateShutdown();
            }
            return;
        }
        topology.settle();
        ticksSinceScan++;
        if (ticksSinceScan >= 20) {
            ticksSinceScan = 0;
            topology.scan();
        }
        ticksSinceSave++;
        if (ticksSinceSave >= 200) {
            ticksSinceSave = 0;
            save();
        }
    }

    private void save() {
        if (topology == null || savedData == null || loadFailed) {
            return;
        }
        topology.saveTo(savedData, Forge1122SavedData.DEFAULT_NAME);
        savedData.markDirty();
    }

    /**
     * rc.2 真实客户端验收用：{@code -Dtopolib.autotest1122=true} 时，
     * 玩家登录后临时给该玩家 op，客户端随后可以执行 {@code /topolib test} 与
     * {@code /topolib stackmode}（命令自身仍要求权限等级 2）。
     */
    @SubscribeEvent
    public void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!Boolean.getBoolean("topolib.autotest1122") || topology == null) {
            return;
        }
        if (!(event.player instanceof EntityPlayerMP)) {
            return;
        }
        EntityPlayerMP player = (EntityPlayerMP) event.player;
        if (server != null) {
            server.getPlayerList().addOp(player.getGameProfile());
            logger.info("Topolib 1.12.2 autotest: op granted to {}", player.getName());
        }
    }

    public Topology topology() {
        return topology;
    }

    public static Forge1122Mod instance() {
        return instance;
    }
}
