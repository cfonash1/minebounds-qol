package dev.casey.mbqol;

/** Color helpers for the HUD and menu: static color or animated Razer-Chroma-style rainbow. */
public final class QolTheme {
    private QolTheme() { }

    public static boolean chroma() {
        return "chroma".equalsIgnoreCase(QolConfig.get().colorMode);
    }

    /** Opaque color for a hue in [0,1) at full saturation. */
    public static int hsb(double hue, float brightness) {
        hue -= Math.floor(hue);
        return 0xFF000000 | java.awt.Color.HSBtoRGB((float) hue, 1.0f, brightness);
    }

    /** Text color for HUD line {@code line} at time {@code seconds}. */
    public static int lineColor(int line, double seconds) {
        QolConfig c = QolConfig.get();
        if (!chroma()) return 0xFF000000 | (c.color & 0xFFFFFF);
        double hue = seconds * c.chromaSpeed + line * c.chromaSpread;
        float b = (float) Math.max(0.25, Math.min(1.0, c.chromaBrightness));
        return hsb(hue, b);
    }

    /** Accent color for menu highlights/toggles; offset shifts the hue in chroma mode. */
    public static int accent(double offset) {
        QolConfig c = QolConfig.get();
        if (!chroma()) return 0xFF000000 | (c.color & 0xFFFFFF);
        return hsb(System.nanoTime() / 1e9 * c.chromaSpeed + offset, 1.0f);
    }

    public static int withAlpha(int argb, int alpha) {
        return (argb & 0x00FFFFFF) | (Math.max(0, Math.min(255, alpha)) << 24);
    }
}
