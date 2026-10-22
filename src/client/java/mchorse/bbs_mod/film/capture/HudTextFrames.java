package mchorse.bbs_mod.film.capture;

import com.google.gson.*;
import mchorse.bbs_mod.actions.types.HudRecordingClip;
import mchorse.bbs_mod.mixin.client.GuiGraphicsExtractorAccessor;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.utils.colors.Colors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.state.gui.GuiTextRenderState;
import net.minecraft.network.chat.*;
import org.joml.Matrix3x2f;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.util.*;

/** Native text layout and fading are sampled independently from editable message contents. */
final class HudTextFrames
{
    record Draw(int text, float[] pose, int x, int y, int color, int background, boolean shadow, int[] scissor) {}
    record Frame(float tick, int scale, List<Draw> draws) {}
    private static final Map<String, List<Frame>> CACHE = new HashMap<>();
    private static final Map<String, Field> FIELDS = new HashMap<>();

    private HudTextFrames() {}

    static Frame capture(HudRecordingClip clip, Collection<Object> elements, float tick)
    {
        var draws = new ArrayList<Draw>();
        for (Object element : elements)
        {
            if (!(element instanceof GuiTextRenderState text)) continue;
            var component = Component.empty();
            var run = new StringBuilder();
            var previousStyle = new Style[] {Style.EMPTY};
            ((net.minecraft.util.FormattedCharSequence) read(text, "text")).accept((index, style, codePoint) ->
            {
                if (!style.equals(previousStyle[0]) && !run.isEmpty())
                {
                    component.append(Component.literal(run.toString()).withStyle(previousStyle[0]));
                    run.setLength(0);
                }
                previousStyle[0] = style;
                run.appendCodePoint(codePoint);
                return true;
            });
            if (!run.isEmpty()) component.append(Component.literal(run.toString()).withStyle(previousStyle[0]));
            String json = ComponentSerialization.CODEC.encodeStart(com.mojang.serialization.JsonOps.INSTANCE, component).getOrThrow().toString();
            int key = -1;
            var values = clip.texts.getList();
            for (int i = 0; i < values.size(); i++) if (values.get(i).original.get().equals(json)) { key = i; break; }
            if (key < 0)
            {
                key = values.size();
                var value = new HudRecordingClip.Text(String.valueOf(key));
                value.original.set(json);
                value.text.set(component.getString());
                clip.texts.add(value);
            }
            var scissor = text.scissor;
            draws.add(new Draw(key, new Matrix3x2f(text.pose).get(new float[6]), (int) read(text, "x"), (int) read(text, "y"),
                (int) read(text, "color"), (int) read(text, "backgroundColor"), (boolean) read(text, "dropShadow"),
                scissor == null ? null : new int[] {scissor.left(), scissor.top(), scissor.width(), scissor.height()}));
        }
        return new Frame(tick, Minecraft.getInstance().gameRenderer.gameRenderState().windowRenderState.guiScale, draws);
    }

    static void draw(Batcher2D batcher, HudRecordingClip clip, float tick, float opacity, float x, float y, float w, float h,
                     int sourceWidth, int sourceHeight) throws Exception
    {
        String source = clip.source.get();
        List<Frame> frames = CACHE.get(source);
        if (frames == null)
        {
            var path = mchorse.bbs_mod.BBSMod.getAssetsPath(source + "/text-frames.json").toPath();
            if (!Files.exists(path) && GuiRecordingWriter.isSaving(source)) return;
            frames = Arrays.asList(new Gson().fromJson(Files.readString(path), Frame[].class));
            if (frames.isEmpty()) throw new IllegalStateException("Empty recorded HUD text layout");
            CACHE.put(source, frames);
        }
        int left = 0, right = frames.size() - 1;
        while (left < right)
        {
            int middle = (left + right + 1) >>> 1;
            if (frames.get(middle).tick <= tick) left = middle; else right = middle - 1;
        }
        Frame frame = frames.get(left);
        var graphics = batcher.getContext();
        var state = ((GuiGraphicsExtractorAccessor) graphics).bbs$getGuiRenderState();
        var pose = graphics.pose();
        pose.pushMatrix();
        try
        {
            pose.translate(x, y);
            pose.scale(w / sourceWidth * frame.scale, h / sourceHeight * frame.scale);
            for (Draw draw : frame.draws)
            {
                if (draw.text < 0 || draw.text >= clip.texts.getList().size()) throw new IllegalStateException("Missing editable HUD text");
                var text = clip.texts.getList().get(draw.text);
                var original = ComponentSerialization.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE, JsonParser.parseString(text.original.get())).getOrThrow();
                var baseStyle = new Style[] {Style.EMPTY};
                original.getVisualOrderText().accept((index, style, codePoint) -> { baseStyle[0] = style; return false; });
                Component component = text.text.get().equals(original.getString()) ? original : Component.literal(text.text.get()).withStyle(baseStyle[0]);
                net.minecraft.util.FormattedCharSequence sequence = component.getVisualOrderText();
                if (!text.recordedColor.get())
                {
                    var styled = sequence;
                    sequence = sink -> styled.accept((index, style, codePoint) -> sink.accept(index, style.withColor(text.color.get() & 0xffffff), codePoint));
                }
                int color = text.recordedColor.get() ? draw.color : (draw.color & 0xff000000) | (text.color.get() & 0xffffff);
                color = Colors.mulA(color, opacity * (text.recordedColor.get() ? 1F : Colors.getA(text.color.get())));
                var matrix = new Matrix3x2f(pose).mul(new Matrix3x2f().set(draw.pose));
                net.minecraft.client.gui.navigation.ScreenRectangle scissor = null;
                if (draw.scissor != null)
                    scissor = new net.minecraft.client.gui.navigation.ScreenRectangle(draw.scissor[0], draw.scissor[1], draw.scissor[2], draw.scissor[3])
                        .transformAxisAligned(new Matrix3x2f(pose));
                float pixels = (float) Math.hypot(matrix.m00(), matrix.m01()) * Minecraft.getInstance().getWindow().getGuiScale();
                var font = text.font.get() == null ? null : mchorse.bbs_mod.fonts.FontManager.get().get(text.font.get(), text.fontSize.get(), pixels);
                if (font == null && text.font.get() != null && !text.font.get().path.isEmpty())
                    throw new IllegalStateException("Recorded HUD font unavailable: " + text.font.get());
                if (font == null)
                {
                    matrix.translate(draw.x, draw.y).scale(text.fontSize.get() / 9F).translate(-draw.x, -draw.y);
                }
                else
                {
                    var styled = sequence;
                    sequence = sink -> styled.accept((index, style, codePoint) -> sink.accept(index, style.withFont(font.description), codePoint));
                }
                state.addText(new GuiTextRenderState(Minecraft.getInstance().font, sequence, matrix,
                    draw.x, draw.y, color, Colors.mulA(draw.background, opacity), draw.shadow, false, scissor));
            }
        }
        finally { pose.popMatrix(); }
    }

    private static Object read(GuiTextRenderState state, String name)
    {
        try
        {
            Field field = FIELDS.get(name);
            if (field == null) { field = GuiTextRenderState.class.getDeclaredField(name); field.setAccessible(true); FIELDS.put(name, field); }
            return field.get(state);
        }
        catch (ReflectiveOperationException error) { throw new IllegalStateException("Minecraft HUD text changed: " + name, error); }
    }
}
