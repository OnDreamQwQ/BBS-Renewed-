package mchorse.bbs_mod.camera.clips.misc;

import mchorse.bbs_mod.film.replays.ReplayHudVitals;
import mchorse.bbs_mod.forms.entities.IEntity;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;

/** Restore attributes as well as values, before the outer tracker restores player health. */
public final class TrackedHudVitals implements AutoCloseable
{
    private final LocalPlayer player;
    private final AttributeInstance maxHealth;
    private final AttributeInstance maxAbsorption;
    private final float health;
    private final float absorption;
    private final int air;
    private TrackedWaterEyes eyes;
    private boolean closed;

    public static TrackedHudVitals open(LocalPlayer player, IEntity source)
    {
        TrackedHudVitals scope = new TrackedHudVitals(player);
        try
        {
            ReplayHudVitals.Sample sample = ReplayHudVitals.get(source);
            AttributeInstance maxHealth = player.getAttribute(Attributes.MAX_HEALTH);
            AttributeInstance maxAbsorption = player.getAttribute(Attributes.MAX_ABSORPTION);
            maxHealth.removeModifiers();
            maxHealth.setBaseValue(Math.max(1F, sample.maxHealth()));
            maxAbsorption.removeModifiers();
            maxAbsorption.setBaseValue(Math.max(0F, sample.absorption()));
            player.setHealth(source.getHealth());
            player.setAbsorptionAmount(Math.max(0F, sample.absorption()));
            player.setAirSupply(sample.air());
            scope.eyes = new TrackedWaterEyes(player, sample.submerged());
            return scope;
        }
        catch (Throwable error)
        {
            try { scope.close(); }
            catch (Throwable restore) { error.addSuppressed(restore); }
            throw new IllegalStateException("Cannot extract recorded HUD vitals", error);
        }
    }

    private TrackedHudVitals(LocalPlayer player)
    {
        this.player = player;
        this.maxHealth = new AttributeInstance(Attributes.MAX_HEALTH, value -> {});
        this.maxAbsorption = new AttributeInstance(Attributes.MAX_ABSORPTION, value -> {});
        this.maxHealth.replaceFrom(player.getAttribute(Attributes.MAX_HEALTH));
        this.maxAbsorption.replaceFrom(player.getAttribute(Attributes.MAX_ABSORPTION));
        this.health = player.getHealth();
        this.absorption = player.getAbsorptionAmount();
        this.air = player.getAirSupply();
    }

    @Override
    public void close()
    {
        if (this.closed) return;
        this.player.getAttribute(Attributes.MAX_HEALTH).replaceFrom(this.maxHealth);
        this.player.getAttribute(Attributes.MAX_ABSORPTION).replaceFrom(this.maxAbsorption);
        this.player.setHealth(this.health);
        this.player.setAbsorptionAmount(this.absorption);
        this.player.setAirSupply(this.air);
        try { if (this.eyes != null) this.eyes.close(); }
        catch (ReflectiveOperationException error) { throw new IllegalStateException("Cannot restore HUD water state", error); }
        this.closed = true;
    }
}
