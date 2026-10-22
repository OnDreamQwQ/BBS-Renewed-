package mchorse.bbs_mod.film;

import com.afrobama.bbstools.perf.BBSPerfConfig;
import mchorse.bbs_mod.api.client.events.FilmEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;

/** The crowd threshold belongs to the controller being drawn, including editor previews. */
final class FilmReplayRender
{
    private FilmReplayRender() {}

    static void render(BaseFilmController controller, LevelRenderContext context)
    {
        BBSPerfConfig.liveReplayCount = controller.entities.size();
        BBSPerfConfig.currentEntityRef = controller instanceof mchorse.bbs_mod.ui.film.controller.FilmEditorController editor
            ? editor.controller.getCurrentEntity() : null;
        for (var entry : controller.entities.entrySet())
        {
            int index = entry.getKey();
            if (index < 0 || index >= controller.film.replays.getList().size()) continue;
            var replay = controller.film.replays.getList().get(index);
            var entity = entry.getValue();
            if (controller.canUpdate(index, replay, entity, BaseFilmController.UpdateMode.RENDER))
                controller.renderEntity(context, replay, entity);
        }
        FilmEvents.RENDER_AFTER.invoker().onFilmRender(controller, context);
    }
}
