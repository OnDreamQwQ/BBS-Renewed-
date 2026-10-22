package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.mixin.client.GuiGraphicsExtractorAccessor;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

/** Identify BBS's recording indicator by its submitted objects, without guessing text or bounds. */
public final class GuiOperatorHud
{
    private static final Set<Object> EXCLUDED = Collections.newSetFromMap(new IdentityHashMap<>());

    private GuiOperatorHud() {}

    public static void render(Batcher2D batcher, float delta)
    {
        if (!GuiPassCapture.isCapturing() && !HudRecording.active())
        {
            EXCLUDED.clear();
            BBSModClient.getFilms().renderHud(batcher, delta);
            return;
        }
        GuiRenderState state = ((GuiGraphicsExtractorAccessor) batcher.getContext()).bbs$getGuiRenderState();
        EXCLUDED.clear();
        Set<Object> before = elements(state);
        try { BBSModClient.getFilms().renderHud(batcher, delta); }
        finally
        {
            Set<Object> after = elements(state);
            after.removeAll(before);
            EXCLUDED.addAll(after);
        }
    }

    private static Set<Object> elements(GuiRenderState state)
    {
        Set<Object> result = Collections.newSetFromMap(new IdentityHashMap<>());
        state.forEachElement(result::add, GuiRenderState.TraverseRange.ALL);
        state.forEachText(result::add);
        state.forEachItem(result::add);
        state.forEachPictureInPicture(result::add);
        return result;
    }

    static boolean excluded(Object state) { return EXCLUDED.contains(state); }
}
