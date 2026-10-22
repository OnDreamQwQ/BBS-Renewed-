package mchorse.bbs_mod.film.capture;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
import com.mojang.renderpearl.api.pipeline.*;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;
import mchorse.bbs_mod.graphics.GpuReadback;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.Identifier;
import java.nio.ByteBuffer;
import java.util.Optional;

/** Sample-only native textures need an RGBA render destination before transfer to the CPU. */
final class SkinTextureReadback
{
    private static RenderPipeline pipeline;
    private SkinTextureReadback() {}

    private static RenderPipeline pipeline()
    {
        if (pipeline == null) pipeline = RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath("bbs", "pipeline/recorded_skin_copy"))
            .withVertexShader(Identifier.withDefaultNamespace("core/screenquad"))
            .withFragmentShader(Identifier.withDefaultNamespace("core/blit_screen"))
            .withBindGroupLayout(BindGroupLayout.builder().withUniform("InSampler", UniformType.COMBINED_IMAGE_SAMPLER).build())
            .withColorTargetState(new ColorTargetState(Optional.empty(), GpuFormat.RGBA8_UNORM, ColorTargetState.WRITE_ALL))
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES).withCull(false).build();
        return pipeline;
    }

    static ByteBuffer read(AbstractTexture source)
    {
        var original = source.getTexture();
        if ((original.usage() & GpuTexture.USAGE_COPY_SRC) != 0) return GpuReadback.readRgba8(original, GpuReadback.Origin.NATIVE);
        var device = RenderSystem.getDevice();
        try (var copy = device.createTexture("bbs-recorded-skin", GpuTexture.USAGE_COPY_SRC | GpuTexture.USAGE_RENDER_ATTACHMENT,
            GpuFormat.RGBA8_UNORM, original.getWidth(0), original.getHeight(0), 1, 1);
            var view = device.createTextureView(copy))
        {
            var descriptor = RenderPassDescriptor.builder(() -> "bbs-recorded-skin-copy").withColorAttachment(view).build();
            try (var pass = device.createCommandEncoder().createRenderPass(descriptor))
            {
                pass.setPipeline(RenderSystem.getCompiledPipeline(pipeline()));
                pass.setUniform("InSampler", source.getTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
                pass.draw(3, 1, 0, 0);
            }
            return GpuReadback.readRgba8(copy, GpuReadback.Origin.NATIVE);
        }
    }
}
