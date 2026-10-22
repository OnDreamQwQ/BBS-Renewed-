package com.davincilink;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.renderer.RenderPipelines;
import java.util.function.Supplier;

/** Filter premultiplied viewer holes with vanilla's matching GUI blend pipeline. */
final class DavinciCompositing
{
    static final Supplier<RenderPipeline> PREMULTIPLIED = () -> RenderPipelines.GUI_TEXTURED_PREMULTIPLIED_ALPHA;

    private DavinciCompositing() {}
}
