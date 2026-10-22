package mchorse.bbs_mod.ui.film.replays.multi;

import java.util.function.Supplier;

/** Separates local editor gestures from explicitly addressed automation writes. */
final class ReplayEditInput
{
    private static final ThreadLocal<Integer> depth = ThreadLocal.withInitial(() -> 0);

    private ReplayEditInput() {}

    static boolean active() { return depth.get() > 0; }

    static boolean run(Supplier<Boolean> action)
    {
        depth.set(depth.get() + 1);
        try { return action.get(); }
        finally { depth.set(depth.get() - 1); }
    }
}
