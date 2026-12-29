package dev.casey.mbqol;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;

/** Separate HUD element (own position) showing Elder Mine open/closed timers. Display-only. */
public final class ElderHud {
    private static final int OPEN_COLOR = 0xFF55FF88;
    private static boolean visible;
    private static int lastX, lastY, lastW, lastH;

    /** Screen-space rect [x, y, w, h] of the drawn element, or null if hidden. */
    public static int[] bounds() {
        return visible ? new int[]{lastX, lastY, lastW, lastH} : null;
    }

    // Called every frame by the HUD element registered in MbQolClient.
    public static void draw(GuiGraphicsExtractor g) {
        QolConfig c = QolConfig.get();
        Minecraft mc = Minecraft.getInstance();
        if (!c.showElderMines || mc.gui.hud.isHidden() || mc.player == null) {
            visible = false;
            return;
        }

        long now = System.currentTimeMillis();
        List<String> lines = new ArrayList<>();
        List<Boolean> openFlags = new ArrayList<>();
        for (int i = 0; i < ElderMines.MINES.length; i++) {
            if (!c.elderEnabled(i)) continue;
            ElderMines.Mine m = ElderMines.MINES[i];
            boolean open = ElderMines.isOpen(m, now);
            lines.add(m.name + ": " + (open ? "open, closes in " : "opens in ")
                    + ElderMines.fmtRemaining(ElderMines.remainingMs(m, now)));
            openFlags.add(open);
        }
        if (lines.isEmpty()) {
            visible = false;
            return;
        }

        int w = 0;
        for (String s : lines) w = Math.max(w, mc.font.width(s));
        int lh = mc.font.lineHeight + 2;
        int textH = lines.size() * lh - 2;
        int pad = c.hudBackground ? Math.max(2, c.hudPadding) : 0;
        int top = c.elderHudY - pad - (c.hudBackground ? 1 : 0);
        if (c.hudBackground) {
            g.fill(c.elderHudX - pad, top, c.elderHudX + w + pad, c.elderHudY + textH + pad, c.hudBackgroundColor);
            g.fill(c.elderHudX - pad, top, c.elderHudX + w + pad, top + 1, QolTheme.accent(0.5));
        }
        double seconds = System.nanoTime() / 1e9;
        int y = c.elderHudY;
        for (int i = 0; i < lines.size(); i++) {
            int col = openFlags.get(i) ? OPEN_COLOR : QolTheme.lineColor(i, seconds);
            g.text(mc.font, lines.get(i), c.elderHudX, y, col, c.hudShadow);
            y += lh;
        }
        lastX = c.elderHudX - pad;
        lastY = top;
        lastW = w + 2 * pad;
        lastH = (c.elderHudY + textH + pad) - top;
        visible = true;
    }
}
