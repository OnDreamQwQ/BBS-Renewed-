package mchorse.bbs_mod.ui.film.replays.multi;

import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@SuppressWarnings({"rawtypes", "unchecked"})
final class ReplayChannelChange
{
    final KeyframeChannel source;
    final boolean property;
    final Replay replay;
    final KeyframeChannel before;
    final Map<Keyframe, Keyframe> keys = new IdentityHashMap<>();
    int depth;

    ReplayChannelChange(Replay replay, KeyframeChannel source)
    {
        this.replay = replay;
        this.source = source;
        this.property = source.getParent() == replay.properties;
        this.before = new KeyframeChannel("before", source.getFactory());
        this.before.fromData(source.toData());
        for (Object object : source.getKeyframes())
        {
            Keyframe key = (Keyframe) object;
            Keyframe copy = new Keyframe("before", source.getFactory());
            copy.copy(key);
            this.keys.put(key, copy);
        }
    }

    void apply(Replay target, boolean relative)
    {
        KeyframeChannel channel = this.resolve(target);
        if (channel == null || channel.getFactory() != this.source.getFactory()) return;
        channel.preNotify();
        try
        {
            List<Update> updates = new ArrayList<>();
            for (Object object : this.source.getKeyframes())
            {
                Keyframe key = (Keyframe) object;
                Keyframe old = this.keys.get(key);
                if (old != null && Objects.equals(old.toData(), key.toData())) continue;
                float oldTick = old == null ? key.getTick() : old.getTick();
                Object base = channel.getFactory().copy(channel.interpolate(oldTick, this.base(target)));
                Keyframe existing = at(channel, oldTick);
                MapType data = existing == null ? (MapType) key.toData().copy() : (MapType) existing.toData().copy();
                if (old != null) mergeMetadata(old, key, data);
                Object oldValue = old == null ? this.before.interpolate(key.getTick(), this.base(this.replay)) : old.getValue();
                Object value = Objects.equals(this.source.getFactory().toData(oldValue), this.source.getFactory().toData(key.getValue()))
                    ? base : ReplayValueDelta.apply(oldValue, key.getValue(), base, relative, this.source.getId().startsWith("scale_"));
                value = channel.getFactory().copy(value);
                data.putFloat("tick", key.getTick());
                data.put("value", channel.getFactory().toData(value));
                updates.add(new Update(oldTick, key.getTick(), value, data));
            }
            /* Read every peer value first: moved keys can overlap another key's old time. */
            boolean empty = channel.isEmpty();
            for (Map.Entry<Keyframe, Keyframe> old : this.keys.entrySet())
                if (!containsIdentity(this.source.getKeyframes(), old.getKey()) || old.getKey().getTick() != old.getValue().getTick())
                    removeAt(channel, old.getValue().getTick());
            if (empty && !updates.isEmpty())
            {
                float first = updates.stream().map(Update::oldTick).min(Float::compare).orElse(0F);
                float previous = Float.NEGATIVE_INFINITY;
                for (Object entry : this.before.getKeyframes())
                {
                    float tick = ((Keyframe) entry).getTick();
                    if (tick < first) previous = Math.max(previous, tick);
                }
                if (Float.isFinite(previous)) channel.insert(previous, channel.getFactory().copy(this.base(target)));
            }
            for (Update update : updates)
            {
                int index = channel.insert(update.tick, update.value);
                channel.get(index).fromData(update.data);
            }
            channel.sort();
            if (!this.before.getLoops().equals(this.source.getLoops()))
            {
                for (Object loop : new ArrayList<>(channel.getLoops()))
                    channel.removeLoop(((mchorse.bbs_mod.utils.keyframes.KeyframeLoop) loop).id());
                for (Object loop : this.source.getLoops()) channel.putLoop((mchorse.bbs_mod.utils.keyframes.KeyframeLoop) loop);
            }
        }
        finally { channel.postNotify(); }
    }

    private record Update(float oldTick, float tick, Object value, MapType data) {}

    void preflight(Replay target)
    {
        BaseValue value = this.property ? target.properties.get(this.source.getId()) : target.keyframes.get(this.source.getId());
        KeyframeChannel candidate = value instanceof KeyframeChannel channel ? channel : null;
        if (candidate == null && this.property && target.form.get() != null)
            candidate = new mchorse.bbs_mod.film.replays.FormProperties("validation").getOrCreate(target.form.get(), this.source.getId());
        if (candidate == null || candidate.getFactory() != this.source.getFactory())
            throw new ReplayEditRejected("A selected replay does not support track '" + this.source.getId() + "'. Select compatible replays.");
        if (this.property && this.source.getFactory() == mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories.POSE
            && this.replay.form.get() instanceof mchorse.bbs_mod.forms.forms.ModelForm a
            && target.form.get() instanceof mchorse.bbs_mod.forms.forms.ModelForm b && !a.model.get().equals(b.model.get()))
            throw new ReplayEditRejected("Pose editing requires matching rigs in the selection.");
        if (value == null) candidate.setParent(this.property ? target.properties : target.keyframes);
        if (mchorse.bbs_mod.film.Film.editGuard != null)
            mchorse.bbs_mod.film.Film.editGuard.accept((mchorse.bbs_mod.film.Film) this.replay.getRoot(), candidate);
    }

    private KeyframeChannel resolve(Replay target)
    {
        if (!this.property) return target.keyframes.get(this.source.getId()) instanceof KeyframeChannel channel ? channel : null;
        BaseValue value = target.properties.get(this.source.getId());
        if (value instanceof KeyframeChannel channel) return channel;
        target.properties.preNotify();
        try { return target.properties.getOrCreate(target.form.get(), this.source.getId()); }
        finally { target.properties.postNotify(); }
    }

    private Object base(Replay target)
    {
        BaseValue property = this.property ? FormUtils.getProperty(target.form.get(), this.source.getId()) : null;
        if (property instanceof BaseValueBasic value) return this.source.getFactory().copy(value.get());
        if (this.source.getId().startsWith("scale_")) return 1D;
        return this.source.getFactory().createEmpty();
    }

    private static boolean containsIdentity(List<Keyframe> list, Keyframe key)
    {
        for (Keyframe value : list) if (value == key) return true;
        return false;
    }

    private static Keyframe at(KeyframeChannel channel, float tick)
    {
        for (Object value : channel.getKeyframes()) if (((Keyframe) value).getTick() == tick) return (Keyframe) value;
        return null;
    }

    private static void removeAt(KeyframeChannel channel, float tick)
    {
        Keyframe key = at(channel, tick);
        if (key != null) channel.remove(channel.indexOf(key));
    }

    private static void mergeMetadata(Keyframe before, Keyframe after, MapType target)
    {
        MapType a = before.toData().asMap(), b = after.toData().asMap();
        java.util.Set<String> names = new java.util.HashSet<>(a.keys());
        names.addAll(b.keys());
        names.remove("value"); names.remove("tick");
        for (String name : names)
        {
            if (Objects.equals(a.get(name), b.get(name))) continue;
            if (b.has(name)) target.put(name, b.get(name).copy());
            else target.remove(name);
        }
    }
}
