package mchorse.bbs_mod.camera.clips.misc;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.controller.CameraWorkCameraController;
import mchorse.bbs_mod.camera.controller.ICameraController;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.ReplayZustaende;
import mchorse.bbs_mod.film.replays.ReplayHudEffects;
import mchorse.bbs_mod.forms.entities.IEntity;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;

/** Each nested HUD extraction restores its own player snapshot, including the outer HUD's values. */
public final class TrackedHudStatus implements AutoCloseable
{
    private final LocalPlayer player;
    private final AttributeInstance armor;
    private final int level;
    private final float progress;
    private final int displayTick;
    private final double hardcore;
    private TrackedHudVitals vitals;
    private TrackedHudEffects effects;
    private mchorse.bbs_mod.film.capture.PlayerHudClock clock;
    private mchorse.bbs_mod.film.capture.PlayerVehicleHud vehicle;
    private boolean closed;

    public static TrackedHudStatus open(LocalPlayer player, IEntity entity)
    {
        TrackedHudStatus scope = new TrackedHudStatus(player, entity);
        try
        {
            ReplayZustaende.HudSample sample = ReplayZustaende.hud(entity);
            AttributeInstance armor = player.getAttribute(Attributes.ARMOR);
            armor.removeModifiers();
            armor.setBaseValue(Math.max(0, sample.armor()));
            scope.vitals = TrackedHudVitals.open(player, entity);
            scope.effects = new TrackedHudEffects(player, entity);
            scope.clock = mchorse.bbs_mod.film.capture.PlayerHudClock.open(entity);
            scope.vehicle = mchorse.bbs_mod.film.capture.PlayerVehicleHud.open(entity);
            if (sample.experienceLevel() >= 0)
            {
                player.experienceLevel = sample.experienceLevel();
                player.experienceProgress = sample.experienceProgress();
                player.experienceDisplayStartTick = player.tickCount - sample.experienceDisplayAge();
            }
            else
            {
                ICameraController controller = BBSModClient.getCameraController().getCurrent();
                Film film = controller instanceof CameraWorkCameraController work && work.getContext().clips != null
                    && work.getContext().clips.getParent() instanceof Film value ? value : null;
                player.experienceLevel = film == null ? 0 : film.xpLevel.get();
                player.experienceProgress = film == null ? 0F : film.xpProgress.get();
                player.experienceDisplayStartTick = player.tickCount - 100;
            }
            return scope;
        }
        catch (Throwable error)
        {
            try { scope.close(); }
            catch (Throwable restore) { error.addSuppressed(restore); }
            throw new IllegalStateException("Cannot extract recorded HUD status", error);
        }
    }

    private TrackedHudStatus(LocalPlayer player, IEntity entity)
    {
        this.player = player;
        this.armor = new AttributeInstance(Attributes.ARMOR, value -> {});
        this.armor.replaceFrom(player.getAttribute(Attributes.ARMOR));
        this.level = player.experienceLevel;
        this.progress = player.experienceProgress;
        this.displayTick = player.experienceDisplayStartTick;
        this.hardcore = ReplayHudEffects.get(entity, "hardcore_hearts", Double.NaN);
    }

    public boolean hardcore(boolean fallback)
    {
        return Double.isNaN(this.hardcore) ? fallback : this.hardcore >= .5D;
    }

    public long healthMillis(long original) { return this.clock == null ? original : 0L; }

    @Override
    public void close()
    {
        if (this.closed) return;
        try
        {
            try { if (this.vehicle != null) this.vehicle.close(); }
            finally
            {
                try { if (this.clock != null) this.clock.close(); }
                finally
                {
                    try { if (this.effects != null) this.effects.close(); }
                    finally { if (this.vitals != null) this.vitals.close(); }
                }
            }
        }
        finally
        {
            this.player.experienceLevel = this.level;
            this.player.experienceProgress = this.progress;
            this.player.experienceDisplayStartTick = this.displayTick;
            this.player.getAttribute(Attributes.ARMOR).replaceFrom(this.armor);
            this.closed = true;
        }
    }
}
