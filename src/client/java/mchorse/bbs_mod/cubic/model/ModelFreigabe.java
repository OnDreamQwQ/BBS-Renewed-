package mchorse.bbs_mod.cubic.model;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.model.bobj.BOBJModel;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Gibt geladene Modelle frei, die eine Weile niemand gezeichnet hat. Der ModelManager hielt jedes Modell
 * bis zum Neuladen aller Ressourcen: im RAM-Durchlauf 2026-10-18 blieben nach dem Schliessen des Films
 * 1,2 GB stehen. Gezeichnete Formen fragen {@link ModelManager#getModel} in jedem Bild, das haelt ihr
 * Modell frisch; ein freigegebenes Modell laedt {@code getModel} beim naechsten Zugriff wie gewohnt nach.
 *
 * <p>Freigegeben wird auf dem Render-Thread (Client-Tick) mit denselben Schritten wie
 * {@link ModelManager#close}: Instanz-VAOs und die BOBJ-Wurzel.</p>
 */
public final class ModelFreigabe
{
    private static final Map<String, Long> ZULETZT = new ConcurrentHashMap<>();
    private static ValueInt sekunden;
    private static long naechstePruefung;

    private ModelFreigabe()
    {}

    /** Nach wie vielen Sekunden ohne Zugriff ein Modell freigegeben wird; 0 = nie */
    public static int sekunden()
    {
        if (sekunden == null)
        {
            BBSMod.setupConfig(Icons.GEAR, "model_memory", BBSMod.getSettingsPath("model_memory.json"), builder ->
            {
                builder.category("unload");
                sekunden = builder.getInt("unused_seconds", 120, 0, 3600);
            });
        }

        return sekunden.get();
    }

    static void anmelden(ModelManager manager)
    {
        ClientTickEvents.END_CLIENT_TICK.register((client) -> pruefen(manager));
    }

    static void genutzt(String id)
    {
        ZULETZT.put(id, System.currentTimeMillis());
    }

    private static void pruefen(ModelManager manager)
    {
        long jetzt = System.currentTimeMillis();
        int frist = sekunden();

        if (frist <= 0 || jetzt < naechstePruefung)
        {
            return;
        }

        naechstePruefung = jetzt + 5000L;

        List<String> alt = new ArrayList<>();

        synchronized (manager)
        {
            for (Map.Entry<String, ModelInstance> e : manager.models.entrySet())
            {
                Long zuletzt = ZULETZT.get(e.getKey());

                /* null = Laden laeuft noch: nicht anfassen, der Lader veroeffentlicht gleich */
                if (e.getValue() != null && (zuletzt == null || jetzt - zuletzt > frist * 1000L))
                {
                    alt.add(e.getKey());
                }
            }

            for (String id : alt)
            {
                ModelInstance model = manager.models.remove(id);

                ZULETZT.remove(id);
                model.delete();

                if (model.getModel() instanceof BOBJModel wurzel)
                {
                    wurzel.delete();
                }
            }
        }

        if (!alt.isEmpty())
        {
            System.out.println("[model_memory] freigegeben nach " + frist + " s ohne Zugriff: " + alt);
        }
    }
}
