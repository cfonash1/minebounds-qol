package dev.casey.mbqol;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.world.item.ItemStack;

import java.time.Duration;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;

public final class QolHud {
    private static long joinedAtNanos = System.nanoTime();
    private static boolean visible;
    private static int lastX, lastY, lastW, lastH;

    public static void resetSession() {
        joinedAtNanos = System.nanoTime();
        ProgressTracker.reset();
    }

    /** Screen-space rect [x, y, w, h] of the drawn HUD, or null if hidden. */
    public static int[] bounds() {
        return visible ? new int[]{lastX, lastY, lastW, lastH} : null;
    }

    // Called every frame by the HUD element registered in MbQolClient.
    public static void draw(GuiGraphicsExtractor g) {
        QolConfig c = QolConfig.get();
        Minecraft mc = Minecraft.getInstance();
        if (!c.hudEnabled || mc.gui.hud.isHidden() || mc.player == null) {
            visible = false;
            return;
        }

        List<String> lines = new ArrayList<>();
        ZonedDateTime utc = ZonedDateTime.now(ZoneOffset.UTC);

        if (c.showSessionTimer) {
            Duration d = Duration.ofNanos(System.nanoTime() - joinedAtNanos);
            lines.add(String.format("Session %02d:%02d:%02d", d.toHours(), d.toMinutesPart(), d.toSecondsPart()));
        }
        if (c.showUtcClock) {
            lines.add(String.format("UTC %02d:%02d", utc.getHour(), utc.getMinute()));
        }
        if (c.showDayNight) {
            int h = utc.getHour();
            boolean day = (h >= 6 && h < 12) || h >= 18;
            lines.add("World time: " + (day ? "day" : "night") + " (approx.)");
        }
        if (c.showRestartWindow) {
            int h = utc.getHour();
            lines.add(h >= 6 && h < 11
                    ? "Restart window: open (06-11 UTC)"
                    : "Restart window: 06-11 UTC");
        }

        if (c.showRankProgress) {
            double p = ProgressTracker.percent();
            String level = ProgressTracker.pickaxeLevel();
            lines.add("Rank progress: " + (Double.isNaN(p) ? "--" : String.format("%.1f%%", p))
                    + (level.isEmpty() ? "" : " (Pickaxe " + level + ")"));
            if (c.showRankEta) {
                double eta = ProgressTracker.etaMinutes();
                lines.add("  ETA ~ " + (Double.isNaN(eta) ? "--" : fmtMinutes(eta)));
            }
        }
        if (c.showVanillaXpPercent) {
            lines.add(String.format("XP bar: %.0f%%", mc.player.experienceProgress * 100f));
        }
        if (c.showDurability) {
            ItemStack held = mc.player.getMainHandItem();
            if (held.isDamageableItem() && held.getMaxDamage() > 0) {
                int left = held.getMaxDamage() - held.getDamageValue();
                lines.add(String.format("Durability: %.0f%%", left * 100.0 / held.getMaxDamage()));
            }
        }
        if (c.showPing && mc.getConnection() != null) {
            PlayerInfo me = mc.getConnection().getPlayerInfo(mc.player.getUUID());
            if (me != null) lines.add("Ping: " + me.getLatency() + " ms"); // same number shown in Tab
        }
        if (c.showLocator) {
            QolConfig.Locator t = c.currentLocator();
            if (t != null) {
                double dx = t.x - mc.player.getX();
                double dy = t.y - mc.player.getY();
                double dz = t.z - mc.player.getZ();
                double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
                String name = t.name == null || t.name.isEmpty() ? "?" : t.name;
                lines.add(String.format("%s %s: %dm %s (%.0f, %.0f, %.0f)",
                        relArrow(mc.player.getYRot(), dx, dz), name, Math.round(dist),
                        compass(dx, dz), t.x, t.y, t.z));
            }
        }

        if (c.showNotes) {
            for (String n : c.notes) lines.add("- " + n);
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
        int top = c.hudY - pad - (c.hudBackground ? 1 : 0);
        if (c.hudBackground) {
            g.fill(c.hudX - pad, top, c.hudX + w + pad, c.hudY + textH + pad, c.hudBackgroundColor);
            g.fill(c.hudX - pad, top, c.hudX + w + pad, top + 1, QolTheme.accent(0.0));
        }
        double seconds = System.nanoTime() / 1e9;
        int y = c.hudY;
        for (int i = 0; i < lines.size(); i++) {
            g.text(mc.font, lines.get(i), c.hudX, y, QolTheme.lineColor(i, seconds), c.hudShadow);
            y += lh;
        }
        lastX = c.hudX - pad;
        lastY = top;
        lastW = w + 2 * pad;
        lastH = (c.hudY + textH + pad) - top;
        visible = true;
    }

    /** Arrow glyph pointing toward (dx, dz) relative to the player's facing (up = straight ahead). */
    private static String relArrow(float playerYaw, double dx, double dz) {
        if (dx == 0 && dz == 0) return "•";
        double targetYaw = Math.toDegrees(Math.atan2(dz, dx)) - 90.0; // MC yaw: 0=S, 90=W, -90=E
        double rel = targetYaw - playerYaw;
        rel = ((rel % 360) + 540) % 360 - 180; // normalize to [-180, 180)
        String[] arrows = {"↑", "↗", "→", "↘", "↓", "↙", "←", "↖"};
        return arrows[((int) Math.round(rel / 45.0) & 7)];
    }

    private static String compass(double dx, double dz) {
        if (dx == 0 && dz == 0) return "here";
        double deg = Math.toDegrees(Math.atan2(dx, -dz));
        if (deg < 0) deg += 360;
        String[] dirs = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};
        return dirs[(int) Math.round(deg / 45.0) % 8];
    }

    private static String fmtMinutes(double m) {
        long total = Math.round(m);
        return total >= 60 ? (total / 60) + "h " + (total % 60) + "m" : total + "m";
    }
}
