package dev.casey.mbqol;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * Parses numbers out of text the server already sent to the player's screen
 * (action bar / chat). Purely passive: it never requests data from the server.
 */
public final class ProgressTracker {
    private static Pattern percent, fraction;

    private static volatile double pct = Double.NaN;
    private static volatile long pctAtMs;
    private static double prevPct = Double.NaN;
    private static long prevAtMs;
    private static volatile double ratePerMin = Double.NaN; // % per minute, smoothed
    private static volatile String pickaxeLevel = "";

    public static void recompile() {
        QolConfig c = QolConfig.get();
        try {
            percent = Pattern.compile(c.percentPattern);
            fraction = Pattern.compile(c.fractionPattern);
        } catch (PatternSyntaxException e) {
            MbQolClient.LOGGER.warn("Bad regex in config, rank progress disabled", e);
            percent = fraction = null;
        }
    }

    /** Called with the plain text of each message the client received. */
    public static void onText(String text) {
        QolConfig c = QolConfig.get();
        if (!c.showRankProgress || percent == null || fraction == null) return;
        if (!c.rankLineFilter.isEmpty()
                && !text.toLowerCase().contains(c.rankLineFilter.toLowerCase())) return;

        Double value = null;
        Matcher f = fraction.matcher(text);
        if (f.find()) {
            double cur = parse(f.group(1)), need = parse(f.group(2));
            if (need > 0 && cur >= 0) value = Math.min(100.0, cur / need * 100.0);
        }
        if (value == null) {
            Matcher p = percent.matcher(text);
            if (p.find()) value = parse(p.group(1));
        }
        if (value == null || value.isNaN() || value < 0 || value > 100) return;
        update(value);
    }

    /**
     * Direct value from the MineBounds pickaxe bar (the bar fill is sent as a glyph
     * codepoint in the HUD boss bar, not as numeric text). Skips the regex path.
     */
    public static void setRankPercent(double v) {
        if (Double.isNaN(v) || v < 0 || v > 100) return;
        update(v);
    }

    /** Pickaxe level label from the same boss bar, e.g. "1-D". */
    public static void setPickaxeLevel(String level) {
        if (level != null && !level.isEmpty()) pickaxeLevel = level;
    }

    public static String pickaxeLevel() { return pickaxeLevel; }

    private static void update(double v) {
        long now = System.currentTimeMillis();
        if (!Double.isNaN(prevPct) && v > prevPct && now - prevAtMs >= 5_000) {
            double inst = (v - prevPct) / ((now - prevAtMs) / 60_000.0);
            ratePerMin = Double.isNaN(ratePerMin) ? inst : ratePerMin * 0.7 + inst * 0.3;
            prevPct = v; prevAtMs = now;
        } else if (Double.isNaN(prevPct) || v < prevPct) { // first value, or rank-up/reset
            prevPct = v; prevAtMs = now; ratePerMin = Double.NaN;
        }
        pct = v; pctAtMs = now;
    }

    public static void reset() { pct = prevPct = ratePerMin = Double.NaN; pickaxeLevel = ""; }

    /** NaN if unknown or stale. */
    public static double percent() {
        if (Double.isNaN(pct)) return Double.NaN;
        long age = System.currentTimeMillis() - pctAtMs;
        return age > QolConfig.get().staleSeconds * 1000L ? Double.NaN : pct;
    }

    /** Minutes to 100% at the recent observed pace, or NaN. */
    public static double etaMinutes() {
        double p = percent();
        return (Double.isNaN(p) || Double.isNaN(ratePerMin) || ratePerMin <= 0)
                ? Double.NaN : (100.0 - p) / ratePerMin;
    }

    private static double parse(String s) {
        s = s.trim().replace(",", "");
        double mult = 1;
        if (!s.isEmpty()) {
            switch (Character.toUpperCase(s.charAt(s.length() - 1))) {
                case 'K' -> mult = 1e3;
                case 'M' -> mult = 1e6;
                case 'B' -> mult = 1e9;
                case 'T' -> mult = 1e12;
                default -> { }
            }
            if (mult != 1) s = s.substring(0, s.length() - 1).trim();
        }
        try { return Double.parseDouble(s) * mult; } catch (NumberFormatException e) { return Double.NaN; }
    }
}
