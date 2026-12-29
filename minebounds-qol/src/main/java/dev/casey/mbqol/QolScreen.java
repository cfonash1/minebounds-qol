package dev.casey.mbqol;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** Lunar-Client-style local settings menu: module toggles, theme, HUD layout. Local display state only. */
public final class QolScreen extends Screen {
    private static final int LEFT_W = 152;
    private static final int RIGHT_W = 188;
    private static final int GAP = 8;

    private static final String[] MODULE_LABELS = {
            "HUD", "Session timer", "UTC clock", "World time", "Restart window",
            "Rank progress", "Rank ETA", "XP bar", "Durability", "Ping", "Notes", "Debug log",
            "NPC locator"
    };
    private static final int[] SWATCHES = {
            0xFFFFFF, 0xFF4D4D, 0xFF9F1C, 0xFFE14D, 0x4DFF7C, 0x4DE8FF, 0x4D7CFF, 0xB44DFF, 0xFF4DC4
    };

    private static final int TEXT = 0xFFE0E0E8;
    private static final int MUTED = 0xFF8A8A99;
    private static final int CARD = 0xD014141C;
    private static final int CARD_BORDER = 0xFF2A2A36;
    private static final int TRACK = 0xFF2A2A34;

    private static final String[] TAB_LABELS = {"General", "Mines"};
    private static final int[] TAB_W = {62, 48};

    private final Screen parent;
    private int leftX, rightX, panelTop, panelH;
    private int tab, tabX0, tabX1, tabY;
    private int colorModeY, swatchY, bgToggleY, shadowToggleY, editBtnY, notesLabelY, notesY, locatorY;
    private final int[] sliderRowY = new int[3];
    private final int[] sliderX = new int[3];
    private final int[] sliderW = new int[3];
    private int dragSlider = -1;
    private EditBox notesBox;

    public QolScreen(Screen parent) {
        super(Component.literal("MB QoL"));
        this.parent = parent;
    }

    @Override
    public boolean isPauseScreen() {
        return true;
    }

    @Override
    protected void init() {
        int totalW = LEFT_W + GAP + RIGHT_W;
        leftX = Math.max(4, (width - totalW) / 2);
        rightX = leftX + LEFT_W + GAP;
        panelH = Math.min(height - 12, 226);
        panelTop = Math.max(0, (height - panelH) / 2);

        tabY = panelTop + 5;
        tabX0 = leftX + 8;
        tabX1 = tabX0 + TAB_W[0] + 4;

        int y = panelTop + 24;
        colorModeY = y; y += 18;
        swatchY = y; y += 16;
        sliderRowY[0] = y; y += 20;
        sliderRowY[1] = y; y += 20;
        bgToggleY = y; y += 17;
        sliderRowY[2] = y; y += 20;
        shadowToggleY = y; y += 17;
        editBtnY = y; y += 21;
        notesLabelY = y; y += 10;
        notesY = y;
        locatorY = notesY + 20;
        for (int i = 0; i < 3; i++) {
            sliderX[i] = rightX + 10;
            sliderW[i] = RIGHT_W - 20;
        }

        notesBox = new EditBox(font, rightX + 8, notesY, RIGHT_W - 16, 16, Component.literal("Notes"));
        notesBox.setMaxLength(300);
        notesBox.setValue(String.join("; ", QolConfig.get().notes));
        notesBox.setResponder(QolScreen::applyNotes);
        addRenderableWidget(notesBox);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g) {
        extractBlurredBackground(g);
        g.fill(0, 0, width, height, 0xB40A0A12);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        int mx = (int) g.mouseX();
        int my = (int) g.mouseY();
        QolConfig c = QolConfig.get();

        card(g, leftX, panelTop, LEFT_W, panelH);
        card(g, rightX, panelTop, RIGHT_W, panelH);
        for (int t = 0; t < TAB_LABELS.length; t++) {
            int tx = t == 0 ? tabX0 : tabX1, tw = TAB_W[t];
            boolean active = tab == t, hov = in(mx, my, tx, tabY, tw, 14);
            g.fill(tx, tabY, tx + tw, tabY + 14,
                    active ? QolTheme.withAlpha(QolTheme.accent(0.3), 0xCC) : (hov ? 0xFF3A3A46 : 0xFF2A2A34));
            frame(g, tx, tabY, tw, 14, QolTheme.accent(0.3));
            g.text(font, TAB_LABELS[t], tx + (tw - font.width(TAB_LABELS[t])) / 2, tabY + 3,
                    active ? 0xFFFFFFFF : TEXT, false);
        }
        g.text(font, "APPEARANCE", rightX + 10, panelTop + 8, QolTheme.accent(0.35), true);

        // Left pane: module toggles (General tab) or elder mine toggles (Mines tab)
        int rowH = leftRowH();
        int y = panelTop + 24;
        if (tab == 0) {
            for (int i = 0; i < MODULE_LABELS.length && y + rowH <= panelTop + panelH - 4; i++, y += rowH) {
                if (in(mx, my, leftX + 4, y, LEFT_W - 8, rowH)) {
                    g.fill(leftX + 4, y, leftX + LEFT_W - 4, y + rowH, 0x18FFFFFF);
                }
                g.text(font, MODULE_LABELS[i], leftX + 10, y + (rowH - font.lineHeight) / 2 + 1, TEXT, false);
                toggle(g, leftX + LEFT_W - 10 - 22, y + rowH / 2, moduleValue(c, i));
            }
        } else {
            for (int i = -1; i < ElderMines.MINES.length && y + rowH <= panelTop + panelH - 4; i++, y += rowH) {
                if (in(mx, my, leftX + 4, y, LEFT_W - 8, rowH)) {
                    g.fill(leftX + 4, y, leftX + LEFT_W - 4, y + rowH, 0x18FFFFFF);
                }
                String label = i < 0 ? "Elder mines HUD" : ElderMines.MINES[i].name;
                g.text(font, label, leftX + 10, y + (rowH - font.lineHeight) / 2 + 1, TEXT, false);
                toggle(g, leftX + LEFT_W - 10 - 22, y + rowH / 2, i < 0 ? c.showElderMines : c.elderEnabled(i));
            }
        }

        // Right pane: color mode chip
        boolean chroma = QolTheme.chroma();
        int cx = chipX(), cy = colorModeY - 3;
        g.text(font, "Color mode", rightX + 10, colorModeY, TEXT, false);
        boolean chipHover = in(mx, my, cx, cy, 54, 14);
        g.fill(cx, cy, cx + 54, cy + 14, chroma ? QolTheme.withAlpha(QolTheme.accent(0.3), 0xCC) : (chipHover ? 0xFF3A3A46 : 0xFF2A2A34));
        frame(g, cx, cy, 54, 14, QolTheme.accent(0.3));
        String modeText = chroma ? "Chroma" : "Static";
        g.text(font, modeText, cx + (54 - font.width(modeText)) / 2, cy + 3, 0xFFFFFFFF, false);

        // Color swatches
        int sel = c.color & 0xFFFFFF;
        for (int i = 0; i < SWATCHES.length; i++) {
            int sx = rightX + 10 + i * 16, sy = swatchY + 2;
            g.fill(sx, sy, sx + 10, sy + 10, 0xFF000000 | SWATCHES[i]);
            if (!chroma && sel == SWATCHES[i]) {
                frame(g, sx - 1, sy - 1, 12, 12, 0xFFFFFFFF);
            }
        }

        // Sliders
        drawSlider(g, 0, "Chroma speed", String.format("%.2f/s", c.chromaSpeed),
                (c.chromaSpeed - 0.02) / 0.58);
        drawSlider(g, 1, "Chroma spread", String.format("%.2f", c.chromaSpread),
                c.chromaSpread / 0.25);
        drawToggleRow(g, mx, my, rightX + 4, bgToggleY, RIGHT_W - 8, "Background", c.hudBackground);
        drawSlider(g, 2, "BG opacity", ((c.hudBackgroundColor >>> 24) & 0xFF) * 100 / 255 + "%",
                ((c.hudBackgroundColor >>> 24) & 0xFF) / 255.0);
        drawToggleRow(g, mx, my, rightX + 4, shadowToggleY, RIGHT_W - 8, "Text shadow", c.hudShadow);

        // Edit HUD position button
        int bx = rightX + 8, by = editBtnY, bw = RIGHT_W - 16, bh = 17;
        boolean hover = in(mx, my, bx, by, bw, bh);
        g.fill(bx, by, bx + bw, by + bh, hover ? 0xFF32323E : 0xFF24242E);
        frame(g, bx, by, bw, bh, QolTheme.accent(0.5));
        String btn = "Edit HUD position";
        g.text(font, btn, bx + (bw - font.width(btn)) / 2, by + 5, 0xFFFFFFFF, false);

        g.text(font, "Notes (separated by ;)", rightX + 10, notesLabelY, MUTED, false);

        // NPC target selector (cycles through configured static locators)
        QolConfig.Locator cur = c.currentLocator();
        String tname = cur == null || cur.name == null || cur.name.isEmpty() ? "None" : cur.name;
        if (tname.length() > 14) tname = tname.substring(0, 13) + ".";
        int lx = locatorChipX();
        boolean locHover = in(mx, my, lx, locatorY, 96, 14);
        g.text(font, "NPC target", rightX + 10, locatorY + 3, TEXT, false);
        g.fill(lx, locatorY, lx + 96, locatorY + 14, locHover ? 0xFF3A3A46 : 0xFF2A2A34);
        frame(g, lx, locatorY, 96, 14, QolTheme.accent(0.3));
        g.text(font, tname, lx + (96 - font.width(tname)) / 2, locatorY + 3, 0xFFFFFFFF, false);

        super.extractRenderState(g); // draws the notes EditBox on top
    }

    private void drawSlider(GuiGraphicsExtractor g, int idx, String label, String value, double frac) {
        int x = sliderX[idx], y = sliderRowY[idx], w = sliderW[idx];
        frac = Math.max(0.0, Math.min(1.0, frac));
        g.text(font, label, x, y, TEXT, false);
        g.text(font, value, x + w - font.width(value), y, QolTheme.accent(0.8), false);
        int ty = y + 11;
        g.fill(x, ty, x + w, ty + 4, TRACK);
        int fw = (int) Math.round((w - 1) * frac);
        g.fill(x, ty, x + fw, ty + 4, QolTheme.accent(0.6));
        int kx = x + fw;
        g.fill(kx - 1, ty - 2, kx + 5, ty + 6, 0xFFFFFFFF);
    }

    private void drawToggleRow(GuiGraphicsExtractor g, int mx, int my, int x, int y, int w,
                               String label, boolean on) {
        if (in(mx, my, x, y, w, 16)) g.fill(x, y, x + w, y + 16, 0x18FFFFFF);
        g.text(font, label, x + 6, y + 4, TEXT, false);
        toggle(g, x + w - 6 - 22, y + 8, on);
    }

    private void toggle(GuiGraphicsExtractor g, int x, int cy, boolean on) {
        int y = cy - 5;
        g.fill(x, y, x + 22, y + 10, on ? QolTheme.accent(0.25) : 0xFF3A3A46);
        int kx = on ? x + 22 - 9 : x + 1;
        g.fill(kx, y + 1, kx + 8, y + 9, 0xFFFFFFFF);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent ev, boolean doubleClick) {
        if (super.mouseClicked(ev, doubleClick)) return true;
        clearFocus();
        if (!ev.isLeftMouse()) return false;
        int mx = (int) ev.x(), my = (int) ev.y();
        QolConfig c = QolConfig.get();

        if (in(mx, my, tabX0, tabY, TAB_W[0], 14)) { tab = 0; return true; }
        if (in(mx, my, tabX1, tabY, TAB_W[1], 14)) { tab = 1; return true; }

        int rowH = leftRowH();
        int y = panelTop + 24;
        if (tab == 0) {
            for (int i = 0; i < MODULE_LABELS.length && y + rowH <= panelTop + panelH - 4; i++, y += rowH) {
                if (in(mx, my, leftX + 4, y, LEFT_W - 8, rowH)) {
                    toggleModule(c, i);
                    QolConfig.save();
                    return true;
                }
            }
        } else {
            for (int i = -1; i < ElderMines.MINES.length && y + rowH <= panelTop + panelH - 4; i++, y += rowH) {
                if (in(mx, my, leftX + 4, y, LEFT_W - 8, rowH)) {
                    if (i < 0) c.showElderMines ^= true; else c.toggleElder(i);
                    QolConfig.save();
                    return true;
                }
            }
        }
        if (in(mx, my, chipX(), colorModeY - 3, 54, 14)) {
            c.colorMode = QolTheme.chroma() ? "static" : "chroma";
            QolConfig.save();
            return true;
        }
        for (int i = 0; i < SWATCHES.length; i++) {
            if (in(mx, my, rightX + 10 + i * 16, swatchY + 2, 10, 10)) {
                c.color = 0xFF000000 | SWATCHES[i];
                c.colorMode = "static";
                QolConfig.save();
                return true;
            }
        }
        for (int s = 0; s < 3; s++) {
            if (in(mx, my, sliderX[s], sliderRowY[s] + 7, sliderW[s], 11)) {
                dragSlider = s;
                updateSlider(mx);
                return true;
            }
        }
        if (in(mx, my, rightX + 4, bgToggleY, RIGHT_W - 8, 16)) {
            c.hudBackground ^= true;
            QolConfig.save();
            return true;
        }
        if (in(mx, my, rightX + 4, shadowToggleY, RIGHT_W - 8, 16)) {
            c.hudShadow ^= true;
            QolConfig.save();
            return true;
        }
        if (in(mx, my, locatorChipX(), locatorY, 96, 14)) {
            c.cycleLocator();
            QolConfig.save();
            return true;
        }
        if (in(mx, my, rightX + 8, editBtnY, RIGHT_W - 16, 17)) {
            if (notesBox != null) applyNotes(notesBox.getValue());
            QolConfig.save();
            minecraft.gui.setScreen(new QolHudEditorScreen(this));
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent ev, double dragX, double dragY) {
        if (dragSlider >= 0) {
            updateSlider((int) ev.x());
            return true;
        }
        return super.mouseDragged(ev, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent ev) {
        if (dragSlider >= 0) {
            dragSlider = -1;
            QolConfig.save();
            return true;
        }
        return super.mouseReleased(ev);
    }

    private void updateSlider(int mx) {
        if (dragSlider < 0) return;
        QolConfig c = QolConfig.get();
        double t = (mx - sliderX[dragSlider]) / (double) Math.max(1, sliderW[dragSlider] - 1);
        t = Math.max(0.0, Math.min(1.0, t));
        switch (dragSlider) {
            case 0 -> c.chromaSpeed = 0.02 + t * 0.58;
            case 1 -> c.chromaSpread = t * 0.25;
            case 2 -> c.hudBackgroundColor = QolTheme.withAlpha(c.hudBackgroundColor, (int) Math.round(t * 255));
            default -> { }
        }
    }

    @Override
    public void onClose() {
        if (notesBox != null) applyNotes(notesBox.getValue());
        QolConfig.save();
        minecraft.gui.setScreen(parent);
    }

    private static void applyNotes(String s) {
        List<String> out = new ArrayList<>();
        for (String part : s.split(";")) {
            String t = part.trim();
            if (!t.isEmpty()) out.add(t);
        }
        QolConfig.get().notes = out;
    }

    private int leftRowH() {
        return Math.max(11, Math.min(16, (panelH - 30) / MODULE_LABELS.length));
    }

    private int chipX() {
        return rightX + RIGHT_W - 10 - 54;
    }

    private int locatorChipX() {
        return rightX + RIGHT_W - 10 - 96;
    }

    private static boolean in(int x, int y, int rx, int ry, int rw, int rh) {
        return x >= rx && x < rx + rw && y >= ry && y < ry + rh;
    }

    private static void frame(GuiGraphicsExtractor g, int x, int y, int w, int h, int col) {
        g.fill(x, y, x + w, y + 1, col);
        g.fill(x, y + h - 1, x + w, y + h, col);
        g.fill(x, y + 1, x + 1, y + h - 1, col);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, col);
    }

    private static void card(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, CARD);
        frame(g, x, y, w, h, CARD_BORDER);
    }

    private static boolean moduleValue(QolConfig c, int i) {
        return switch (i) {
            case 0 -> c.hudEnabled;
            case 1 -> c.showSessionTimer;
            case 2 -> c.showUtcClock;
            case 3 -> c.showDayNight;
            case 4 -> c.showRestartWindow;
            case 5 -> c.showRankProgress;
            case 6 -> c.showRankEta;
            case 7 -> c.showVanillaXpPercent;
            case 8 -> c.showDurability;
            case 9 -> c.showPing;
            case 10 -> c.showNotes;
            case 12 -> c.showLocator;
            default -> c.debugMessages;
        };
    }

    private static void toggleModule(QolConfig c, int i) {
        switch (i) {
            case 0 -> c.hudEnabled ^= true;
            case 1 -> c.showSessionTimer ^= true;
            case 2 -> c.showUtcClock ^= true;
            case 3 -> c.showDayNight ^= true;
            case 4 -> c.showRestartWindow ^= true;
            case 5 -> c.showRankProgress ^= true;
            case 6 -> c.showRankEta ^= true;
            case 7 -> c.showVanillaXpPercent ^= true;
            case 8 -> c.showDurability ^= true;
            case 9 -> c.showPing ^= true;
            case 10 -> c.showNotes ^= true;
            case 11 -> c.debugMessages ^= true;
            case 12 -> c.showLocator ^= true;
            default -> { }
        }
    }
}
