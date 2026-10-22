package mchorse.bbs_mod.mixin.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.afrobama.bbstools.client.blender.MixinBruecke;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Gemeinsamer Client: im Arbeitsplatz einer Schicht mit eigenen Shadern deren Pipeline-Uebersetzung liefern. */
@Mixin(RenderSystem.class)
public class SchichtPipelineMixin
{
    @Inject(method = "getCompiledPipelineNullable", at = @At("HEAD"), cancellable = true, remap = false)
    private static void bbs$schichtShader(RenderPipeline pipeline, CallbackInfoReturnable<CompiledRenderPipeline> cir)
    {
        if (MixinBruecke.rufe("SchichtShaderLogik", "fuer", pipeline) instanceof CompiledRenderPipeline eigen) cir.setReturnValue(eigen);
    }
}
