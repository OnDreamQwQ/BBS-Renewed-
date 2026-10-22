package mchorse.bbs_mod.cubic.render.vao;

import mchorse.bbs_mod.bobj.BOBJLoader;

import java.util.ArrayList;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Das indizierte Packen je Quell-Mesh nur einmal: {@code BOBJModel.setup()} legt die VAOs bei jedem Aufruf
 * neu an, das Packen brauchte dafuer jedes Mal die Flaechenliste des Parsers. Am Moggity-Film hielten
 * 626 000 {@code Face} samt {@code IndexGroup} so rund 65 MB fest (RAM-Durchlauf 2026-10-18). Mit dem
 * gespeicherten Ergebnis wird die Liste nach dem ersten Packen losgelassen.
 *
 * <p>Schwache Schluessel: faellt das Modell weg, faellt sein Pack-Ergebnis mit.</p>
 */
final class BOBJPackSpeicher
{
    private static final Map<BOBJLoader.CompiledData, BOBJIndexedData> GEPACKT = new WeakHashMap<>();

    private BOBJPackSpeicher()
    {}

    static synchronized BOBJIndexedData pack(BOBJLoader.CompiledData quelle)
    {
        BOBJIndexedData fertig = GEPACKT.get(quelle);

        if (fertig == null)
        {
            fertig = BOBJIndexedData.pack(quelle);
            GEPACKT.put(quelle, fertig);
            quelle.mesh.faces = new ArrayList<>();
        }

        return fertig;
    }
}
