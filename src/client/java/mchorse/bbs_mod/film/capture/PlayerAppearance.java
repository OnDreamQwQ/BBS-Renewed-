package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.actions.types.PlayerActionState;
import mchorse.bbs_mod.actions.types.PlayerViewClip;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.resources.Link;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.ClientAsset;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.HashSet;
import java.util.Set;

public final class PlayerAppearance
{
    private static Set<Identifier> registered;
    private PlayerAppearance() {}

    public static String signature()
    {
        var player = Minecraft.getInstance().player;
        var skin = player.getSkin();
        return assetSignature(skin.body()) + "/" + assetSignature(skin.cape()) + "/" + assetSignature(skin.elytra())
            + "/" + skin.model().name() + "/" + player.getMainArm() + "/" + parts() + "/" + formBody();
    }

    private static boolean formBody()
    {
        var morph = mchorse.bbs_mod.morphing.Morph.getMorph(Minecraft.getInstance().player);
        return morph != null && morph.getForm() != null;
    }

    private static String assetSignature(ClientAsset.Texture texture)
    {
        return texture == null ? "-" : texture.texturePath() + ":"
            + System.identityHashCode(Minecraft.getInstance().getTextureManager().getTexture(texture.texturePath()).getTexture());
    }

    private static int parts()
    {
        int result = 0;
        for (var part : PlayerModelPart.values()) if (Minecraft.getInstance().player.isModelPartShown(part)) result |= part.getMask();
        return result;
    }

    public static void record(PlayerViewClip clip)
    {
        var player = Minecraft.getInstance().player;
        var skin = player.getSkin();
        clip.appearance.body.set(capture(skin.body().texturePath()));
        clip.appearance.cape.set(skin.cape() == null ? null : capture(skin.cape().texturePath()));
        clip.appearance.elytra.set(skin.elytra() == null ? null : capture(skin.elytra().texturePath()));
        clip.appearance.parts.set(parts());
        clip.appearance.slim.set(skin.model() == PlayerModelType.SLIM);
        clip.appearance.formBody.set(formBody());
        clip.appearance.leftHanded.set(player.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT);
        clip.appearance.leftSleeve.set(player.isModelPartShown(PlayerModelPart.LEFT_SLEEVE));
        clip.appearance.rightSleeve.set(player.isModelPartShown(PlayerModelPart.RIGHT_SLEEVE));
        clip.appearance.signature.set(signature());
    }

    private static String digest(String text)
    {
        return digest(text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    private static String digest(byte[] bytes)
    {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)); }
        catch (java.security.NoSuchAlgorithmException error) { throw new IllegalStateException(error); }
    }

    private static Link capture(Identifier id)
    {
        java.nio.file.Path temporary = null;
        try
        {
            var directory = BBSMod.getAssetsPath("recorded_skins").toPath();
            Files.createDirectories(directory);
            temporary = Files.createTempFile(directory, "skin-", ".tmp");
            var mc = Minecraft.getInstance();
            var texture = mc.getTextureManager().getTexture(id);
            if (texture instanceof DynamicTexture dynamic && dynamic.getPixels() != null && !dynamic.getPixels().isClosed())
                dynamic.getPixels().writeToFile(temporary);
            else
            {
                var resource = mc.getResourceManager().getResource(id);
                if (resource.isPresent())
                {
                    try (var input = resource.get().open()) { Files.copy(input, temporary, StandardCopyOption.REPLACE_EXISTING); }
                }
                else
                {
                    var gpu = texture.getTexture();
                    var pixels = new mchorse.bbs_mod.utils.resources.Pixels(SkinTextureReadback.read(texture), gpu.getWidth(0), gpu.getHeight(0));
                    try { Files.write(temporary, mchorse.bbs_mod.utils.resources.PixelsImageBridge.toPNGBytes(pixels)); }
                    finally { pixels.delete(); }
                }
            }
            String name = digest(Files.readAllBytes(temporary)) + ".png";
            Files.move(temporary, directory.resolve(name), StandardCopyOption.REPLACE_EXISTING);
            return Link.assets("recorded_skins/" + name);
        }
        catch (Exception error) { throw new IllegalStateException("Cannot record player skin " + id, error); }
        finally
        {
            try { if (temporary != null) Files.deleteIfExists(temporary); }
            catch (java.io.IOException error) { org.apache.logging.log4j.LogManager.getLogger("bbs/player-appearance").warn("Cannot remove incomplete skin", error); }
        }
    }

    public static boolean slim(MobForm form, IEntity source, float delta)
    {
        if (!form.isPlayer() || form.texture.get() != null || source == null) return form.slim.get();
        var view = PlayerActionState.view(source, delta);
        return view == null || view.clip().appearance.formBody.get() || view.clip().appearance.body.get() == null
            ? form.slim.get() : view.clip().appearance.slim.get();
    }

    public static net.minecraft.world.entity.HumanoidArm mainArm(IEntity source, net.minecraft.world.entity.HumanoidArm fallback)
    {
        var view = source == null ? null : PlayerActionState.view(source, 0F);
        return view == null || view.clip().appearance.body.get() == null ? fallback
            : view.clip().appearance.leftHanded.get() ? net.minecraft.world.entity.HumanoidArm.LEFT : net.minecraft.world.entity.HumanoidArm.RIGHT;
    }

    public static void applyBody(AvatarRenderState state, IEntity source, float delta)
    {
        var view = source == null ? null : PlayerActionState.view(source, delta);
        if (view != null && view.clip().appearance.formBody.get()) return;
        apply(state, source, delta);
    }

    public static void apply(AvatarRenderState state, IEntity source, float delta)
    {
        if (source == null) return;
        var view = PlayerActionState.view(source, delta);
        if (view == null) return;
        var appearance = view.clip().appearance;
        Link body = appearance.body.get();
        boolean slim = appearance.slim.get();
        if (source.getForm() instanceof MobForm form && form.isPlayer() && form.texture.get() != null)
        {
            body = form.texture.get(); slim = form.slim.get();
        }
        if (body == null) return;
        state.skin = PlayerSkin.insecure(texture(body), texture(appearance.cape.get()), texture(appearance.elytra.get()),
            slim ? PlayerModelType.SLIM : PlayerModelType.WIDE);
        state.mainArm = mainArm(source, state.mainArm);
        state.showLeftSleeve = appearance.leftSleeve.get(); state.showRightSleeve = appearance.rightSleeve.get();
        int parts = appearance.parts.get();
        state.showHat = (parts & PlayerModelPart.HAT.getMask()) != 0;
        state.showJacket = (parts & PlayerModelPart.JACKET.getMask()) != 0;
        state.showLeftPants = (parts & PlayerModelPart.LEFT_PANTS_LEG.getMask()) != 0;
        state.showRightPants = (parts & PlayerModelPart.RIGHT_PANTS_LEG.getMask()) != 0;
        state.showCape = (parts & PlayerModelPart.CAPE.getMask()) != 0;
    }

    private static ClientAsset.Texture texture(Link link)
    {
        if (link == null) return null;
        Identifier id = Identifier.fromNamespaceAndPath("bbs", "recorded_player/" + digest(link.toString()));
        if (registered == null) registered = new HashSet<>();
        var textures = Minecraft.getInstance().getTextureManager();
        if (registered.add(id)) textures.register(id, new mchorse.bbs_mod.utils.iris.IrisTextureWrapper(link,
            textures.getTexture(net.minecraft.client.renderer.texture.MissingTextureAtlasSprite.getLocation()), 0));
        return new ClientAsset.ResourceTexture(id, id);
    }
}
