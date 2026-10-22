package mchorse.bbs_mod.graphics.window;

/** A deferred pointer event keeps the modifiers from its press, without changing keyboard state. */
public final class PointerModifiers
{
    public static final int SHIFT = 1, CONTROL = 2, ALT = 4;
    private static final ThreadLocal<Integer> snapshot = new ThreadLocal<>();

    private PointerModifiers() {}

    public static int capture()
    {
        return (Window.isShiftPressed() ? SHIFT : 0) | (Window.isCtrlPressed() ? CONTROL : 0)
            | (Window.isAltPressed() ? ALT : 0);
    }

    public static boolean pressed(boolean actual, int flag)
    {
        Integer held = snapshot.get();
        return held == null ? actual : (held & flag) != 0;
    }

    public static void dispatch(int modifiers, Runnable action)
    {
        Integer previous = snapshot.get();
        snapshot.set(modifiers);
        try { action.run(); }
        finally
        {
            if (previous == null) snapshot.remove();
            else snapshot.set(previous);
        }
    }
}
