package dev.casey.mbqol;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class QolConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("mbqol.json");

    public boolean hudEnabled = true;
    public boolean showSessionTimer = true;
    public boolean showUtcClock = true;
    public boolean showDayNight = true;       // per MineBounds FAQ: 12h cycle, light 06-12 and 18-24 UTC
    public boolean showRestartWindow = true;  // per MineBounds wiki: restart between 06:00-11:00 UTC
    public boolean showNotes = true;

    // --- Game-data readouts (read-only, from text/data your client already receives) ---
    public boolean showRankProgress = true;
    public boolean showRankEta = false;        // off by default; ask staff first
    public boolean showVanillaXpPercent = false;
    public boolean showDurability = true;
    public boolean showPing = true;

    // Only text lines containing this (case-insensitive) are parsed. Empty = any line.
    // Fill in after you see what Exiles actually prints. Example: "XP"
    public String rankLineFilter = "";
    // Group 1 = the percent number.
    public String percentPattern = "(\\d+(?:\\.\\d+)?)\\s*%";
    // Group 1 = current, group 2 = needed. Supports K/M/B/T suffixes and commas.
    public String fractionPattern = "([\\d,.]+\\s?[KMBTkmbt]?)\\s*/\\s*([\\d,.]+\\s?[KMBTkmbt]?)";
    public int staleSeconds = 60;              // hide the readout if no fresh value arrived
    public boolean debugMessages = false;      // log received chat/action-bar text to logs/latest.log

    public int hudX = 4;
    public int hudY = 4;
    public int color = 0xFFFFFFFF;

    // --- Theme ---
    public String colorMode = "static";          // "static" (uses color) or "chroma" (animated rainbow)
    public double chromaSpeed = 0.08;            // hue cycles per second
    public double chromaSpread = 0.05;           // hue offset per HUD line
    public float chromaBrightness = 1.0f;
    public boolean hudBackground = false;
    public int hudBackgroundColor = 0x99000000;  // ARGB
    public int hudPadding = 4;
    public boolean hudShadow = true;

    // --- Elder mine timers: separate HUD element with its own position (public wiki schedule) ---
    public boolean showElderMines = true;
    public boolean elderLakeside = true;
    public boolean elderOceanic = true;
    public boolean elderAnubis = true;
    public boolean elderMagma = true;
    public boolean elderWardens = true;
    public boolean elderDepths = true;
    public int elderHudX = 4;
    public int elderHudY = 140;

    // --- Static NPC / shop locator (fixed coordinates from config; never scans entities) ---
    public boolean showLocator = false;
    public String locatorTarget = "";
    public List<Locator> locators = new ArrayList<>(List.of(
            new Locator("presteve", 21, 116, 258),
            new Locator("armory", 58, 177, 334),
            new Locator("architect", 117, 117, 257),
            new Locator("vellius", 135, 115, 282),
            new Locator("percy", 136, 115, 254),
            new Locator("stockmarket", 79, 118, 298),
            new Locator("blacksmith", 70, 117, 253),
            new Locator("furnisher", 44, 118, 209),
            new Locator("housing", 21, 121, 205),
            new Locator("hunterpost", -11, 120, 198),
            new Locator("relichunt", -22, 118, 233),
            new Locator("construct", -41, 119, 254),
            new Locator("tailor", -37, 117, 287),
            new Locator("minebomb", -40, 118, 331),
            new Locator("boosters", -17, 119, 322)
    ));

    public List<String> notes = new ArrayList<>(List.of("Edit notes in config/mbqol.json"));

    private static QolConfig instance = new QolConfig();
    public static QolConfig get() { return instance; }

    /** The selected locator: matches locatorTarget by name, else the first entry. Null if none. */
    public Locator currentLocator() {
        if (locators == null || locators.isEmpty()) return null;
        for (Locator l : locators) {
            if (l != null && l.name != null && l.name.equals(locatorTarget)) return l;
        }
        for (Locator l : locators) {
            if (l != null) return l;
        }
        return null;
    }

    /** Advances locatorTarget to the next named entry (wraps around). */
    public void cycleLocator() {
        if (locators == null || locators.isEmpty()) { locatorTarget = ""; return; }
        int cur = -1;
        for (int i = 0; i < locators.size(); i++) {
            Locator l = locators.get(i);
            if (l != null && l.name != null && l.name.equals(locatorTarget)) { cur = i; break; }
        }
        int n = locators.size();
        for (int k = 1; k <= n; k++) {
            Locator l = locators.get((cur + k) % n);
            if (l != null) { locatorTarget = l.name == null ? "" : l.name; return; }
        }
    }

    /** Whether the elder mine at index {@code i} (ElderMines.MINES order) is shown. */
    public boolean elderEnabled(int i) {
        return switch (i) {
            case 0 -> elderLakeside;
            case 1 -> elderOceanic;
            case 2 -> elderAnubis;
            case 3 -> elderMagma;
            case 4 -> elderWardens;
            case 5 -> elderDepths;
            default -> false;
        };
    }

    public void toggleElder(int i) {
        switch (i) {
            case 0 -> elderLakeside ^= true;
            case 1 -> elderOceanic ^= true;
            case 2 -> elderAnubis ^= true;
            case 3 -> elderMagma ^= true;
            case 4 -> elderWardens ^= true;
            case 5 -> elderDepths ^= true;
            default -> { }
        }
    }

    public static final class Locator {
        public String name = "";
        public double x, y, z;

        public Locator() { }

        public Locator(String name, double x, double y, double z) {
            this.name = name;
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }

    public static void load() {
        try {
            if (Files.exists(FILE)) {
                QolConfig c = GSON.fromJson(Files.readString(FILE), QolConfig.class);
                if (c != null) instance = c;
            }
        } catch (Exception e) {
            MbQolClient.LOGGER.warn("Could not read config, using defaults", e);
        }
        ProgressTracker.recompile();
        save();
    }

    public static void save() {
        try {
            Files.writeString(FILE, GSON.toJson(instance));
        } catch (IOException e) {
            MbQolClient.LOGGER.warn("Could not write config", e);
        }
    }
}
