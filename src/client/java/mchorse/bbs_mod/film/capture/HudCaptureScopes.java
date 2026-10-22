package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.mixin.client.GuiGraphicsExtractorAccessor;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import java.util.*;

/** Observe submitted commands without extracting the screen, chat or toast a second time. */
public final class HudCaptureScopes
{
    record Captured(GuiRenderState pixels, Set<Object> elements) {}
    private static final Map<String, Set<Object>> BEFORE = new HashMap<>();
    static final Map<String, Captured> CAPTURED = new LinkedHashMap<>();
    private static final Set<Object> EXCLUDED = identitySet();
    private static final Set<Object> MENU_EXCLUDED = identitySet();
    private static Set<Object> PRESERVED;
    private static Set<net.minecraft.client.gui.screens.Screen> OBSERVED;
    private static boolean installed;
    private static Map<Object, String> toasts;
    private static long nextToast;

    private HudCaptureScopes() {}

    public static void beginFrame()
    {
        if (PRESERVED == null) PRESERVED = identitySet();
        if (OBSERVED == null) OBSERVED = Collections.newSetFromMap(new WeakHashMap<>());
        HudRecording.beginFrame();
        BEFORE.clear();
        CAPTURED.clear();
        EXCLUDED.clear();
        MENU_EXCLUDED.clear();
        PRESERVED.clear();
        observeScreen(net.minecraft.client.Minecraft.getInstance().gui.screen());
        HudLayerRecording.install();
        if (installed) return;
        installed = true;
        // These parts are drawn from the replay's live values by the tracker.
        for (String name : List.of("CROSSHAIR", "SPECTATOR_MENU", "HOTBAR", "ARMOR_BAR", "HEALTH_BAR", "FOOD_BAR", "AIR_BAR",
            "MOUNT_HEALTH", "INFO_BAR", "EXPERIENCE_LEVEL", "HELD_ITEM_TOOLTIP", "SPECTATOR_TOOLTIP"))
        {
            try
            {
                var id = (net.minecraft.resources.Identifier) net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements.class.getField(name).get(null);
                net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.replaceElement(id, original -> (graphics, delta) ->
                {
                    begin("baseline/" + name, graphics);
                    try { original.extractRenderState(graphics, delta); }
                    finally { end("baseline/" + name, graphics); }
                });
            }
            catch (ReflectiveOperationException error) { throw new IllegalStateException("Fabric HUD layer changed: " + name, error); }
        }
    }

    public static void begin(String kind, GuiGraphicsExtractor graphics)
    {
        if (!HudPlaybackFiltering.active()
            && (!HudRecording.active() || !HudRecording.observing() && !(GuiPassCapture.isCapturing() && PlayerActionRecording.captureDue()))) return;
        if (BEFORE.put(kind, elements(state(graphics))) != null) throw new IllegalStateException("Nested HUD recording scope: " + kind);
    }

    public static void end(String kind, GuiGraphicsExtractor graphics)
    {
        Set<Object> before = BEFORE.remove(kind);
        if (before == null) return;
        GuiRenderState state = state(graphics);
        Set<Object> added = elements(state);
        added.removeAll(before);
        if (kind.equals("screen") || kind.startsWith("baseline/") || kind.startsWith("preserve/")) PRESERVED.addAll(added);
        EXCLUDED.addAll(added);
        if (!kind.equals("screen")) MENU_EXCLUDED.addAll(added);
        if (!HudRecording.active() || kind.equals("screen") || kind.startsWith("baseline/") || kind.startsWith("preserve/") || added.isEmpty()) return;
        Captured previous = CAPTURED.get(kind);
        if (previous != null) added.addAll(previous.elements);
        Set<Object> pixels = identitySet();
        pixels.addAll(added);
        if (kind.equals("chat") || kind.startsWith("toast")) pixels.removeIf(net.minecraft.client.renderer.state.gui.GuiTextRenderState.class::isInstance);
        CAPTURED.put(kind, new Captured(GuiScreenState.filtered(state, pixels::contains), added));
    }

    static Captured remaining(GuiRenderState state)
    {
        Set<Object> kept = elements(state);
        kept.removeIf(element -> excluded(element) || GuiOperatorHud.excluded(element));
        return kept.isEmpty() ? null : new Captured(GuiScreenState.filtered(state, kept::contains), kept);
    }

    static boolean excluded(Object element) { return EXCLUDED.contains(element); }
    static boolean menuExcluded(Object element) { return MENU_EXCLUDED.contains(element); }
    static boolean preserved(Object element) { return PRESERVED.contains(element); }

    public static String toastKind(Object toast)
    {
        if (toasts == null) toasts = new WeakHashMap<>();
        return toasts.computeIfAbsent(toast, unused -> "toast/" + ++nextToast);
    }

    private static void observeScreen(net.minecraft.client.gui.screens.Screen screen)
    {
        if (screen == null || !OBSERVED.add(screen)) return;
        var before = net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.beforeExtract(screen);
        var phase = net.minecraft.resources.Identifier.fromNamespaceAndPath("bbs", "hud_screen_scope");
        before.addPhaseOrdering(phase, net.fabricmc.fabric.api.event.Event.DEFAULT_PHASE);
        before.register(phase, (s, graphics, x, y, delta) ->
        {
            HudPlaybackFiltering.filter();
            begin("screen", graphics);
        });
        net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.afterExtract(screen).register((s, graphics, x, y, delta) -> end("screen", graphics));
    }

    private static GuiRenderState state(GuiGraphicsExtractor graphics)
    {
        return ((GuiGraphicsExtractorAccessor) graphics).bbs$getGuiRenderState();
    }

    static Set<Object> elements(GuiRenderState state)
    {
        Set<Object> result = identitySet();
        state.forEachElement(result::add, GuiRenderState.TraverseRange.ALL);
        state.forEachText(result::add);
        state.forEachItem(result::add);
        state.forEachPictureInPicture(result::add);
        return result;
    }

    private static Set<Object> identitySet() { return Collections.newSetFromMap(new IdentityHashMap<>()); }
}
