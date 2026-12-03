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
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * 连接光束与范围框渲染。
 *
 * <p><b>只画服务端告诉过我们的东西</b>：渲染数据全部来自 {@link ClientStateCache}，
 * 客户端不扫世界、不猜连接。所以看不见 = 还没同步到，而不是"没连上"——
 * 这个区别对排查问题很重要。</p>
 *
 * <p><b>光束是线段，不是盒子的棱</b>：这里直接写两个顶点。
 * 早先用 {@code renderLineBox} 围一个细长 AABB，画出来的是十二条棱，
 * 看上去像笼子而不像线——这一点在手写顶点之后才消失。</p>
 */
@Mod.EventBusSubscriber(modid = TopolibMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE,
        value = Dist.CLIENT)
public final class TopolibRender {

    /** 用几条平行线伪装粗细；一条 1px 的线在远处几乎看不见。 */
    private static final double HALO = 0.025D;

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
            drawLinks(pose, lines, snapshot);
            drawRangeBox(pose, lines, snapshot);
        }

        pose.popPose();
        buffers.endBatch(RenderType.lines());
    }

    private static void drawLinks(PoseStack pose, VertexConsumer lines,
                                  TopolibNetwork.StateSnapshot snapshot) {
        if (snapshot.connections().isEmpty()) {
            return;
        }
        Vec3 from = center(snapshot.pos());
        for (int i = 0; i < snapshot.connections().size(); i++) {
            Vec3 to = center(snapshot.connections().get(i).other());
            // 一条中心线 + 六向偏移，看起来像一条有粗度的光带；不引入贴图与 shader
            beam(pose, lines, from, to, 0.0D, 0.0D, 0.0D, 0.32F, 0.72F, 1.0F, 0.9F);
            beam(pose, lines, from, to, HALO, 0.0D, 0.0D, 0.22F, 0.52F, 0.85F, 0.45F);
            beam(pose, lines, from, to, -HALO, 0.0D, 0.0D, 0.22F, 0.52F, 0.85F, 0.45F);
            beam(pose, lines, from, to, 0.0D, HALO, 0.0D, 0.22F, 0.52F, 0.85F, 0.45F);
            beam(pose, lines, from, to, 0.0D, -HALO, 0.0D, 0.22F, 0.52F, 0.85F, 0.45F);
            beam(pose, lines, from, to, 0.0D, 0.0D, HALO, 0.22F, 0.52F, 0.85F, 0.45F);
            beam(pose, lines, from, to, 0.0D, 0.0D, -HALO, 0.22F, 0.52F, 0.85F, 0.45F);
        }
    }

    /**
     * 按节点设置画范围框。
     *
     * <p>框的中心是"节点位置 + 偏移"，半径就是扫描用的 range——扫描真的用这两个值，
     * 框才不是装饰。之前 offset 只存不用，框也就无从谈起。</p>
     */
    private static void drawRangeBox(PoseStack pose, VertexConsumer lines,
                                     TopolibNetwork.StateSnapshot snapshot) {
        Integer show = snapshot.fields().get("showRange");
        if (show == null || show == 0) {
            return;
        }
        int rx = field(snapshot, "rangeX");
        int ry = field(snapshot, "rangeY");
        int rz = field(snapshot, "rangeZ");
        if (rx <= 0 && ry <= 0 && rz <= 0) {
            return;
        }
        NodePos pos = snapshot.pos();
        int cx = pos.x() + field(snapshot, "offsetX");
        int cy = pos.y() + field(snapshot, "offsetY");
        int cz = pos.z() + field(snapshot, "offsetZ");
        AABB box = new AABB(
                cx - rx, cy - ry, cz - rz,
                cx + rx + 1, cy + ry + 1, cz + rz + 1);
        LevelRenderer.renderLineBox(pose, lines, box, 0.95F, 0.85F, 0.35F, 0.6F);
    }

    private static int field(TopolibNetwork.StateSnapshot snapshot, String key) {
        Integer value = snapshot.fields().get(key);
        if (value == null || value < 0) {
            // 未设置（-1）按 0 画：显示"还没配范围"比显示一个负数框更有用
            return 0;
        }
        return value;
    }

    private static Vec3 center(NodePos pos) {
        return new Vec3(pos.x() + 0.5D, pos.y() + 0.5D, pos.z() + 0.5D);
    }

    private static void beam(PoseStack pose, VertexConsumer lines, Vec3 from, Vec3 to,
                             double dx, double dy, double dz,
                             float red, float green, float blue, float alpha) {
        line(pose, lines, from.add(dx, dy, dz), to.add(dx, dy, dz), red, green, blue, alpha);
    }

    /** 画两点之间的一条线；法线取两点方向，{@link RenderType#lines} 要求它。 */
    private static void line(PoseStack pose, VertexConsumer lines, Vec3 from, Vec3 to,
                             float red, float green, float blue, float alpha) {
        Vec3 delta = to.subtract(from);
        double length = delta.length();
        if (length < 1.0E-4D) {
            return;
        }
        Vector3f normal = new Vector3f(
                (float) (delta.x / length), (float) (delta.y / length), (float) (delta.z / length));
        normal.mul(pose.last().normal());
        Matrix4f matrix = pose.last().pose();
        lines.vertex(matrix, (float) from.x, (float) from.y, (float) from.z)
                .color(red, green, blue, alpha)
                .normal(normal.x, normal.y, normal.z)
                .endVertex();
        lines.vertex(matrix, (float) to.x, (float) to.y, (float) to.z)
                .color(red, green, blue, alpha)
                .normal(normal.x, normal.y, normal.z)
                .endVertex();
    }
}
