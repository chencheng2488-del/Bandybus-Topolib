package com.bandybus.topolib.forge.client;

import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.forge.TopolibMod;
import com.bandybus.topolib.forge.net.ClientStateCache;
import com.bandybus.topolib.forge.net.TopolibNetwork;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 连接光束渲染。
 *
 * <p><b>只画服务端告诉过我们的东西</b>：渲染数据全部来自 {@link ClientStateCache}，
 * 客户端不扫世界、不猜连接。所以看不见 = 还没同步到，而不是"没连上"——
 * 这个区别对排查问题很重要。</p>
 *
 * <p>用细长 AABB 的线框当"光束"：不需要额外贴图与 shader，代价是看起来是方角线而不是光条。
 * 先要"看得见连接"，美术后续再说。</p>
 */
@Mod.EventBusSubscriber(modid = TopolibMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE,
        value = Dist.CLIENT)
public final class TopolibRender {

    private static final float THICKNESS = 0.12F;

    private TopolibRender() {
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return;
        }
        PoseStack pose = event.getPoseStack();
        Vec3 camera = event.getCamera().getPosition();

        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        VertexConsumer lines = buffers.getBuffer(RenderType.lines());

        pose.pushPose();
        pose.translate(-camera.x, -camera.y, -camera.z);
        for (TopolibNetwork.StateSnapshot snapshot : ClientStateCache.all()) {
            if (snapshot.connections().isEmpty()) {
                continue;
            }
            Vec3 from = center(snapshot.pos());
            for (int i = 0; i < snapshot.connections().size(); i++) {
                Vec3 to = center(snapshot.connections().get(i).other());
                LevelRenderer.renderLineBox(pose, lines,
                        beam(from, to), 0.32F, 0.72F, 1.0F, 0.85F);
            }
        }
        pose.popPose();
        buffers.endBatch(RenderType.lines());
    }

    private static Vec3 center(NodePos pos) {
        return new Vec3(pos.x() + 0.5D, pos.y() + 0.5D, pos.z() + 0.5D);
    }

    /** 两点之间的细长盒；renderLineBox 画的是盒的十二条棱。 */
    private static AABB beam(Vec3 from, Vec3 to) {
        double minX = Math.min(from.x, to.x) - THICKNESS;
        double minY = Math.min(from.y, to.y) - THICKNESS;
        double minZ = Math.min(from.z, to.z) - THICKNESS;
        double maxX = Math.max(from.x, to.x) + THICKNESS;
        double maxY = Math.max(from.y, to.y) + THICKNESS;
        double maxZ = Math.max(from.z, to.z) + THICKNESS;
        return new AABB(minX, minY, minZ, maxX, maxY, maxZ);
    }
}
