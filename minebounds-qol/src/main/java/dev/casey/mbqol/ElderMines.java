package dev.casey.mbqol;

/**
 * Elder Mine open/closed schedule, using the same public constants as the timer on
 * minebounds.com/wiki/elder-mines. Everything is computed locally from the clock;
 * nothing is sent to or read from the server.
 */
public final class ElderMines {
    private ElderMines() { }

    public static final class Mine {
        public final String name;
        public final long startMs;
        public final int openMin, closedMin;

        Mine(String name, long startMs, int openMin, int closedMin) {
            this.name = name;
            this.startMs = startMs;
            this.openMin = openMin;
            this.closedMin = closedMin;
        }
    }

    /** Index order matches the per-mine config toggles (QolConfig.elderEnabled/toggleElder). */
    public static final Mine[] MINES = {
            new Mine("Lakeside Grotto", 1776211200000L, 30, 270),
            new Mine("Oceanic Cavern", 1776215700000L, 30, 270),
            new Mine("Lair of Anubis", 1776220200000L, 30, 270),
            new Mine("Magma Chamber", 1776224700000L, 30, 270),
            new Mine("Warden's Sanctum", 1776213000000L, 30, 510),
            new Mine("Depths of Despair", 1776229200000L, 30, 510)
    };

    /** True if the mine is open at {@code nowMs}. */
    public static boolean isOpen(Mine m, long nowMs) {
        return Math.floorMod(nowMs - m.startMs, (long) (m.openMin + m.closedMin) * 60_000L)
                < m.openMin * 60_000L;
    }

    /** Milliseconds until the mine next opens or closes at {@code nowMs}. */
    public static long remainingMs(Mine m, long nowMs) {
        long openMs = m.openMin * 60_000L;
        long cycleMs = (long) (m.openMin + m.closedMin) * 60_000L;
        long t = Math.floorMod(nowMs - m.startMs, cycleMs);
        return t < openMs ? openMs - t : cycleMs - t;
    }

    /** Countdown text in the wiki's format: "X h Y min" with hours, else "M:SS min". */
    public static String fmtRemaining(long ms) {
        long totalSec = Math.max(0, (ms + 999) / 1000);
        long h = totalSec / 3600, m = (totalSec % 3600) / 60, s = totalSec % 60;
        if (h > 0) return h + " h " + m + " min";
        return m + ":" + String.format("%02d", s) + " min";
    }
}
