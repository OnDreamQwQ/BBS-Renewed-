package mchorse.bbs_mod.actions.types;

import mchorse.bbs_mod.actions.SuperFakePlayer;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.utils.clips.Clip;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.component.SwingAnimation;

public class SwipeActionClip extends ActionClip
{
    public SwipeActionClip() { recorded(); }

    public RecordedSwingData recorded()
    {
        if (get("native_swing") instanceof RecordedSwingData data) return data;
        var data = new RecordedSwingData();
        add(data);
        return data;
    }

    @Override
    public boolean isClient()
    {
        return true;
    }

    @Override
    protected void applyClientAction(IEntity entity, Film film, Replay replay, int tick)
    {
        if (!recorded().recorded.get()) entity.swingArm();
    }

    @Override
    public void applyAction(LivingEntity actor, SuperFakePlayer player, Film film, Replay replay, int tick)
    {
        super.applyAction(actor, player, film, replay, tick);

        if (actor != null)
        {
            var swing = recorded().recorded.get() ? recorded().description()
                : new LivingEntity.SwingDescription(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, SwingAnimation.DEFAULT.duration());
            actor.swing(swing.hand(), swing.animation(), true);
        }
    }

    @Override
    protected Clip create()
    {
        return new SwipeActionClip();
    }

    @Override public void shiftLeft(int tick)
    {
        if (recorded().recorded.get()) recorded().offset.set(Math.max(0F, recorded().offset.get() + (tick - this.tick.get()) * recorded().speed.get()));
    }

    @Override protected void breakDownClip(Clip original, int ticks)
    {
        super.breakDownClip(original, ticks);
        if (recorded().recorded.get()) recorded().offset.set(((SwipeActionClip) original).recorded().offset.get() + ticks * recorded().speed.get());
    }
}
