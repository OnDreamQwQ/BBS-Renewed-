package com.afrobama.blendertransform;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import mchorse.bbs_mod.arbeitsplatz.SchichtShader;

/** Rumpf von SchichtPipelineMixin: Pipeline-Uebersetzung der Schicht des aktuellen Arbeitsplatzes, null = Basis. */
public final class SchichtShaderLogik
{
    private SchichtShaderLogik()
    {}

    public static Object fuer(Object pipeline)
    {
        return SchichtShader.fuer((RenderPipeline) pipeline);
    }
}
