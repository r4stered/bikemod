package io.github.r4stered.bikemod.client.prototype;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.r4stered.bikemod.prototype.ProtoBicycle;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.block.BlockModelResolver;
import net.minecraft.client.renderer.block.model.BlockDisplayContext;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;

/** PROTOTYPE, throw away. Two wheels, a frame and a bar out of block models, leaning in turns. */
public final class ProtoBicycleRenderer
    extends EntityRenderer<ProtoBicycle, ProtoBicycleRenderer.State> {
  private static final BlockDisplayContext CONTEXT = BlockDisplayContext.create();
  private final BlockModelResolver blocks;

  /** Render state: heading, lean and three block models. */
  public static final class State extends EntityRenderState {
    float yRot;
    float lean;
    final BlockModelRenderState wheel = new BlockModelRenderState();
    final BlockModelRenderState frame = new BlockModelRenderState();
    final BlockModelRenderState bar = new BlockModelRenderState();
  }

  public ProtoBicycleRenderer(EntityRendererProvider.Context context) {
    super(context);
    this.shadowRadius = 0.4F;
    this.blocks = context.getBlockModelResolver();
  }

  @Override
  public State createRenderState() {
    return new State();
  }

  @Override
  public void extractRenderState(ProtoBicycle entity, State state, float partialTicks) {
    super.extractRenderState(entity, state, partialTicks);
    state.yRot = Mth.rotLerp(partialTicks, entity.yRotO, entity.getYRot());
    state.lean = Mth.lerp(partialTicks, entity.renderLeanO, entity.renderLean);
    this.blocks.update(state.wheel, Blocks.COAL_BLOCK.defaultBlockState(), CONTEXT);
    this.blocks.update(state.frame, Blocks.REDSTONE_BLOCK.defaultBlockState(), CONTEXT);
    this.blocks.update(state.bar, Blocks.IRON_BLOCK.defaultBlockState(), CONTEXT);
  }

  @Override
  public void submit(
      State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
    poseStack.pushPose();
    poseStack.rotateDegrees(Axis.YP, -state.yRot);
    poseStack.rotateDegrees(Axis.ZP, -state.lean);
    int light = state.lightCoords;
    box(state.wheel, poseStack, collector, light, -0.04F, 0.0F, -0.85F, 0.08F, 0.7F, 0.7F);
    box(state.wheel, poseStack, collector, light, -0.04F, 0.0F, 0.15F, 0.08F, 0.7F, 0.7F);
    box(state.frame, poseStack, collector, light, -0.05F, 0.5F, -0.5F, 0.1F, 0.1F, 1.0F);
    box(state.frame, poseStack, collector, light, -0.05F, 0.5F, 0.4F, 0.1F, 0.45F, 0.1F);
    box(state.bar, poseStack, collector, light, -0.3F, 0.95F, 0.4F, 0.6F, 0.06F, 0.06F);
    poseStack.popPose();
    super.submit(state, poseStack, collector, camera);
  }

  private static void box(
      BlockModelRenderState model,
      PoseStack poseStack,
      SubmitNodeCollector collector,
      int light,
      float x,
      float y,
      float z,
      float sx,
      float sy,
      float sz) {
    poseStack.pushPose();
    poseStack.translate(x, y, z);
    poseStack.scale(sx, sy, sz);
    model.submit(poseStack, collector, light, OverlayTexture.NO_OVERLAY, 0);
    poseStack.popPose();
  }
}
