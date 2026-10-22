package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.utils.PNGEncoder;
import mchorse.bbs_mod.utils.resources.Pixels;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.LinkedHashMap;

/** Immutable images may serve many timestamps; only the serial encoder touches this bounded cache. */
final class GuiFrameStorage
{
    private final LinkedHashMap<String, Path> recent = new LinkedHashMap<>(128, .75F, true);

    Path write(Pixels pixels, Path proposed) throws IOException
    {
        if (pixels.bits != 4) throw new IllegalArgumentException("Recorded images require RGBA pixels");
        String key;
        try
        {
            var digest = MessageDigest.getInstance("SHA-256");
            var input = pixels.getBuffer().duplicate();
            input.clear().limit(Math.multiplyExact(Math.multiplyExact(pixels.width, pixels.height), pixels.bits));
            digest.update(input);
            key = pixels.width + ":" + pixels.height + ":" + pixels.bits + ":" + HexFormat.of().formatHex(digest.digest());
        }
        catch (NoSuchAlgorithmException error) { throw new IllegalStateException("SHA-256 is required for recorded images", error); }
        Path existing = this.recent.get(key);
        if (existing != null && Files.isRegularFile(existing)) return existing;
        PNGEncoder.writeToFile(pixels, proposed.toFile(), 1);
        this.recent.put(key, proposed);
        while (this.recent.size() > 128) this.recent.pollFirstEntry();
        return proposed;
    }
}
