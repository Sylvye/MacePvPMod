package dev.sylvyespvphud;

/** Appearance belongs to a profile; membership deliberately does not. */
public record PlayerOutlineConfig(boolean enabled, Mode mode, int color, double intensity) {
    public enum Mode {
        // Keep the stored enum name so existing profiles and shared profiles remain compatible.
        VANILLA_GLOW("Outline"), SHADER("Shader");
        private final String label;
        Mode(String label) { this.label = label; }
        public String label() { return label; }
        public Mode next() { return this == VANILLA_GLOW ? SHADER : VANILLA_GLOW; }
    }
    public static PlayerOutlineConfig defaults() { return new PlayerOutlineConfig(true, Mode.VANILLA_GLOW, 0x55ff55, .5); }
    public PlayerOutlineConfig validated() {
        return new PlayerOutlineConfig(enabled, mode == null ? Mode.VANILLA_GLOW : mode,
                Math.clamp(color, 0, 0xffffff), Double.isFinite(intensity) ? Math.clamp(intensity, 0, 1) : .5);
    }
    public PlayerOutlineConfig withEnabled(boolean value) { return new PlayerOutlineConfig(value, mode, color, intensity); }
    public int tint() {
        int result = 0xff000000;
        for (int shift = 16; shift >= 0; shift -= 8)
            result |= Math.round((float)(255 + (((color >> shift) & 255) - 255) * intensity)) << shift;
        return result;
    }
    public static int multiply(int original, int tint) {
        int result = original & 0xff000000;
        for (int shift = 16; shift >= 0; shift -= 8)
            result |= (((original >> shift) & 255) * ((tint >> shift) & 255) / 255) << shift;
        return result;
    }
}
