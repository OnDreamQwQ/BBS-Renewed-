package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.actions.types.PlayerActionState;
import mchorse.bbs_mod.actions.types.PlayerViewClip;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Hud;
import net.minecraft.util.Util;
import java.lang.reflect.Field;

/** Vanilla owns the draw; these five history inputs belong to the take, not the observer. */
public final class PlayerHudClock implements AutoCloseable
{
    private static Field[] fields;
    private final Hud hud;
    private final Object[] saved;
    private boolean closed;

    private static Field[] fields()
    {
        if (fields == null)
        {
            String[] names = {"tickCount", "lastHealth", "displayHealth", "lastHealthTime", "healthBlinkTime"};
            Field[] resolved = new Field[names.length];
            try
            {
                for (int i = 0; i < names.length; i++)
                {
                    resolved[i] = Hud.class.getDeclaredField(names[i]);
                    resolved[i].setAccessible(true);
                }
                fields = resolved;
            }
            catch (ReflectiveOperationException error) { throw new IllegalStateException("Native HUD clock is unavailable", error); }
        }
        return fields;
    }

    private static Object[] snapshot(Hud hud)
    {
        Object[] result = new Object[fields().length];
        try { for (int i = 0; i < result.length; i++) result[i] = fields()[i].get(hud); }
        catch (IllegalAccessException error) { throw new IllegalStateException("Cannot read native HUD clock", error); }
        return result;
    }

    public static void record(PlayerViewClip clip, float time)
    {
        Object[] values = snapshot(Minecraft.getInstance().gui.hud);
        var data = clip.hudClock;
        sample(data.tick, time, ((Number) values[0]).doubleValue());
        sample(data.lastHealth, time, ((Number) values[1]).doubleValue());
        sample(data.displayHealth, time, ((Number) values[2]).doubleValue());
        sample(data.healthAge, time, Math.clamp(Util.getMillis() - (long) values[3], 0L, 1001L));
        sample(data.blinkRemaining, time, (long) values[4] - (int) values[0]);
    }

    private static void sample(KeyframeChannel<Double> channel, float time, double value)
    {
        channel.get(channel.insert(time, value)).getInterpolation().setInterp(Interpolations.CONST);
    }

    public static PlayerHudClock open(IEntity entity)
    {
        var view = PlayerActionState.view(entity, 0F);
        if (view == null || view.clip().hudClock.tick.isEmpty()) return null;
        return new PlayerHudClock(view);
    }

    private PlayerHudClock(PlayerActionState.View view)
    {
        this.hud = Minecraft.getInstance().gui.hud;
        this.saved = snapshot(this.hud);
        var data = view.clip().hudClock;
        float time = (float) Math.floor(view.clip().sourceTick(view.tick()));
        int tick = data.tick.interpolate(time).intValue();
        Object[] values = {tick, data.lastHealth.interpolate(time).intValue(), data.displayHealth.interpolate(time).intValue(),
            -data.healthAge.interpolate(time).longValue(), (long) tick + data.blinkRemaining.interpolate(time).longValue()};
        try { this.write(values); }
        catch (RuntimeException error) { this.close(); throw error; }
    }

    private void write(Object[] values)
    {
        try { for (int i = 0; i < values.length; i++) fields()[i].set(this.hud, values[i]); }
        catch (IllegalAccessException error) { throw new IllegalStateException("Cannot restore native HUD clock", error); }
    }

    @Override public void close()
    {
        if (this.closed) return;
        this.write(this.saved);
        this.closed = true;
    }
}
