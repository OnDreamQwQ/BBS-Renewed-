package mchorse.bbs_mod.arbeitsplatz;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.time.LocalDate;
import java.util.stream.Stream;

/** Files of the Aufzeichner: one JSON line per event, one file per day, seven days kept */
public final class AufzeichnerDatei
{
    private static final int TAGE = 7;

    private AufzeichnerDatei()
    {}

    public static long rssMb()
    {
        try
        {
            for (String zeile : Files.readAllLines(Paths.get("/proc/self/status")))
            {
                if (zeile.startsWith("VmRSS:"))
                {
                    return Long.parseLong(zeile.replaceAll("[^0-9]", "")) / 1024L;
                }
            }
        }
        catch (IOException | RuntimeException e)
        {
            /* Not Linux: no RSS */
        }

        return -1L;
    }

    public static void schreiben(String ordnerName, String zeile)
    {
        try
        {
            Path ordner = Paths.get(ordnerName);
            Path datei = ordner.resolve(LocalDate.now() + ".jsonl");

            if (!Files.exists(datei))
            {
                Files.createDirectories(ordner);
                aufraeumen(ordner);
            }

            Files.write(datei, (zeile + "\n").getBytes(StandardCharsets.UTF_8), StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        }
        catch (IOException e)
        {
            /* A full or unmounted disk must not stop the game */
        }
    }

    private static void aufraeumen(Path ordner) throws IOException
    {
        String grenze = LocalDate.now().minusDays(TAGE) + ".jsonl";

        try (Stream<Path> dateien = Files.list(ordner))
        {
            for (Path alt : dateien.filter((p) -> p.getFileName().toString().matches("\\d{4}-\\d{2}-\\d{2}\\.jsonl")
                && p.getFileName().toString().compareTo(grenze) < 0).toList())
            {
                Files.deleteIfExists(alt);
            }
        }
    }
}
