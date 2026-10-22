package mchorse.bbs_mod.ui.film.blocks;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.api.client.events.FilmEvents;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

/** Product entry point; no automation or diagnostic endpoints. */
public final class BlockTools
{
    public static ValueBoolean enabled;
    private static boolean registered;

    private BlockTools() {}

    public static void register()
    {
        if (registered) return;
        registered = true;
        mchorse.bbs_mod.client.AddonRegister.VORSCHAU_EBENEN.add(UIBlockSelection::new);
        BBSMod.setupConfig(Icons.BLOCK, "block_tools", BBSMod.getSettingsPath("block_tools.json"), builder ->
        {
            builder.category("general");
            enabled = builder.getBoolean("enabled", true);
        });
        FilmEvents.CREATED.register(BlockSourceMask::update);
        FilmEvents.TICK_BEFORE.register((controller, tick) -> BlockSourceMask.update(controller));
        FilmEvents.SHUTDOWN.register(BlockSourceMask::remove);
        ClientTickEvents.END_CLIENT_TICK.register(client -> BlockSourceMask.tick(client.level));
    }
}
