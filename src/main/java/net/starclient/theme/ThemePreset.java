package net.starclient.theme;

/**
 * Built-in OneClient-inspired UI & HUD style presets for Star Client's Theme Engine.
 */
public enum ThemePreset {
    GLASSMORPHIC(
            "Glassmorphic", "Slate", "Sky Blue", "Glass",
            6, 80, 50, true, false, 1.5, "vanilla", 10.0,
            0xFF0F172A, 0xFF38BDF8
    ),
    MINIMALIST(
            "Minimalist", "Charcoal", "Sky Blue", "Flat Minimal",
            2, 85, 30, false, false, 1.5, "roboto", 10.0,
            0xFF18181B, 0xFF38BDF8
    ),
    OLED_BLACK(
            "OLED Black", "OLED Black", "Cyan", "Glass",
            5, 95, 55, false, false, 1.5, "roboto", 10.0,
            0xFF000000, 0xFF22D3EE
    ),
    VANILLA_PLUS(
            "Vanilla+", "Near Black", "Yellow", "Classic Box",
            0, 80, 65, false, false, 1.5, "vanilla", 10.0,
            0xFF09090B, 0xFFFACC15
    ),
    CYBER(
            "Cyber", "Deep Purple", "Pink", "Pill",
            8, 82, 85, true, true, 1.8, "bai_jamjuree", 10.0,
            0xFF14102A, 0xFFF472B6
    );

    public final String displayName;
    public final String bgColorName;
    public final String accentColorName;
    public final String hudStyle;
    public final int cornerRadius;
    public final int hudBgOpacity;
    public final int hudBorderOpacity;
    public final boolean hudDropShadow;
    public final boolean chromaAccent;
    public final double chromaSpeed;
    public final String fontId;
    public final double fontSize;
    public final int previewBg;
    public final int previewAccent;

    ThemePreset(String displayName, String bgColorName, String accentColorName, String hudStyle,
                int cornerRadius, int hudBgOpacity, int hudBorderOpacity,
                boolean hudDropShadow, boolean chromaAccent, double chromaSpeed,
                String fontId, double fontSize, int previewBg, int previewAccent) {
        this.displayName = displayName;
        this.bgColorName = bgColorName;
        this.accentColorName = accentColorName;
        this.hudStyle = hudStyle;
        this.cornerRadius = cornerRadius;
        this.hudBgOpacity = hudBgOpacity;
        this.hudBorderOpacity = hudBorderOpacity;
        this.hudDropShadow = hudDropShadow;
        this.chromaAccent = chromaAccent;
        this.chromaSpeed = chromaSpeed;
        this.fontId = fontId;
        this.fontSize = fontSize;
        this.previewBg = previewBg;
        this.previewAccent = previewAccent;
    }

    public static ThemePreset byName(String name) {
        if (name == null) {
            return null;
        }
        for (ThemePreset p : values()) {
            if (p.displayName.equalsIgnoreCase(name)) {
                return p;
            }
        }
        return null;
    }
}
