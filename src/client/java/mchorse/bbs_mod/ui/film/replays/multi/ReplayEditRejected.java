package mchorse.bbs_mod.ui.film.replays.multi;

/** A selection that cannot receive one coherent editor operation. */
public final class ReplayEditRejected extends RuntimeException
{
    public ReplayEditRejected(String message) { super(message); }
}
