package dev.sylvyespvphud;

/** Effect settings belong to profiles. The color field is read for legacy list migration. */
public record PlayerOutlineConfig(boolean enabled, Mode mode, int color, int outlineThickness,
                                  Integer glowIntensity, Integer colorIntensity, Boolean shaderGlow, Boolean shaderColor,
                                  Boolean outlineEnabled, Boolean shaderEnabled) {
    public static final int DEFAULT_THICKNESS = 2;
    public static final int MAX_THICKNESS = 4;
    public enum Mode { VANILLA_GLOW, SHADER }
    public PlayerOutlineConfig {
        // Compact profiles merge into current defaults before deserialization.
        outlineEnabled = mode != null ? mode == Mode.VANILLA_GLOW : outlineEnabled == null || outlineEnabled;
        shaderEnabled = mode != null ? mode == Mode.SHADER : Boolean.TRUE.equals(shaderEnabled);
        mode = null;
        color = Math.clamp(color, 0, 0xffffff);
        outlineThickness = outlineThickness == 0 ? DEFAULT_THICKNESS : Math.clamp(outlineThickness, 1, MAX_THICKNESS);
        glowIntensity = shaderGlow != null ? (shaderGlow ? 100 : 0) : percent(glowIntensity, 0);
        colorIntensity = shaderColor != null ? (shaderColor ? 100 : 0) : percent(colorIntensity, 100);
        shaderGlow = null;
        shaderColor = null;
    }
    private static int percent(Integer value, int fallback) {
        return value == null ? fallback : Math.clamp(value, 0, 100);
    }
    public PlayerOutlineConfig(boolean enabled, boolean outline, boolean shader, int color, int outlineThickness,
                               int glowIntensity, int colorIntensity) {
        this(enabled, null, color, outlineThickness, glowIntensity, colorIntensity, null, null, outline, shader);
    }
    public static PlayerOutlineConfig defaults() {
        return new PlayerOutlineConfig(true, true, false, 0x55ff55, DEFAULT_THICKNESS, 0, 100);
    }
    public PlayerOutlineConfig withEnabled(boolean value) {
        return new PlayerOutlineConfig(value, outlineEnabled, shaderEnabled, color, outlineThickness, glowIntensity, colorIntensity);
    }
    public int tint(int listColor) {
        int result = 0xff000000;
        for (int shift = 16; shift >= 0; shift -= 8) {
            int channel = listColor >> shift & 255;
            result |= ((255 * (100 - colorIntensity) + channel * colorIntensity + 50) / 100) << shift;
        }
        return result;
    }
    public int outlineRadius(double projectedHeight) {
        return (int)Math.clamp(Math.round(projectedHeight * outlineThickness / 100.0), outlineThickness, 16);
    }
    public static int multiply(int original, int tint) {
        if (tint == -1) return original;
        int result = original & 0xff000000;
        for (int shift = 16; shift >= 0; shift -= 8)
            result |= (((original >> shift) & 255) * ((tint >> shift) & 255) / 255) << shift;
        return result;
    }
}
