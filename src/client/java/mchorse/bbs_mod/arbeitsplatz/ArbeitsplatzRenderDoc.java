package mchorse.bbs_mod.arbeitsplatz;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * RenderDoc capture of ONE workplace's passes in the shared client, instead of a probe of its own (2026-10-20: GPU
 * debugging was a reason for probes). RenderDoc must be loaded before the GL context exists (LD_PRELOAD via
 * BBS_GEMEINSAM_RENDERDOC=1, tools/gemeinsamer-client.py); on Linux it cannot attach later. In-app API 1.6.0
 * (renderdoc_app.h): a struct of function pointers, a union counts as one slot. TriggerCapture takes the whole next
 * frame (window + this workplace; the others skip it): Start/EndFrameCapture around the workplace's passes caught an
 * empty frame on Vulkan, where the backend submits at frame end (2026-10-20). Render thread only.
 */
public final class ArbeitsplatzRenderDoc
{
    private static final int VERSION_1_6_0 = 10600;
    private static final int SET_CAPTURE_PATH = 11;
    private static final int GET_NUM_CAPTURES = 13;
    private static final int GET_CAPTURE = 14;
    private static final int TRIGGER = 15;
    private static final int LAENGSTENS_BILDER = 10;

    private static MemorySegment api;
    private static Arbeitsplatz ap;
    private static int vorher;
    private static int bilder;
    private static String ergebnis = "{\"ok\":false,\"error\":\"no capture yet\"}";

    private ArbeitsplatzRenderDoc()
    {}

    /** @return null when the next frame of the workplace is captured, otherwise why not */
    public static String anfordern(Arbeitsplatz wer, String pfad)
    {
        if (ap != null)
        {
            return "capture of " + ap.id + " is pending";
        }

        try
        {
            String grund = laden();

            if (grund != null)
            {
                return grund;
            }

            if (pfad != null && !pfad.isEmpty())
            {
                aufrufen(SET_CAPTURE_PATH, FunctionDescriptor.ofVoid(ValueLayout.ADDRESS), Arena.global().allocateFrom(pfad));
            }

            vorher = anzahl();
            aufrufen(TRIGGER, FunctionDescriptor.ofVoid());
        }
        catch (Throwable e)
        {
            return "RenderDoc API failed: " + e;
        }

        ap = wer;
        bilder = 0;
        ergebnis = "{\"ok\":true,\"laeuft\":true,\"arbeitsplatz\":\"" + wer.id + "\"}";

        return null;
    }

    /** The workplace to capture draws this frame, image request or not */
    public static boolean wartet(Arbeitsplatz wer)
    {
        return ap != null && wer == ap;
    }

    /** The other workplaces skip the captured frame */
    public static boolean ruht(Arbeitsplatz wer)
    {
        return ap != null && wer != ap;
    }

    /** After the workplace's GUI pass: the capture is written once the frame was presented */
    public static void ende(Arbeitsplatz wer)
    {
        if (ap != wer)
        {
            return;
        }

        try
        {
            if (anzahl() > vorher)
            {
                abschliessen("{\"ok\":true,\"laeuft\":false,\"arbeitsplatz\":\"" + wer.id + "\",\"datei\":" + new com.google.gson.Gson().toJson(letzteDatei()) + "}");
            }
            else if (++bilder > LAENGSTENS_BILDER)
            {
                abschliessen("{\"ok\":false,\"error\":\"no capture after " + LAENGSTENS_BILDER + " frames\"}");
            }
        }
        catch (Throwable e)
        {
            abschliessen("{\"ok\":false,\"error\":\"RenderDoc capture failed: " + e + "\"}");
        }
    }

    public static String ergebnis()
    {
        return ergebnis;
    }

    private static void abschliessen(String json)
    {
        ergebnis = json;
        ap = null;
    }

    /** Only the library that was preloaded: loading it now (after GL init) would hook nothing and could break GL */
    private static String laden() throws Throwable
    {
        if (api != null)
        {
            return null;
        }

        String lib = Files.readAllLines(Path.of("/proc/self/maps")).stream().filter((z) -> z.endsWith("librenderdoc.so"))
            .map((z) -> z.substring(z.indexOf('/'))).findFirst().orElse(null);

        if (lib == null)
        {
            return "RenderDoc is not loaded in this client: start it with BBS_GEMEINSAM_RENDERDOC=1 (it cannot attach after GL init on Linux)";
        }

        MemorySegment getApi = SymbolLookup.libraryLookup(Path.of(lib), Arena.global()).find("RENDERDOC_GetAPI").orElseThrow();
        MemorySegment aus = Arena.global().allocate(ValueLayout.ADDRESS);
        int ok = (int) Linker.nativeLinker().downcallHandle(getApi, FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.JAVA_INT, ValueLayout.ADDRESS))
            .invokeWithArguments(VERSION_1_6_0, aus);

        if (ok != 1)
        {
            return "RENDERDOC_GetAPI(1.6.0) returned " + ok;
        }

        api = aus.get(ValueLayout.ADDRESS, 0L).reinterpret(ValueLayout.ADDRESS.byteSize() * 32L);

        return null;
    }

    private static Object aufrufen(int slot, FunctionDescriptor art, Object... argumente) throws Throwable
    {
        MemorySegment funktion = api.getAtIndex(ValueLayout.ADDRESS, slot);

        return Linker.nativeLinker().downcallHandle(funktion, art).invokeWithArguments(argumente);
    }

    private static int anzahl() throws Throwable
    {
        return (int) aufrufen(GET_NUM_CAPTURES, FunctionDescriptor.of(ValueLayout.JAVA_INT));
    }

    private static String letzteDatei() throws Throwable
    {
        int anzahl = anzahl();

        try (Arena arena = Arena.ofConfined())
        {
            FunctionDescriptor art = FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS);
            MemorySegment laenge = arena.allocate(ValueLayout.JAVA_INT);
            MemorySegment zeit = arena.allocate(ValueLayout.JAVA_LONG);

            aufrufen(GET_CAPTURE, art, anzahl - 1, MemorySegment.NULL, laenge, zeit);

            MemorySegment name = arena.allocate(laenge.get(ValueLayout.JAVA_INT, 0L) + 1L);

            aufrufen(GET_CAPTURE, art, anzahl - 1, name, laenge, zeit);

            return name.getString(0L);
        }
    }
}
