package dev.sylvyespvphud;

import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.*;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.*;
import dev.sylvyespvphud.mixin.PlayerOutlinePipelinesAccessor;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.rendertype.*;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import org.joml.Vector4f;
import org.joml.Vector3f;
import org.lwjgl.system.MemoryStack;

/** Isolated, depth-tested silhouette pass. Never changes Minecraft's native outline targets. */
public final class PlayerOutlineRenderer {
    private record Geometry(RenderType source, Consumer<VertexConsumer> draw) {}
    private record Draw(PreparedRenderType type, StagedVertexBuffer.Draw vertices) {}
    private static final int ITEM_OUTLINE_RADIUS = 2;
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("sylvyespvphud");
    private static final List<Geometry> outlines = new ArrayList<>();
    private static final List<Geometry> glow = new ArrayList<>();
    private static TextureTarget mask, worldMask, previewMask, worldTiles, previewTiles;
    private static final OutputTarget OUTPUT = new OutputTarget("Player Outlines", () -> mask);
    private static final RenderPipeline MASK_CULL = maskPipeline(true);
    private static final RenderPipeline MASK_NO_CULL = maskPipeline(false);
    private static final RenderPipeline COMPOSITE = PlayerOutlinePipelinesAccessor.sylvyespvphud$register(RenderPipeline.builder()
            .withLocation(id("pipeline/player_outline_composite"))
            .withVertexShader("core/screenquad").withFragmentShader(id("core/player_outline"))
            .withBindGroupLayout(BindGroupLayout.builder().withSampler("Mask").withSampler("MaskDepth").withSampler("Tiles")
                    .withUniform("OutlineSettings", UniformType.UNIFORM_BUFFER).build())
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT)).withCull(false)
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES).build());
    private static final RenderPipeline TILE_COVERAGE = PlayerOutlinePipelinesAccessor.sylvyespvphud$register(RenderPipeline.builder()
            .withLocation(id("pipeline/player_outline_tiles"))
            .withVertexShader("core/screenquad").withFragmentShader(id("core/player_outline_tiles"))
            .withBindGroupLayout(BindGroupLayout.builder().withSampler("Mask").build())
            .withCull(false).withPrimitiveTopology(PrimitiveTopology.TRIANGLES).build());
    private static StagedVertexBuffer buffer;
    private static GpuBuffer outlineSettings;
    private static int frameRadius, uploadedRadius = -1;
    private static int previewRadius;
    private static boolean previewing;
    private static boolean previewFailed;
    private static boolean collecting, failed;
    // Scoped only while one entity submits its geometry, and restored even if submission throws.
    private static int captureColor;
    private PlayerOutlineRenderer() {}
    private static Identifier id(String path) { return Identifier.fromNamespaceAndPath("sylvyespvphud", path); }
    private static RenderPipeline maskPipeline(boolean cull) {
        var source = cull ? RenderPipelines.OUTLINE_CULL : RenderPipelines.OUTLINE_NO_CULL;
        var builder = RenderPipeline.builder().withLocation(id("pipeline/player_outline_mask" + (cull ? "_cull" : "")))
                .withVertexShader(source.getVertexShader()).withFragmentShader(id("core/player_outline_mask"))
                .withVertexBinding(0, source.getVertexFormatBinding(0)).withPrimitiveTopology(source.getPrimitiveTopology())
                .withCull(cull).withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, true));
        source.getBindGroupLayouts().forEach(builder::withBindGroupLayout);
        return PlayerOutlinePipelinesAccessor.sylvyespvphud$register(builder.build());
    }
    /** Eagerly register pipelines before Minecraft's first shader resource reload. */
    public static void initialize() {}
    public static void beginFrame() {
        var config = PlayerOutlines.config();
        begin(false, !failed && (ItemHighlights.collectingOutlines() || (config.enabled()
                && (config.outlineEnabled() || (config.shaderEnabled() && config.glowIntensity() > 0)))));
    }
    private static void begin(boolean preview, boolean collect) {
        outlines.clear();glow.clear();captureColor = 0;frameRadius = 0;
        previewing = preview;
        collecting = collect;
    }
    public static void beginPreview(int radius) {
        begin(true, !previewFailed);
        previewRadius = radius;
    }
    public static int push(EntityRenderState state, CameraRenderState camera) {
        int previous = captureColor;
        captureColor = collecting ? ((PlayerOutlineState)state).sylvyespvphud$outline() : 0;
        if (captureColor != 0) {
            int radius = ITEM_OUTLINE_RADIUS;
            if (previewing) radius = previewRadius;
            else if (state instanceof AvatarRenderState) radius = PlayerOutlines.config().outlineRadius(projectedHeight(state, camera));
            // Mask alpha carries the sample's radius, with zero reserved for empty pixels.
            captureColor = radius << 24 | (captureColor & 0xffffff);
            frameRadius = Math.max(frameRadius, radius);
        }
        return previous;
    }
    private static double projectedHeight(EntityRenderState state, CameraRenderState camera) {
        var relative = new Vector3f((float)(state.x - camera.pos.x), (float)(state.y - camera.pos.y), (float)(state.z - camera.pos.z));
        camera.viewRotationMatrix.transformDirection(relative);
        double depth = Math.max(.25, -relative.z);
        int height = Minecraft.getInstance().gameRenderer.mainRenderTarget().height;
        return height * Math.abs(camera.projectionMatrix.m11()) * state.boundingBoxHeight / (2 * depth);
    }
    public static void pop(int previous) { captureColor = previous; }
    private static RenderType textureSource(RenderType type) {
        return type.isOutline() ? type : type.outline().orElse(null);
    }
    public static <S> void model(Model<? super S> model, S state, PoseStack pose, RenderType type, TextureAtlasSprite sprite) {
        if (captureColor != 0) captureModel(outlines, model, state, pose, type, sprite, captureColor);
    }
    public static <S> void glowModel(Model<? super S> model, S state, PoseStack pose, RenderType type, TextureAtlasSprite sprite) {
        if (collecting && state instanceof PlayerOutlineState highlight && highlight.sylvyespvphud$glow() > 0) {
            // Codes 1–16 are outline radii. Codes 129–228 brighten only the covered fragment.
            int maskColor = (128 + highlight.sylvyespvphud$glow()) << 24 | 0xffffff;
            captureModel(glow, model, state, pose, type, sprite, maskColor);
        }
    }
    private static <S> void captureModel(List<Geometry> geometry, Model<? super S> model, S state, PoseStack pose, RenderType type,
                                         TextureAtlasSprite sprite, int color) {
        if (textureSource(type) == null) return;
        var copy = pose.last().copy();
        geometry.add(new Geometry(type, vertices -> {
            var stack = new PoseStack();stack.last().set(copy);
            model.setupAnim(state);
            model.renderToBuffer(stack, sprite == null ? vertices : sprite.wrap(vertices), 0xf000f0, 0, color);
        }));
    }
    public static void item(PoseStack pose, List<BakedQuad> quads) {
        if (captureColor == 0) return;
        var copy = pose.last().copy();int color = captureColor;
        // Group quads by their original texture/material; preserve holes in flat items and cutouts.
        var groups = new LinkedHashMap<RenderType, List<BakedQuad>>();
        for (var quad : quads) {
            RenderType texture = quad.materialInfo().itemRenderType();
            if (textureSource(texture) != null) groups.computeIfAbsent(texture, unused -> new ArrayList<>()).add(quad);
        }
        groups.forEach((texture, group) -> outlines.add(new Geometry(texture, vertices -> {
            var instance = new QuadInstance();instance.setColor(color);
            for (var quad : group) vertices.putBakedQuad(copy, quad, instance);
        })));
    }
    public static void block(PoseStack pose, RenderType type, List<BlockStateModelPart> parts) {
        if (captureColor == 0) return;
        RenderType texture = textureSource(type);
        if (texture == null) return;
        var copy = pose.last().copy();int color = captureColor;
        outlines.add(new Geometry(type, vertices -> {
            var instance = new QuadInstance();instance.setColor(color);
            for (var part : parts) {
                for (var quad : part.getQuads(null)) vertices.putBakedQuad(copy, quad, instance);
                for (var direction : Direction.values())
                    for (var quad : part.getQuads(direction)) vertices.putBakedQuad(copy, quad, instance);
            }
        }));
    }
    /** Called after world geometry finishes, while the world model-view transform is still active. */
    public static void render() {
        var main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        render(main.getColorTextureView(), main.getDepthTextureView());
    }
    public static void renderPreview() {
        var color = RenderSystem.outputColorTextureOverride;
        var depth = RenderSystem.outputDepthTextureOverride;
        RenderSystem.outputColorTextureOverride = null;
        RenderSystem.outputDepthTextureOverride = null;
        try {
            render(color, depth);
        } finally {
            previewing = false;
            RenderSystem.outputColorTextureOverride = color;
            RenderSystem.outputDepthTextureOverride = depth;
        }
    }
    private static TextureTarget target(TextureTarget current, String name, int width, int height, boolean depth) {
        if (current == null) return new TextureTarget(name, width, height, depth, GpuFormat.RGBA8_UNORM);
        if (current.width != width || current.height != height) current.resize(width, height);
        return current;
    }
    private static void render(GpuTextureView color, GpuTextureView depth) {
        collecting = false;captureColor = 0;
        if ((outlines.isEmpty() && glow.isEmpty()) || (failed && !previewing)) return;
        try {
            int width = color.getWidth(0), height = color.getHeight(0);
            if (previewing) mask = previewMask = target(previewMask, "Player Outlines preview mask", width, height, true);
            else mask = worldMask = target(worldMask, "Player Outlines mask", width, height, true);
            if (buffer == null) buffer = new StagedVertexBuffer(() -> "Player Outlines", 262144);
            // Each layer gets a fresh mask so skin brightness cannot replace an outline sample.
            if (!glow.isEmpty()) renderLayer(glow, 0, color, depth, width, height);
            if (!outlines.isEmpty()) renderLayer(outlines, frameRadius, color, depth, width, height);
        } catch (RuntimeException error) {
            if (previewing) previewFailed = true;
            else failed = true;
            LOG.error("Player Outlines {} rendering failed", previewing ? "preview" : "world", error);
        } finally {
            outlines.clear();
            glow.clear();
        }
    }
    private static void renderLayer(List<Geometry> geometry, int radius, GpuTextureView color, GpuTextureView depth,
                                    int width, int height) {
        try {
            var encoder = RenderSystem.getDevice().createCommandEncoder();
            encoder.clearColorTexture(mask.getColorTexture(), new Vector4f(0f));
            // Includes terrain and other entities, so hidden player fragments never enter the mask.
            encoder.copyTextureToTexture(depth.texture(), mask.getDepthTexture(), 0, 0, 0, 0, 0, width, height);
            var draws = new ArrayList<Draw>();
            for (var part : geometry) {
                var original = part.source().prepare();
                var prepared = new PreparedRenderType(original.pipeline().isCull() ? MASK_CULL : MASK_NO_CULL,
                        OUTPUT, original.dynamicTransforms(), original.scissorState(),
                        original.textures().stream().filter(t -> t.name().equals("Sampler0")).toList());
                var draw = buffer.appendDraw(RenderPipelines.OUTLINE_CULL.getVertexFormatBinding(0), PrimitiveTopology.QUADS);
                part.draw().accept(buffer.getVertexBuilder(draw));
                draws.add(new Draw(prepared, draw));
            }
            buffer.upload();
            for (var draw : draws) {
                var info = buffer.getExecuteInfo(draw.vertices());
                if (info != null) draw.type().drawFromBuffer(info);
            }
            if (outlineSettings == null) outlineSettings = RenderSystem.getDevice().createBuffer(
                    () -> "Player Outlines settings", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, 16);
            if (uploadedRadius != radius) {
                try (var stack = MemoryStack.stackPush()) {
                    var settings = Std140Builder.onStack(stack, 16).putIVec4(radius, 0, 0, 0).get();
                    encoder.writeToBuffer(outlineSettings.slice(), settings);
                }
                uploadedRadius = radius;
            }
            var sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
            GpuTextureView occupancy = mask.getColorTextureView();
            if (radius > 4) {
                int tileWidth = (width + 7) / 8, tileHeight = (height + 7) / 8;
                var tiles = previewing
                        ? (previewTiles = target(previewTiles, "Player Outlines preview tile coverage", tileWidth, tileHeight, false))
                        : (worldTiles = target(worldTiles, "Player Outlines tile coverage", tileWidth, tileHeight, false));
                occupancy = tiles.getColorTextureView();
                try (var pass = encoder.createRenderPass(() -> "Player Outlines tile coverage", occupancy, Optional.empty())) {
                    pass.setPipeline(TILE_COVERAGE);
                    pass.bindTexture("Mask", mask.getColorTextureView(), sampler);
                    pass.draw(3, 1, 0, 0);
                }
            }
            try (var pass = encoder.createRenderPass(() -> "Player Outlines composite", color, Optional.empty())) {
                pass.setPipeline(COMPOSITE);
                pass.setUniform("OutlineSettings", outlineSettings);
                pass.bindTexture("Mask", mask.getColorTextureView(), sampler);
                pass.bindTexture("MaskDepth", mask.getDepthTextureView(), sampler);
                pass.bindTexture("Tiles", occupancy, sampler);
                pass.draw(3, 1, 0, 0);
            }
        } finally {
            buffer.endFrame();
        }
    }
    public static void reset() {
        collecting = false;previewing = false;captureColor = 0;outlines.clear();glow.clear();failed = false;previewFailed = false;uploadedRadius = -1;
        if (worldMask != null) { worldMask.destroyBuffers();worldMask = null; }
        if (previewMask != null) { previewMask.destroyBuffers();previewMask = null; }
        if (worldTiles != null) { worldTiles.destroyBuffers();worldTiles = null; }
        if (previewTiles != null) { previewTiles.destroyBuffers();previewTiles = null; }
        mask = null;
        if (buffer != null) { buffer.close();buffer = null; }
        if (outlineSettings != null) { outlineSettings.close();outlineSettings = null; }
    }
}
