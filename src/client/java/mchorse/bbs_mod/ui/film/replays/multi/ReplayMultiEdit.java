package mchorse.bbs_mod.ui.film.replays.multi;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.lang.ref.WeakReference;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

public final class ReplayMultiEdit
{
    private static final Map<Film, WeakReference<Session>> sessions = new WeakHashMap<>();
    public static ValueBoolean enabled;
    public static ValueBoolean relative;

    private ReplayMultiEdit() {}

    /** Explicit actor API writes and modal batch tools already address their own targets. */
    public static boolean ui(java.util.function.Supplier<Boolean> action)
    {
        return ReplayEditInput.run(action);
    }

    public static void register()
    {
        if (enabled != null) return;
        BBSMod.setupConfig(Icons.SETTINGS, "replay_multi_edit", BBSMod.getSettingsPath("replay_multi_edit.json"), builder ->
        {
            builder.category("general");
            enabled = builder.getBoolean("enabled", true);
            relative = builder.getBoolean("relative", true);
        });
        mchorse.bbs_mod.client.AddonRegister.VORSCHAU_EBENEN.add(UIMultiReplayBar::new);
    }

    public static void bind(UIFilmPanel panel)
    {
        Film film = panel.getData();
        if (film == null) return;
        Session existing = sessions.containsKey(film) ? sessions.get(film).get() : null;
        if (existing != null) { existing.panel = panel; return; }
        Session session = new Session(film, panel);
        sessions.put(film, new WeakReference<>(session));
        film.preCallback(session::before);
        film.postCallback(session::after);
    }

    private static final class Session
    {
        final Film film;
        UIFilmPanel panel;
        boolean applying;
        final Map<KeyframeChannel, ReplayChannelChange> pending = new IdentityHashMap<>();

        Session(Film film, UIFilmPanel panel) { this.film = film; this.panel = panel; }

        private KeyframeChannel channel(BaseValue value)
        {
            if (this.applying || !ReplayEditInput.active() || enabled == null || !enabled.get() || this.panel.getData() != this.film
                || mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay.has(this.panel.getContext())) return null;
            while (value != null && !(value instanceof KeyframeChannel)) value = value.getParent();
            if (!(value instanceof KeyframeChannel channel)) return null;
            Replay active = this.panel.replayEditor.getReplay();
            return active != null && (channel.getParent() == active.keyframes || channel.getParent() == active.properties) ? channel : null;
        }

        void before(BaseValue value, int flag)
        {
            if ((flag & mchorse.bbs_mod.settings.values.IValueListener.FLAG_SILENT) != 0) return;
            KeyframeChannel channel = this.channel(value);
            if (channel == null || this.panel.replayEditor.replaysList.replays.getCurrentIndices().size() < 2) return;
            ReplayChannelChange change = this.pending.get(channel);
            /* endGesture sends a pre-only keyframe notification to seal Undo. It is not
             * an open mutation; a following edit must start from its own before-value. */
            if (change == null || change.depth == 0)
            {
                this.pending.remove(channel);
                change = this.pending.computeIfAbsent(channel, key -> new ReplayChannelChange(this.panel.replayEditor.getReplay(), key));
                List<Replay> selected = this.panel.replayEditor.replaysList.replays.getSelectedReplays();
                boolean activeSelected = false;
                try
                {
                    for (Replay target : selected)
                    {
                        if (target == change.replay) activeSelected = true;
                        else change.preflight(target);
                    }
                }
                catch (RuntimeException exception) { this.pending.remove(channel); throw exception; }
                if (!activeSelected) { this.pending.remove(channel); return; }
            }
            if (!seal(value, flag)) change.depth++;
        }

        void after(BaseValue value, int flag)
        {
            if ((flag & mchorse.bbs_mod.settings.values.IValueListener.FLAG_SILENT) != 0) return;
            KeyframeChannel channel = this.channel(value);
            ReplayChannelChange change = channel == null ? null : this.pending.get(channel);
            if (change == null) return;
            if (seal(value, flag)) { if (change.depth > 0) return; }
            else if (--change.depth > 0) return;
            this.pending.remove(channel);
            if (java.util.Objects.equals(change.before.toData(), channel.toData())) return;
            List<Replay> selected = this.panel.replayEditor.replaysList.replays.getSelectedReplays();
            this.applying = true;
            try
            {
                for (Replay target : selected) if (target != change.replay) change.apply(target, relative.get());
                if (this.panel.getController().editorController != null) this.panel.getController().editorController.update();
            }
            finally { this.applying = false; }
        }

        private static boolean seal(BaseValue value, int flag)
        {
            return value instanceof mchorse.bbs_mod.utils.keyframes.Keyframe
                && (flag & mchorse.bbs_mod.settings.values.IValueListener.FLAG_UNMERGEABLE) != 0;
        }
    }
}
