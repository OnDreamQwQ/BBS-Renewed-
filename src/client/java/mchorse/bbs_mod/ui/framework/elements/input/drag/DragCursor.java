package mchorse.bbs_mod.ui.framework.elements.input.drag;

import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.ui.framework.UIContext;
import net.minecraft.client.Minecraft;
import org.lwjgl.sdl.SDLError;
import org.lwjgl.sdl.SDLMouse;
import org.lwjgl.sdl.SDLVideo;
import org.lwjgl.system.MemoryStack;

/**
 * The cursor a running drag reads, as opposed to the one the mouse is at.
 *
 * <p>Window wrapping preserves virtual progress. Shift slows the gesture: the cursor advances
 * at {@link DragStrategy#FINE_DRAG_FACTOR} of the real one and the rest of the motion piles
 * into a lag offset, so releasing Shift resumes 1:1 without a jump. And a drag can be started
 * on a frame that has no cursor at all — controlling an actor pins the UI pointer to -1/-1 and
 * only releases it once an edit is running — in which case the anchor has to be planted again
 * on the first frame that carries one.
 *
 * <p>Every ray gesture reads through {@link #x}/{@link #y}, so they all slow uniformly without
 * a line of per-mode code.
 */
public class DragCursor
{
    private float offsetX;
    private float offsetY;
    private int wrapOffsetX;
    private int wrapOffsetY;
    private int lastX;
    private int lastY;
    private boolean hasLast;
    private boolean reanchor;
    private long grabbedWindow;
    private boolean previousGrab;
    private float nativeX;
    private float nativeY;

    /** Existing settings survive hotswap; add the new value to their original group. */
    public static boolean continuousEnabled()
    {
        ValueGroup group = (ValueGroup) BBSSettings.transformBlenderFeedback.getParent();

        if (group.get("continuous_grab") == null)
        {
            group.add(new ValueBoolean("continuous_grab", true));
        }

        return ((ValueBoolean) group.get("continuous_grab")).get();
    }

    public boolean read(UIContext context)
    {
        long window = Window.getWindow();

        if (!Minecraft.getInstance().getWindow().isFocused() || SDLMouse.SDL_GetMouseFocus() != window)
        {
            return false;
        }

        if (continuousEnabled() && this.grabbedWindow == 0L)
        {
            this.previousGrab = SDLVideo.SDL_GetWindowMouseGrab(window);

            if (!SDLVideo.SDL_SetWindowMouseGrab(window, true))
            {
                throw new IllegalStateException("Cannot confine transform cursor: " + SDLError.SDL_GetError());
            }

            this.grabbedWindow = window;
        }
        else if (!continuousEnabled())
        {
            this.release();
        }

        try (MemoryStack stack = MemoryStack.stackPush())
        {
            java.nio.FloatBuffer x = stack.mallocFloat(1);
            java.nio.FloatBuffer y = stack.mallocFloat(1);
            SDLMouse.SDL_GetMouseState(x, y);
            this.nativeX = x.get(0);
            this.nativeY = y.get(0);
        }

        context.mouseX = uiCoordinate(this.nativeX, context.menu.width, Minecraft.getInstance().getWindow().getScreenWidth());
        context.mouseY = uiCoordinate(this.nativeY, context.menu.height, Minecraft.getInstance().getWindow().getScreenHeight());

        return true;
    }

    public boolean wrap(UIContext context)
    {
        if (this.grabbedWindow == 0L)
        {
            return false;
        }

        int width = Minecraft.getInstance().getWindow().getScreenWidth();
        int height = Minecraft.getInstance().getWindow().getScreenHeight();
        int x = wrapCoordinate(this.nativeX, width);
        int y = wrapCoordinate(this.nativeY, height);

        if (x < 0 && y < 0)
        {
            return false;
        }

        float targetX = x < 0 ? this.nativeX : x;
        float targetY = y < 0 ? this.nativeY : y;
        int uiX = uiCoordinate(targetX, context.menu.width, width);
        int uiY = uiCoordinate(targetY, context.menu.height, height);

        SDLMouse.SDL_WarpMouseInWindow(this.grabbedWindow, targetX, targetY);
        this.wrapped(context.mouseX, context.mouseY, uiX, uiY);
        context.mouseX = uiX;
        context.mouseY = uiY;

        return true;
    }

    public static int wrapCoordinate(double coordinate, int extent)
    {
        return extent <= 12 ? -1 : coordinate <= 5 ? extent - 6 : coordinate >= extent - 5 ? 6 : -1;
    }

    public static int uiCoordinate(double coordinate, int uiExtent, int windowExtent)
    {
        return (int) Math.floor(coordinate * uiExtent / Math.max(1, windowExtent));
    }

    public void release()
    {
        if (this.grabbedWindow != 0L)
        {
            long window = this.grabbedWindow;
            this.grabbedWindow = 0L;

            if (!SDLVideo.SDL_SetWindowMouseGrab(window, this.previousGrab))
            {
                throw new IllegalStateException("Cannot restore transform cursor grab: " + SDLError.SDL_GetError());
            }
        }
    }

    /** Drop the tracking; the next frame anchors afresh. */
    public void forget()
    {
        this.hasLast = false;
        this.reanchor = false;
    }

    /** Start a new gesture, or anchor the first frame that has a real pointer position. */
    public void anchor(int mouseX, int mouseY)
    {
        this.offsetX = 0F;
        this.offsetY = 0F;
        this.wrapOffsetX = 0;
        this.wrapOffsetY = 0;
        this.lastX = mouseX;
        this.lastY = mouseY;
        this.hasLast = true;
    }

    /** Carry the virtual cursor into this frame, damping it while Shift is held.
     *  {@code fineFactor} is the gesture's precision speed (Blender: 1/10, but
     *  1/30 for angle/trackball gestures). */
    public void advance(int mouseX, int mouseY, float fineFactor)
    {
        if (!this.hasLast)
        {
            this.anchor(mouseX, mouseY);

            return;
        }

        if (Window.isShiftPressed())
        {
            float keep = 1F - fineFactor;

            this.offsetX += (mouseX - this.lastX) * keep;
            this.offsetY += (mouseY - this.lastY) * keep;
        }

        this.lastX = mouseX;
        this.lastY = mouseY;
    }

    public int x(int mouseX)
    {
        return Math.round(this.rawX(mouseX) - this.offsetX);
    }

    public int y(int mouseY)
    {
        return Math.round(this.rawY(mouseY) - this.offsetY);
    }

    public int rawX(int mouseX)
    {
        return mouseX - this.wrapOffsetX;
    }

    public int rawY(int mouseY)
    {
        return mouseY - this.wrapOffsetY;
    }

    /** Move only the visible pointer; the strategy keeps its continuous virtual position. */
    public void wrapped(int fromX, int fromY, int toX, int toY)
    {
        this.wrapOffsetX += toX - fromX;
        this.wrapOffsetY += toY - fromY;
        this.lastX = toX;
        this.lastY = toY;
    }

    /** Numeric input ends without discarding distance accumulated across window edges. */
    public void resume(int mouseX, int mouseY)
    {
        this.offsetX = 0F;
        this.offsetY = 0F;
        this.lastX = mouseX;
        this.lastY = mouseY;
        this.hasLast = true;
    }

    /**
     * Note whether the drag was anchored without a cursor. Left alone, the whole distance
     * between that placeholder and the pointer's real position arrives as one step on the first
     * frame that has one (measured: 7.8 radians before the mouse had moved at all).
     */
    public void armReanchor(int mouseX, int mouseY)
    {
        this.anchor(mouseX, mouseY);
        this.reanchor = mouseX < 0 || mouseY < 0;
    }

    /**
     * Whether this frame must re-plant the anchor instead of advancing the gesture. True at most
     * once per drag, on the first frame that carries a cursor.
     */
    public boolean claimReanchor(int mouseX, int mouseY)
    {
        if (!this.reanchor || mouseX < 0 || mouseY < 0)
        {
            return false;
        }

        this.reanchor = false;
        this.anchor(mouseX, mouseY);

        return true;
    }
}
