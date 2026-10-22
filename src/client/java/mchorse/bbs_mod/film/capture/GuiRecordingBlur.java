package mchorse.bbs_mod.film.capture;

import com.google.gson.JsonParser;
import com.mojang.blaze3d.resource.CrossFrameResourcePool;
import com.mojang.serialization.JsonOps;
import mchorse.bbs_mod.client.BBSRendering;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostChainConfig;
import net.minecraft.client.renderer.Projection;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
import net.minecraft.resources.Identifier;

/** Vanilla's blur passes over the current scene, before the independently placed menu. */
public final class GuiRecordingBlur
{
    private static PostChain chain;
    private static int radius;
    private static final CrossFrameResourcePool POOL = new CrossFrameResourcePool(3);
    private static final Projection PROJECTION = new Projection();
    private static ProjectionMatrixBuffer projectionBuffer;

    private GuiRecordingBlur() {}

    public static void beforeGui()
    {
        if (Minecraft.getInstance().level == null || !BBSRendering.canRender) return;
        var context = GuiRecordingPlayback.context();
        int requested = context == null ? 0 : GuiRecordingPlayback.blur(context);
        if (requested <= 0) return;
        Minecraft mc = Minecraft.getInstance();
        try
        {
            if (chain == null || radius != requested)
            {
                if (chain != null) chain.close();
                var id = Identifier.withDefaultNamespace("post_effect/blur.json");
                try (var reader = mc.getResourceManager().getResourceOrThrow(id).openAsReader())
                {
                    var json = JsonParser.parseReader(reader).getAsJsonObject();
                    for (var pass : json.getAsJsonArray("passes"))
                        for (var uniform : pass.getAsJsonObject().getAsJsonObject("uniforms").getAsJsonArray("BlurConfig"))
                            if (uniform.getAsJsonObject().get("name").getAsString().equals("Radius"))
                                uniform.getAsJsonObject().addProperty("value", requested);
                    PostChainConfig config = PostChainConfig.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
                    if (projectionBuffer == null) projectionBuffer = new ProjectionMatrixBuffer("bbs-menu-blur");
                    chain = PostChain.load(config, mc.getTextureManager(), LevelTargetBundle.MAIN_TARGETS,
                        Identifier.fromNamespaceAndPath("bbs", "recorded_menu_blur"), PROJECTION, projectionBuffer);
                    radius = requested;
                }
            }
            var target = BBSRendering.isCustomSize() ? BBSRendering.getFramebuffer() : mc.gameRenderer.mainRenderTarget();
            if (target != null) chain.process(target, POOL);
        }
        catch (Exception error) { throw new IllegalStateException("Cannot render recorded menu blur", error); }
        finally { POOL.endFrame(); }
    }
}
