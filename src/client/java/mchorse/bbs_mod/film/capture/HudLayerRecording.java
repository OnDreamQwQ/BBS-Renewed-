package mchorse.bbs_mod.film.capture;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.impl.client.rendering.hud.HudElementRegistryImpl;
import net.minecraft.resources.Identifier;
import java.util.*;

/** Fabric addon layers must not redraw the viewer's live values over the recorded pixels. */
final class HudLayerRecording
{
    private static final Set<Identifier> WRAPPED = new HashSet<>();

    private HudLayerRecording() {}

    static void install()
    {
        var ids = new ArrayList<Identifier>();
        for (var root : HudElementRegistryImpl.ROOT_ELEMENTS.values())
            for (var layer : root.layers())
            {
                var id = layer.id();
                if (!Set.of("minecraft", "bbs", "bbstools").contains(id.getNamespace()) && WRAPPED.add(id)) ids.add(id);
            }
        for (var id : ids)
            HudElementRegistry.replaceElement(id, original -> (graphics, delta) ->
            {
                if (HudPlaybackFiltering.active()) return;
                String kind = "hud/" + id;
                HudCaptureScopes.begin(kind, graphics);
                try { original.extractRenderState(graphics, delta); }
                finally { HudCaptureScopes.end(kind, graphics); }
            });
    }
}
