#version 330

uniform sampler2D Mask;
in vec2 texCoord;
out vec4 fragColor;

void main() {
    ivec2 size = textureSize(Mask, 0);
    ivec2 tileCount = (size + 7) / 8;
    ivec2 start = clamp(ivec2(texCoord * vec2(tileCount)), ivec2(0), tileCount - 1) * 8;
    ivec2 end = min(start + 8, size);
    for (int y = start.y; y < end.y; ++y) {
        for (int x = start.x; x < end.x; ++x) {
            float code = texelFetch(Mask, ivec2(x, y), 0).a;
            if (code > 0.0 && code < 0.5) {
                fragColor = vec4(1.0);
                return;
            }
        }
    }
    fragColor = vec4(0.0);
}
