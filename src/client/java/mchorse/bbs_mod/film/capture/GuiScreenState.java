package mchorse.bbs_mod.film.capture;

import net.minecraft.client.renderer.state.gui.GuiRenderState;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.gui.render.GuiRenderer;
import mchorse.bbs_mod.mixin.client.GuiGraphicsExtractorAccessor;
import mchorse.bbs_mod.ui.framework.UIScreen;

/** Copies the screen's strata without changing the live HUD or extracting the screen twice. */
final class GuiScreenState
{
    private static final Field STRATA = field(GuiRenderState.class, "strata");
    private static final Class<?> NODE = STRATA.getGenericType() instanceof java.lang.reflect.ParameterizedType type
        ? (Class<?>) type.getActualTypeArguments()[0] : null;
    private static final Constructor<?> CONSTRUCTOR = constructor();
    private static final Field UP = field(NODE, "up");
    private static final String[] LISTS = {"elementStates", "glyphStates", "itemStates", "textStates", "picturesInPictureStates"};
    static GuiRenderState foreground;
    static boolean drawing;
    private static GuiRenderState rendererState;
    private static GuiRenderer renderer;
    private static final java.util.Map<net.minecraft.client.gui.screens.Screen, GuiRenderState> OBSERVED = new java.util.WeakHashMap<>();
    static int firstForeground;
    static int firstBackground = -1, lastBackground = -1;

    static
    {
        ScreenEvents.AFTER_INIT.register((mc, screen, width, height) ->
        {
            OBSERVED.remove(screen);
            observe(screen);
        });
    }

    private GuiScreenState() {}

    static void clear(com.mojang.blaze3d.pipeline.RenderTarget target, java.util.function.Supplier<String> label)
    {
        try
        {
            var encoder = com.mojang.blaze3d.systems.RenderSystem.getDevice().createCommandEncoder();
            encoder.clearColorTexture(target.getColorTexture(), new org.joml.Vector4f(0F));
            encoder.clearDepthTexture(target.getDepthTexture(), 0D);
        }
        catch (RuntimeException error) { throw new IllegalStateException("Cannot clear " + label.get(), error); }
    }

    static void begin(boolean enabled)
    {
        if (!enabled) foreground = null;
        if (enabled) observe(Minecraft.getInstance().gui.screen());
    }

    private static void observe(net.minecraft.client.gui.screens.Screen screen)
    {
        if (screen == null || screen instanceof UIScreen || OBSERVED.containsKey(screen)) return;
        OBSERVED.put(screen, null);
        var phase = net.minecraft.resources.Identifier.fromNamespaceAndPath("bbs", "capture_menu");
        ScreenEvents.beforeExtract(screen).addPhaseOrdering(phase, net.fabricmc.fabric.api.event.Event.DEFAULT_PHASE);
        ScreenEvents.beforeExtract(screen).register(phase, new GuiScreenBoundary());
        var background = net.minecraft.resources.Identifier.fromNamespaceAndPath("bbs", "capture_menu_background");
        ScreenEvents.beforeExtract(screen).addPhaseOrdering(net.fabricmc.fabric.api.event.Event.DEFAULT_PHASE, background);
        ScreenEvents.beforeExtract(screen).register(background, (s, graphics, x, y, delta) ->
        {
            if (GuiPassCapture.isCapturing()) firstBackground = size(((GuiGraphicsExtractorAccessor) graphics).bbs$getGuiRenderState());
        });
        ScreenEvents.afterBackground(screen).register((s, graphics, x, y, delta) ->
        {
            if (GuiPassCapture.isCapturing()) lastBackground = size(((GuiGraphicsExtractorAccessor) graphics).bbs$getGuiRenderState());
        });
        ScreenEvents.afterExtract(screen).register((s, graphics, x, y, delta) ->
        {
            if (GuiPassCapture.isCapturing())
            {
                try
                {
                    foreground = foreground(((GuiGraphicsExtractorAccessor) graphics).bbs$getGuiRenderState(), firstForeground);
                    OBSERVED.put(s, foreground);
                }
                catch (RuntimeException error) { GuiPassCapture.fail(error); }
            }
        });
    }

    static boolean ready()
    {
        return foreground != null && OBSERVED.get(Minecraft.getInstance().gui.screen()) == foreground;
    }

    static void render()
    {
        Minecraft mc = Minecraft.getInstance();
        if (renderer == null)
        {
            rendererState = new GuiRenderState();
            renderer = new GuiRenderer(rendererState, mc.gameRenderer.featureRenderDispatcher(), List.of(
                new net.minecraft.client.gui.render.pip.GuiEntityRenderer(mc.getEntityRenderDispatcher()),
                new net.minecraft.client.gui.render.pip.GuiSkinRenderer(),
                new net.minecraft.client.gui.render.pip.GuiBookModelRenderer(),
                new net.minecraft.client.gui.render.pip.GuiBannerResultRenderer(mc.getAtlasManager()),
                new net.minecraft.client.gui.render.pip.GuiProfilerChartRenderer()));
        }
        replace(rendererState, foreground);
        drawing = true;
        try { renderer.render(); }
        finally { drawing = false; foreground = null; renderer.endFrame(); }
    }

    @SuppressWarnings("unchecked")
    private static List<Object> strata(GuiRenderState state)
    {
        try { return (List<Object>) STRATA.get(state); }
        catch (IllegalAccessException error) { throw new IllegalStateException(error); }
    }

    static int size(GuiRenderState state)
    {
        return strata(state).size();
    }

    static void replace(GuiRenderState target, GuiRenderState captured)
    {
        target.reset();
        strata(target).clear();
        strata(target).addAll(strata(captured));
        target.getItemModelIdentities().addAll(captured.getItemModelIdentities());
    }

    static GuiRenderState foreground(GuiRenderState source, int first)
    {
        GuiScreenBackdrop.begin(source);
        GuiRenderState result = new GuiRenderState();
        List<Object> from = strata(source), to = strata(result);
        if (first < 0 || first >= from.size())
            throw new IllegalStateException("Screen foreground stratum is missing: " + first + "/" + from.size());
        if (firstBackground < first || lastBackground < firstBackground)
            throw new IllegalStateException("Screen background extraction did not finish");
        to.clear();
        for (int i = first; i < from.size(); i++)
            to.add(copyNode(from.get(i), null, i >= firstBackground && i < lastBackground,
                value -> !GuiOperatorHud.excluded(value) && !HudCaptureScopes.menuExcluded(value)));
        result.getItemModelIdentities().addAll(source.getItemModelIdentities());
        return result;
    }

    static GuiRenderState filtered(GuiRenderState source, java.util.function.Predicate<Object> keep)
    {
        GuiRenderState result = new GuiRenderState();
        List<Object> to = strata(result);
        to.clear();
        for (Object node : strata(source)) to.add(copyNode(node, null, false, keep));
        result.getItemModelIdentities().addAll(source.getItemModelIdentities());
        return result;
    }

    static void retain(GuiRenderState state, java.util.function.Predicate<Object> keep)
    {
        for (Object node : strata(state)) retainNode(node, keep);
    }

    private static void retainNode(Object node, java.util.function.Predicate<Object> keep)
    {
        try
        {
            for (String name : LISTS)
            {
                var values = (List<?>) field(NODE, name).get(node);
                if (values != null) values.removeIf(value -> !keep.test(value));
            }
            Object up = UP.get(node);
            if (up != null) retainNode(up, keep);
        }
        catch (ReflectiveOperationException error) { throw new IllegalStateException("Cannot filter Minecraft HUD commands", error); }
    }

    private static Object copyNode(Object source, Object parent, boolean backdrop, java.util.function.Predicate<Object> keep)
    {
        try
        {
            Object copy = CONSTRUCTOR.newInstance(parent);
            for (String name : LISTS)
            {
                Field list = field(NODE, name);
                List<?> values = (List<?>) list.get(source);
                if (values != null)
                {
                    List<Object> kept = new ArrayList<>();
                    for (Object value : values)
                        if (keep.test(value)
                            && (!backdrop || !name.equals("elementStates") || !GuiScreenBackdrop.take(value))) kept.add(value);
                    list.set(copy, kept);
                }
            }
            Object up = UP.get(source);
            if (up != null) UP.set(copy, copyNode(up, copy, backdrop, keep));
            return copy;
        }
        catch (ReflectiveOperationException error)
        {
            throw new IllegalStateException("Cannot copy Minecraft's screen render state", error);
        }
    }

    private static Field field(Class<?> type, String name)
    {
        try
        {
            Field field = type.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        }
        catch (ReflectiveOperationException error)
        {
            throw new IllegalStateException("Minecraft GUI structure changed: " + name, error);
        }
    }

    private static Constructor<?> constructor()
    {
        try
        {
            Constructor<?> constructor = NODE.getDeclaredConstructor(NODE);
            constructor.setAccessible(true);
            return constructor;
        }
        catch (ReflectiveOperationException error) { throw new IllegalStateException(error); }
    }
}
