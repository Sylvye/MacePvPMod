package dev.sylvyespvphud;

import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.*;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.*;
import dev.sylvyespvphud.mixin.PlayerOutlinePipelinesAccessor;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.*;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import org.joml.Vector4f;

/** Isolated, depth-tested silhouette pass. Never changes Minecraft's native outline targets. */
public final class PlayerOutlineRenderer {
    private record Geometry(RenderType source, Consumer<VertexConsumer> draw) {}
    private record Draw(PreparedRenderType type, StagedVertexBuffer.Draw vertices) {}
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("sylvyespvphud");
    private static final List<Geometry> geometry = new ArrayList<>();
    private static TextureTarget mask;
    private static final OutputTarget OUTPUT = new OutputTarget("Player Outlines", () -> mask);
    private static final RenderPipeline MASK_CULL = maskPipeline(true);
    private static final RenderPipeline MASK_NO_CULL = maskPipeline(false);
    private static final RenderPipeline COMPOSITE = PlayerOutlinePipelinesAccessor.sylvyespvphud$register(RenderPipeline.builder()
            .withLocation(id("pipeline/player_outline_composite"))
            .withVertexShader("core/screenquad").withFragmentShader(id("core/player_outline"))
            .withBindGroupLayout(BindGroupLayout.builder().withSampler("Mask").withSampler("MaskDepth").withSampler("SceneDepth").build())
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT)).withCull(false)
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES).build());
    private static StagedVertexBuffer buffer;
    private static boolean collecting, failed;
    // Scoped only while one entity submits its geometry, and restored even if submission throws.
    private static int captureColor;
    private PlayerOutlineRenderer() {}
    private static Identifier id(String path) { return Identifier.fromNamespaceAndPath("sylvyespvphud", path); }
    private static RenderPipeline maskPipeline(boolean cull) {
        var source = cull ? RenderPipelines.OUTLINE_CULL : RenderPipelines.OUTLINE_NO_CULL;
        var builder = RenderPipeline.builder().withLocation(id("pipeline/player_outline_mask" + (cull ? "_cull" : "")))
                .withVertexShader(source.getVertexShader()).withFragmentShader(source.getFragmentShader())
                .withVertexBinding(0, source.getVertexFormatBinding(0)).withPrimitiveTopology(source.getPrimitiveTopology())
                .withCull(cull).withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, true));
        source.getBindGroupLayouts().forEach(builder::withBindGroupLayout);
        return PlayerOutlinePipelinesAccessor.sylvyespvphud$register(builder.build());
    }
    /** Eagerly register pipelines before Minecraft's first shader resource reload. */
    public static void initialize() {}
    public static void beginFrame() {
        geometry.clear();captureColor = 0;
        collecting = !failed && (ItemHighlights.collectingOutlines() || (PlayerOutlines.config().enabled()
                && PlayerOutlines.config().mode() == PlayerOutlineConfig.Mode.VANILLA_GLOW));
    }
    public static int push(EntityRenderState state) {
        int previous = captureColor;
        captureColor = collecting ? ((PlayerOutlineState)state).sylvyespvphud$outline() : 0;
        return previous;
    }
    public static void pop(int previous) { captureColor = previous; }
    private static RenderType textureSource(RenderType type) {
        return type.isOutline() ? type : type.outline().orElse(null);
    }
    public static <S> void model(Model<? super S> model, S state, PoseStack pose, RenderType type, TextureAtlasSprite sprite) {
        if (captureColor == 0) return;
        RenderType texture = textureSource(type);
        if (texture == null) return; // Do not duplicate glint, shadows, or other non-silhouette layers.
        var copy = pose.last().copy();int color = captureColor;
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
        groups.forEach((texture, group) -> geometry.add(new Geometry(texture, vertices -> {
            var instance = new QuadInstance();instance.setColor(color);
            for (var quad : group) vertices.putBakedQuad(copy, quad, instance);
        })));
    }
    public static void block(PoseStack pose, RenderType type, List<BlockStateModelPart> parts) {
        if (captureColor == 0) return;
        RenderType texture = textureSource(type);
        if (texture == null) return;
        var copy = pose.last().copy();int color = captureColor;
        geometry.add(new Geometry(type, vertices -> {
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
        collecting = false;captureColor = 0;
        if (geometry.isEmpty() || failed) return;
        try {
            var main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
            if (mask == null) mask = new TextureTarget("Player Outlines mask", main.width, main.height, true, GpuFormat.RGBA8_UNORM);
            else if (mask.width != main.width || mask.height != main.height) mask.resize(main.width, main.height);
            if (buffer == null) buffer = new StagedVertexBuffer(() -> "Player Outlines", 262144);
            var encoder = RenderSystem.getDevice().createCommandEncoder();
            encoder.clearColorTexture(mask.getColorTexture(), new Vector4f(0f));
            // Includes terrain and other entities, so hidden player fragments never enter the mask.
            mask.copyDepthFrom(main);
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
            // A second depth check on the expanded border prevents glow bleeding over nearer walls.
            try (var pass = encoder.createRenderPass(() -> "Player Outlines composite", main.getColorTextureView(), Optional.empty())) {
                pass.setPipeline(COMPOSITE);
                var sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
                pass.bindTexture("Mask", mask.getColorTextureView(), sampler);
                pass.bindTexture("MaskDepth", mask.getDepthTextureView(), sampler);
                pass.bindTexture("SceneDepth", main.getDepthTextureView(), sampler);
                pass.draw(3, 1, 0, 0);
            }
        } catch (RuntimeException error) {
            failed = true;
            LOG.error("Player Outlines rendering disabled; resize or resource reload will retry. No through-wall fallback will be used", error);
        } finally {
            geometry.clear();
            if (buffer != null) buffer.endFrame();
        }
    }
    public static void reset() {
        collecting = false;captureColor = 0;geometry.clear();failed = false;
        if (mask != null) { mask.destroyBuffers();mask = null; }
        if (buffer != null) { buffer.close();buffer = null; }
    }
}
