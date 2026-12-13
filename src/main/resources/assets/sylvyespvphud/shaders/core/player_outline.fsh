#version 330

uniform sampler2D Mask;
uniform sampler2D MaskDepth;
uniform sampler2D Tiles;
layout(std140) uniform OutlineSettings {
    ivec4 OutlineRadius;
};

in vec2 texCoord;
out vec4 fragColor;

void main() {
    ivec2 size = textureSize(Mask, 0);
    ivec2 pixel = clamp(ivec2(texCoord * vec2(size)), ivec2(0), size - 1);
    int center = int(round(texelFetch(Mask, pixel, 0).a * 255.0));
    if (center >= 129) {
        fragColor = vec4(1.0, 1.0, 1.0, float(center - 128) * 0.0085);
        return;
    }
    int maxRadius = OutlineRadius.x;
    if (center > 0 || maxRadius == 0) discard;
    if (maxRadius > 4) {
        ivec2 start = max(pixel - maxRadius, ivec2(0)) / 8;
        ivec2 end = min(pixel + maxRadius, size - 1) / 8;
        bool covered = false;
        for (int y = start.y; y <= end.y && !covered; ++y)
            for (int x = start.x; x <= end.x && !covered; ++x)
                covered = texelFetch(Tiles, ivec2(x, y), 0).r > 0.5;
        if (!covered) discard;
    }
    // Empty mask pixels retain the original scene depth.
    float sceneDepth = texelFetch(MaskDepth, pixel, 0).r;
    vec4 result = vec4(0.0);
    for (int y = -maxRadius; y <= maxRadius; ++y) {
        for (int x = -maxRadius; x <= maxRadius; ++x) {
            ivec2 offset = ivec2(x, y);
            ivec2 neighbor = pixel + offset;
            if (any(lessThan(neighbor, ivec2(0))) || any(greaterThanEqual(neighbor, size))) continue;
            vec4 sampleColor = texelFetch(Mask, neighbor, 0);
            int radius = int(round(sampleColor.a * 255.0));
            if (radius == 0 || radius >= 129 || max(abs(x), abs(y)) > radius) continue;
            float alpha = 1.0 - smoothstep(max(1.0, float(radius) - 1.0), float(radius) + 0.5, length(vec2(offset)));
            if (alpha <= result.a) continue;
            float playerDepth = texelFetch(MaskDepth, neighbor, 0).r;
            // Minecraft 26.2 uses reversed depth: larger values are closer to the camera.
            // No depth tolerance here: never expand an edge over a nearer occluder.
            if (playerDepth < sceneDepth) continue;
            result = vec4(sampleColor.rgb, alpha);
        }
    }
    if (result.a == 0.0) discard;
    fragColor = result;
}
