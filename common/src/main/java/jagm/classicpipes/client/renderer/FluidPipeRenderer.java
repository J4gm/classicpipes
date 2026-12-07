package jagm.classicpipes.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import jagm.classicpipes.block.FluidPipeBlock;
import jagm.classicpipes.blockentity.FluidPipeEntity;
import jagm.classicpipes.services.Services;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.Arrays;

/** Block entity renderer for fluid pipes. */
public class FluidPipeRenderer implements BlockEntityRenderer<FluidPipeEntity, FluidPipeRenderer.FluidPipeRenderState> {

    private final BlockEntityRendererProvider.Context context;

    public FluidPipeRenderer(BlockEntityRendererProvider.Context context) {
        this.context = context;
    }

    @Override
    public FluidPipeRenderState createRenderState() {
        return new FluidPipeRenderState();
    }

    @Override
    public void extractRenderState(FluidPipeEntity pipe, FluidPipeRenderState pipeState, float partialTicks, Vec3 cameraPos, ModelFeatureRenderer.CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(pipe, pipeState, partialTicks, cameraPos, breakProgress);
        // If the pipe contains fluid.
        if (pipe.getLevel() instanceof ClientLevel clientLevel && !pipe.isEmpty() && !pipe.getFluid().isBlank()) {
            // Get the model for the provided fluid.
            FluidModel fluidModel = Minecraft.getInstance().getModelManager().getFluidStateModelSet().get(pipe.getFluid().getFluid().defaultFluidState());
            // Get the fluid's tint from the mod loader.
            int tint = Services.LOADER_SERVICE.getFluidTint(fluidModel, pipe.getFluid(), clientLevel, pipe.getBlockPos());
            // Get the fluid's sprite.
            TextureAtlasSprite sprite = fluidModel.stillMaterial().sprite();
            // Check which directions the pipe is connected in.
            boolean[] pipeDirections = new boolean[6];
            for (int i = 0; i < 6; i++) {
                pipeDirections[i] = pipe.getBlockState().getValue(FluidPipeBlock.PROPERTY_BY_DIRECTION.get(Direction.from3DDataValue(i)));
            }
            // Get the rendered width of the fluid in the pipe.
            float width = pipe.lastRenderWidth + (pipe.targetRenderWidth - pipe.lastRenderWidth) * partialTicks;
            // Initialise the render state.
            pipeState.initialise(tint, sprite, width, pipe.skipRenderingSide, pipeDirections);
        }
    }

    @Override
    public void submit(FluidPipeRenderState pipeState, PoseStack poses, SubmitNodeCollector queue, CameraRenderState cameraState) {
        poses.pushPose();
        if (pipeState.width() > 0.01F) {
            // Fall back on the sprite texture of water.
            TextureAtlasSprite fluidSprite = pipeState.sprite() == null ? Minecraft.getInstance().getModelManager().getFluidStateModelSet().get(Fluids.WATER.defaultFluidState()).stillMaterial().sprite() : pipeState.sprite();
            // Render a custom set of vertices.
            queue.submitCustomGeometry(poses, RenderTypes.text(fluidSprite.atlasLocation()), ((pose, vertexBuffer) -> {
                Matrix4f matrix = pose.pose();
                // Start and end points of the fluid cuboid, accounting for target width.
                float start = 0.5F - pipeState.width() / 2;
                float end = 0.5F + pipeState.width() / 2;
                boolean renderMiddle = false;
                for (Direction direction : Direction.values()) {
                    if (!pipeState.middleSides()[direction.get3DDataValue()] && pipeState.pipeDirections()[direction.get3DDataValue()]) {
                        // Mark that there is at least one direction being rendered, so the centre should also be rendered.
                        renderMiddle = true;
                        // All sides except the one facing towards the middle should be rendered.
                        boolean[] renderSides = new boolean[6];
                        Arrays.fill(renderSides, true);
                        renderSides[direction.getOpposite().get3DDataValue()] = false;
                        // Render the side cuboid.
                        switch (direction) {
                            case UP -> this.renderFluidCuboid(vertexBuffer, matrix, start, end, start, end, 1.0F, end, fluidSprite, pipeState.tint(), pipeState.lightCoords, renderSides);
                            case DOWN -> this.renderFluidCuboid(vertexBuffer, matrix, start, 0.0F, start, end, start, end, fluidSprite, pipeState.tint(), pipeState.lightCoords, renderSides);
                            case EAST -> this.renderFluidCuboid(vertexBuffer, matrix, end, start, start, 1.0F, end, end, fluidSprite, pipeState.tint(), pipeState.lightCoords, renderSides);
                            case WEST -> this.renderFluidCuboid(vertexBuffer, matrix, 0.0F, start, start, start, end, end, fluidSprite, pipeState.tint(), pipeState.lightCoords, renderSides);
                            case SOUTH -> this.renderFluidCuboid(vertexBuffer, matrix, start, start, end, end, end, 1.0F, fluidSprite, pipeState.tint(), pipeState.lightCoords, renderSides);
                            case NORTH -> this.renderFluidCuboid(vertexBuffer, matrix, start, start, 0.0F, end, end, start, fluidSprite, pipeState.tint(), pipeState.lightCoords, renderSides);
                        }
                    }
                }
                // Render the central cuboid.
                if (renderMiddle) {
                    this.renderFluidCuboid(vertexBuffer, matrix, start, start, start, end, end, end, fluidSprite, pipeState.tint(), pipeState.lightCoords, pipeState.middleSides());
                }
            }));
        }
        poses.popPose();
    }

    /**
     * Renders a cuboid of fluid.
     * @param vertexBuffer The vertex buffer.
     * @param matrix Matrix.
     * @param x1 Starting x.
     * @param y1 Starting y.
     * @param z1 Starting z.
     * @param x2 Ending x.
     * @param y2 Ending y.
     * @param z2 Ending z.
     * @param fluidSprite The sprite to use as the cuboid's texture.
     * @param tint The tint colour to apply to the texture.
     * @param light The light level.
     * @param renderSide The sides of the cuboid that should be rendered.
     */
    public void renderFluidCuboid(VertexConsumer vertexBuffer, Matrix4f matrix, float x1, float y1, float z1, float x2, float y2, float z2, TextureAtlasSprite fluidSprite, int tint, int light, boolean[] renderSide) {
        // y-axis
        float u1 = fluidSprite.getU(x1);
        float u2 = fluidSprite.getU(x2);
        float v1 = fluidSprite.getV(z1);
        float v2 = fluidSprite.getV(z2);
        if (renderSide[Direction.DOWN.get3DDataValue()]) {
            vertexBuffer.addVertex(matrix, x1, y1, z2).setColor(tint).setUv(u1, v2).setLight(light);
            vertexBuffer.addVertex(matrix, x1, y1, z1).setColor(tint).setUv(u1, v1).setLight(light);
            vertexBuffer.addVertex(matrix, x2, y1, z1).setColor(tint).setUv(u2, v1).setLight(light);
            vertexBuffer.addVertex(matrix, x2, y1, z2).setColor(tint).setUv(u2, v2).setLight(light);
        }
        if (renderSide[Direction.UP.get3DDataValue()]) {
            vertexBuffer.addVertex(matrix, x1, y2, z1).setColor(tint).setUv(u1, v2).setLight(light);
            vertexBuffer.addVertex(matrix, x1, y2, z2).setColor(tint).setUv(u1, v1).setLight(light);
            vertexBuffer.addVertex(matrix, x2, y2, z2).setColor(tint).setUv(u2, v1).setLight(light);
            vertexBuffer.addVertex(matrix, x2, y2, z1).setColor(tint).setUv(u2, v2).setLight(light);
        }
        // x-axis
        u1 = fluidSprite.getU(y1);
        u2 = fluidSprite.getU(y2);
        v1 = fluidSprite.getV(z1);
        v2 = fluidSprite.getV(z2);
        if (renderSide[Direction.WEST.get3DDataValue()]) {
            vertexBuffer.addVertex(matrix, x1, y2, z2).setColor(tint).setUv(u1, v2).setLight(light);
            vertexBuffer.addVertex(matrix, x1, y2, z1).setColor(tint).setUv(u1, v1).setLight(light);
            vertexBuffer.addVertex(matrix, x1, y1, z1).setColor(tint).setUv(u2, v1).setLight(light);
            vertexBuffer.addVertex(matrix, x1, y1, z2).setColor(tint).setUv(u2, v2).setLight(light);
        }
        if (renderSide[Direction.EAST.get3DDataValue()]) {
            vertexBuffer.addVertex(matrix, x2, y2, z1).setColor(tint).setUv(u1, v2).setLight(light);
            vertexBuffer.addVertex(matrix, x2, y2, z2).setColor(tint).setUv(u1, v1).setLight(light);
            vertexBuffer.addVertex(matrix, x2, y1, z2).setColor(tint).setUv(u2, v1).setLight(light);
            vertexBuffer.addVertex(matrix, x2, y1, z1).setColor(tint).setUv(u2, v2).setLight(light);
        }
        // z-axis
        u1 = fluidSprite.getU(y1);
        u2 = fluidSprite.getU(y2);
        v1 = fluidSprite.getV(x1);
        v2 = fluidSprite.getV(x2);
        if (renderSide[Direction.NORTH.get3DDataValue()]) {
            vertexBuffer.addVertex(matrix, x1, y2, z1).setColor(tint).setUv(u1, v2).setLight(light);
            vertexBuffer.addVertex(matrix, x2, y2, z1).setColor(tint).setUv(u1, v1).setLight(light);
            vertexBuffer.addVertex(matrix, x2, y1, z1).setColor(tint).setUv(u2, v1).setLight(light);
            vertexBuffer.addVertex(matrix, x1, y1, z1).setColor(tint).setUv(u2, v2).setLight(light);
        }
        if (renderSide[Direction.SOUTH.get3DDataValue()]) {
            vertexBuffer.addVertex(matrix, x2, y2, z2).setColor(tint).setUv(u1, v2).setLight(light);
            vertexBuffer.addVertex(matrix, x1, y2, z2).setColor(tint).setUv(u1, v1).setLight(light);
            vertexBuffer.addVertex(matrix, x1, y1, z2).setColor(tint).setUv(u2, v1).setLight(light);
            vertexBuffer.addVertex(matrix, x2, y1, z2).setColor(tint).setUv(u2, v2).setLight(light);
        }
    }

    /** Store the render state of the pipe ahead of rendering. */
    public static class FluidPipeRenderState extends BlockEntityRenderState {

        private int tint;
        private TextureAtlasSprite sprite;
        private float width;
        private boolean[] middleSides;
        private boolean[] pipeDirections;

        public void initialise(int tint, TextureAtlasSprite sprite, float width, boolean[] middleSides, boolean[] pipeDirections) {
            this.tint = tint;
            this.sprite = sprite;
            this.width = width;
            this.middleSides = middleSides;
            this.pipeDirections = pipeDirections;
        }

        public int tint() {
            return this.tint;
        }

        public TextureAtlasSprite sprite() {
            return this.sprite;
        }

        public float width() {
            return this.width;
        }

        public boolean[] middleSides() {
            return this.middleSides;
        }

        public boolean[] pipeDirections() {
            return this.pipeDirections;
        }

    }

}
