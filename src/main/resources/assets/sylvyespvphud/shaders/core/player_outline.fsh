#version 330

uniform sampler2D Mask;
uniform sampler2D MaskDepth;
uniform sampler2D SceneDepth;

in vec2 texCoord;
out vec4 fragColor;

void main() {
    ivec2 size = textureSize(Mask, 0);
    ivec2 pixel = clamp(ivec2(texCoord * vec2(size)), ivec2(0), size - 1);
    // An outline, not a solid fill. Mask alpha already excludes occluded fragments.
    if (texelFetch(Mask, pixel, 0).a > 0.0) discard;
    float sceneDepth = texelFetch(SceneDepth, pixel, 0).r;
    vec4 result = vec4(0.0);
    for (int y = -2; y <= 2; ++y) {
        for (int x = -2; x <= 2; ++x) {
            ivec2 neighbor = pixel + ivec2(x, y);
            if (any(lessThan(neighbor, ivec2(0))) || any(greaterThanEqual(neighbor, size))) continue;
            vec4 sampleColor = texelFetch(Mask, neighbor, 0);
            if (sampleColor.a == 0.0) continue;
            float playerDepth = texelFetch(MaskDepth, neighbor, 0).r;
            // Minecraft 26.2 uses reversed depth: larger values are closer to the camera.
            // No depth tolerance here: never expand an edge over a nearer occluder.
            if (playerDepth < sceneDepth) continue;
            float alpha = 1.0 - smoothstep(1.0, 2.5, length(vec2(x, y)));
            if (alpha > result.a) result = vec4(sampleColor.rgb, alpha);
        }
    }
    if (result.a == 0.0) discard;
    fragColor = result;
}
