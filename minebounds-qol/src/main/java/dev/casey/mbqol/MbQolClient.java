package dev.casey.mbqol;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingContext;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.components.BossHealthOverlay;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Field;
import java.util.Collection;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class MbQolClient implements ClientModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger("mbqol");

    private static KeyMapping toggleHud, toggleNotes, toggleProgress, reloadConfig, openMenu;

    @Override
    public void onInitializeClient() {
        QolConfig.load();

        toggleHud      = register("key.mbqol.toggle_hud",      InputConstants.KEY_H);
        toggleNotes    = register("key.mbqol.toggle_notes",    InputConstants.KEY_J);
        toggleProgress = register("key.mbqol.toggle_progress", InputConstants.UNKNOWN.getValue()); // unbound by default
        reloadConfig   = register("key.mbqol.reload_config",   InputConstants.KEY_K);
        openMenu       = register("key.mbqol.open_menu",       InputConstants.KEY_RSHIFT);

        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("mbqol", "hud"), new HudElement() {
            @Override
            public void update(DeltaTracker tickCounter) { }

            @Override
            public void extractRenderState(GuiGraphicsExtractor graphics) {
                QolHud.draw(graphics);
            }
        });

        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("mbqol", "elder_hud"), new HudElement() {
            @Override
            public void update(DeltaTracker tickCounter) { }

            @Override
            public void extractRenderState(GuiGraphicsExtractor graphics) {
                ElderHud.draw(graphics);
            }
        });

        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> QolHud.resetSession());

        // Read-only: observe text the client already received. Sends nothing.
        // GAME fires for system/action-bar messages; CHAT for player chat (not needed).
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            String text = message.getString();
            debug("GAME overlay=" + overlay, text);
            ProgressTracker.onText(text);
        });
        ClientReceiveMessageEvents.CHAT.register((message, signed, sender, params, timestamp) ->
                debug("CHAT", message.getString()));

        // Client-side command: /find <npc> only changes local HUD state (Fabric intercepts it
        // before the chat packet is sent, so nothing goes to the server).
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registries) ->
                dispatcher.register(ClientCommands.literal("find")
                        .executes(ctx -> findList(ctx.getSource()))
                        .then(ClientCommands.argument("name", StringArgumentType.word())
                                .suggests((ctx, b) -> {
                                    String prefix = b.getRemainingLowerCase();
                                    QolConfig cfg = QolConfig.get();
                                    if (cfg.locators != null) {
                                        for (QolConfig.Locator l : cfg.locators) {
                                            if (l != null && l.name != null && !l.name.isEmpty()
                                                    && l.name.toLowerCase().startsWith(prefix)) b.suggest(l.name);
                                        }
                                    }
                                    if ("off".startsWith(prefix)) b.suggest("off");
                                    return b.buildFuture();
                                })
                                .executes(ctx -> findTarget(ctx.getSource(),
                                        StringArgumentType.getString(ctx, "name"))))));

        // Each action is one deliberate key press and only changes local display state.
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (toggleHud.consumeClick()) {
                QolConfig.get().hudEnabled ^= true;
                QolConfig.save();
                msg(mc, "HUD " + (QolConfig.get().hudEnabled ? "on" : "off"));
            }
            while (toggleNotes.consumeClick()) {
                QolConfig.get().showNotes ^= true;
                QolConfig.save();
                msg(mc, "Notes " + (QolConfig.get().showNotes ? "on" : "off"));
            }
            while (toggleProgress.consumeClick()) {
                QolConfig.get().showRankProgress ^= true;
                QolConfig.save();
                msg(mc, "Rank progress " + (QolConfig.get().showRankProgress ? "on" : "off"));
            }
            while (reloadConfig.consumeClick()) {
                QolConfig.load();
                msg(mc, "Config reloaded");
            }
            while (openMenu.consumeClick()) {
                if (mc.gui.screen() == null) {
                    QolConfig.load();
                    mc.gui.setScreen(new QolScreen(null));
                }
            }
            capture(mc);
        });
    }

    private static KeyMapping register(String id, int key) {
        return KeyMappingHelper.registerKeyMapping(
                new KeyMapping(id, key, KeyMapping.Category.MISC), KeyMappingContext.IN_GAME);
    }

    private static final Set<String> seenDebug = new HashSet<>();

    private static void debug(String kind, String text) {
        if (!QolConfig.get().debugMessages) return;
        if (seenDebug.size() > 5000) seenDebug.clear();
        if (!seenDebug.add(kind + "\u0000" + text)) return;
        StringBuilder sb = new StringBuilder(kind).append(" len=").append(text.length()).append(" \"");
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (ch >= 0x20 && ch < 0x7F) sb.append(ch);
            else sb.append(String.format("\\u%04x", (int) ch));
        }
        LOGGER.info("[mbqol] {}", sb.append('"'));
    }

    // --- Read-only capture of text the client already displays for the player ---
    // 26.4 routes the action-bar packet straight to Hud.setOverlayMessage, so it never
    // reaches Fabric's message events; read the Hud field the renderer uses instead.
    private static Field overlayField;
    private static boolean overlayUnavailable;
    private static Field bossEventsField;
    private static boolean bossUnavailable;

    private static void capture(Minecraft mc) {
        if (mc.player == null || mc.level == null) return;
        String bar = overlayText(mc);
        if (bar != null && !bar.isEmpty()) {
            debug("ACTIONBAR", bar);
            ProgressTracker.onText(bar);
        }
        readRankBar(mc);
        if (QolConfig.get().debugMessages) {
            debugBossBars(mc);
            debugSidebar(mc);
        }
    }

    // MineBounds draws its HUD (pickaxe bar included) as boss-bar name text using
    // resource-pack glyphs. The pickaxe bar fill is encoded by which codepoint the
    // server sends after the empty-bar glyph 0xefac: 0xefad..0xefce = fill step 0..33.
    private static final int MINING_EMPTY = 0xEFAC;
    private static final int MINING_FILL_MIN = 0xEFAD;
    private static final int MINING_FILL_MAX = 0xEFCE;
    private static final int MINING_ICON = 0xEFCF;
    private static final int SPACER_8 = 0xE004;
    private static final int KERN_NEG2 = 0xF002;

    private static void readRankBar(Minecraft mc) {
        Collection<LerpingBossEvent> bars = bossBars(mc);
        if (bars == null) return;
        for (LerpingBossEvent e : bars) {
            String name = e.getName().getString();
            if (name.indexOf(MINING_ICON) < 0) continue; // stats bar carries the pickaxe icon
            int empty = name.indexOf(MINING_EMPTY);
            if (empty >= 0) {
                for (int k = empty + 1; k < name.length() && k <= empty + 3; k++) {
                    char ch = name.charAt(k);
                    if (ch >= MINING_FILL_MIN && ch <= MINING_FILL_MAX) {
                        double pct = (ch - MINING_FILL_MIN)
                                * 100.0 / (MINING_FILL_MAX - MINING_FILL_MIN);
                        ProgressTracker.setRankPercent(pct);
                        break;
                    }
                }
            }
            String level = pickaxeLabel(name);
            if (!level.isEmpty()) ProgressTracker.setPickaxeLevel(level);
            return;
        }
    }

    /** Level text right after the pickaxe icon, e.g. "1-D" (prestige-rank). */
    private static String pickaxeLabel(String name) {
        int i = name.indexOf(MINING_ICON);
        if (i < 0) return "";
        StringBuilder sb = new StringBuilder();
        for (int j = i + 1; j < name.length() && sb.length() < 12; j++) {
            char ch = name.charAt(j);
            if (ch == KERN_NEG2 || (ch == SPACER_8 && sb.length() == 0)) continue;
            if (ch >= 0x20 && ch <= 0x7E) { sb.append(ch); continue; }
            break;
        }
        return sb.toString();
    }

    private static String overlayText(Minecraft mc) {
        if (overlayUnavailable) return null;
        try {
            if (overlayField == null) {
                overlayField = Hud.class.getDeclaredField("overlayMessageString");
                overlayField.setAccessible(true);
            }
            Component c = (Component) overlayField.get(mc.gui.hud);
            return c == null ? null : c.getString();
        } catch (Exception e) {
            overlayUnavailable = true;
            LOGGER.warn("[mbqol] Cannot read action bar text", e);
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private static Collection<LerpingBossEvent> bossBars(Minecraft mc) {
        if (bossUnavailable) return null;
        try {
            BossHealthOverlay overlay = mc.gui.hud.getBossOverlay();
            if (bossEventsField == null) {
                bossEventsField = BossHealthOverlay.class.getDeclaredField("events");
                bossEventsField.setAccessible(true);
            }
            Map<UUID, LerpingBossEvent> events = (Map<UUID, LerpingBossEvent>) bossEventsField.get(overlay);
            return events.values();
        } catch (Exception e) {
            bossUnavailable = true;
            LOGGER.warn("[mbqol] Cannot read boss bars", e);
            return null;
        }
    }

    private static void debugBossBars(Minecraft mc) {
        Collection<LerpingBossEvent> bars = bossBars(mc);
        if (bars == null) return;
        for (LerpingBossEvent e : bars) {
            debug("BOSSBAR", String.format("%.0f%% ", e.getProgress() * 100f) + e.getName().getString());
        }
    }

    private static void debugSidebar(Minecraft mc) {
        Scoreboard sb = mc.level.getScoreboard();
        Objective obj = sb.getDisplayObjective(DisplaySlot.SIDEBAR);
        if (obj == null) return;
        debug("SIDEBAR", "TITLE " + obj.getDisplayName().getString());
        for (PlayerScoreEntry e : sb.listPlayerScores(obj)) {
            if (e.isHidden()) continue;
            PlayerTeam team = sb.getPlayerTeam(e.owner());
            Component line = PlayerTeam.formatNameForTeam(team, e.ownerName());
            debug("SIDEBAR", line.getString() + " #" + e.value());
        }
    }

    private static int findTarget(FabricClientCommandSource src, String arg) {
        QolConfig c = QolConfig.get();
        if (arg.equalsIgnoreCase("off") || arg.equalsIgnoreCase("stop") || arg.equalsIgnoreCase("clear")) {
            c.showLocator = false;
            QolConfig.save();
            src.sendFeedback(Component.literal("[MB QoL] Locator off"));
            return 1;
        }
        QolConfig.Locator hit = null;
        if (c.locators != null) {
            for (QolConfig.Locator l : c.locators) {
                if (l != null && l.name != null && l.name.equalsIgnoreCase(arg)) { hit = l; break; }
            }
            if (hit == null) {
                for (QolConfig.Locator l : c.locators) {
                    if (l != null && l.name != null && l.name.toLowerCase().startsWith(arg.toLowerCase())) { hit = l; break; }
                }
            }
        }
        if (hit == null) {
            src.sendError(Component.literal("[MB QoL] Unknown NPC '" + arg + "'. Type /find for the list."));
            return 0;
        }
        c.locatorTarget = hit.name;
        c.showLocator = true;
        QolConfig.save();
        LocalPlayer p = src.getPlayer();
        String dist = "";
        if (p != null) {
            double dx = hit.x - p.getX(), dy = hit.y - p.getY(), dz = hit.z - p.getZ();
            dist = " (" + Math.round(Math.sqrt(dx * dx + dy * dy + dz * dz)) + "m away)";
        }
        src.sendFeedback(Component.literal("[MB QoL] Finding " + hit.name + dist + " - follow the arrow on the HUD"));
        return 1;
    }

    private static int findList(FabricClientCommandSource src) {
        QolConfig c = QolConfig.get();
        StringBuilder sb = new StringBuilder();
        if (c.locators != null) {
            for (QolConfig.Locator l : c.locators) {
                if (l == null || l.name == null || l.name.isEmpty()) continue;
                if (sb.length() > 0) sb.append(", ");
                sb.append(l.name);
            }
        }
        src.sendFeedback(Component.literal("[MB QoL] /find <name> | /find off - " + sb));
        return 1;
    }

    private static void msg(Minecraft mc, String text) {
        if (mc.player != null) mc.gui.hud.setOverlayMessage(Component.literal("[MB QoL] " + text), false);
    }
}
