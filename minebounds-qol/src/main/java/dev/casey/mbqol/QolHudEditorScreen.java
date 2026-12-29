package dev.casey.mbqol;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Drag the HUD elements to position them. Local display state only. */
public final class QolHudEditorScreen extends Screen {
    private final Screen parent;
    private int dragTarget = -1; // 0 = main HUD, 1 = elder mines HUD
    private int grabDx, grabDy;

    public QolHudEditorScreen(Screen parent) {
        super(Component.literal("HUD Editor"));
        this.parent = parent;
    }

    @Override
    public boolean isPauseScreen() {
        return true;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g) {
        // Keep the world and the real HUDs visible while positioning them.
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        super.extractRenderState(g);
        int[] b = QolHud.bounds();
        int[] e = ElderHud.bounds();
        String hint = b == null && e == null
                ? "Enable a HUD to position it - Esc to go back"
                : "Drag a highlighted HUD to move it - Esc to finish";
        g.centeredText(font, hint, width / 2, 8, 0xFFFFFFFF);
        outline(g, b, QolTheme.accent(0.0));
        outline(g, e, QolTheme.accent(0.5));
    }

    private static void outline(GuiGraphicsExtractor g, int[] r, int col) {
        if (r == null) return;
        g.fill(r[0] - 1, r[1] - 1, r[0] + r[2] + 1, r[1], col);
        g.fill(r[0] - 1, r[1] + r[3], r[0] + r[2] + 1, r[1] + r[3] + 1, col);
        g.fill(r[0] - 1, r[1] - 1, r[0], r[1] + r[3] + 1, col);
        g.fill(r[0] + r[2], r[1] - 1, r[0] + r[2] + 1, r[1] + r[3] + 1, col);
    }

    private static boolean hit(int[] r, MouseButtonEvent ev) {
        return r != null && ev.x() >= r[0] && ev.x() <= r[0] + r[2]
                && ev.y() >= r[1] && ev.y() <= r[1] + r[3];
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent ev, boolean doubleClick) {
        if (ev.isLeftMouse()) {
            QolConfig c = QolConfig.get();
            // Elder HUD first: if the two overlap, the smaller (elder) one is on top.
            if (hit(ElderHud.bounds(), ev)) {
                dragTarget = 1;
                grabDx = (int) ev.x() - c.elderHudX;
                grabDy = (int) ev.y() - c.elderHudY;
                return true;
            }
            if (hit(QolHud.bounds(), ev)) {
                dragTarget = 0;
                grabDx = (int) ev.x() - c.hudX;
                grabDy = (int) ev.y() - c.hudY;
                return true;
            }
        }
        return super.mouseClicked(ev, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent ev, double dragX, double dragY) {
        if (dragTarget >= 0) {
            QolConfig c = QolConfig.get();
            int[] r = dragTarget == 1 ? ElderHud.bounds() : QolHud.bounds();
            int w = r == null ? 0 : r[2], h = r == null ? 0 : r[3];
            int nx = (int) Math.round(ev.x()) - grabDx;
            int ny = (int) Math.round(ev.y()) - grabDy;
            nx = Math.max(0, Math.min(Math.max(0, width - w), nx));
            ny = Math.max(0, Math.min(Math.max(0, height - h), ny));
            if (dragTarget == 1) {
                c.elderHudX = nx;
                c.elderHudY = ny;
            } else {
                c.hudX = nx;
                c.hudY = ny;
            }
            return true;
        }
        return super.mouseDragged(ev, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent ev) {
        if (dragTarget >= 0) {
            dragTarget = -1;
            QolConfig.save();
            return true;
        }
        return super.mouseReleased(ev);
    }

    @Override
    public void onClose() {
        QolConfig.save();
        minecraft.gui.setScreen(parent);
    }
}
