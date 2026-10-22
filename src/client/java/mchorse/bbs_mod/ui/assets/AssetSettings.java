package mchorse.bbs_mod.ui.assets;

import com.google.gson.Gson;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Only credential FILE PATHS are stored in product configuration. */
public final class AssetSettings
{
    public String sketchfabTokenFile = "";
    public String blender = "blender";
    public String exporter = "";

    public static AssetSettings load(Path path) throws IOException
    {
        AssetSettings settings = Files.exists(path)
            ? new Gson().fromJson(Files.readString(path), AssetSettings.class) : new AssetSettings();

        if (settings == null || settings.blender == null || settings.exporter == null
            || settings.sketchfabTokenFile == null)
        {
            throw new IOException("Invalid asset browser settings: " + path);
        }

        return settings;
    }

    public void save(Path path) throws IOException
    {
        Files.createDirectories(path.getParent());
        Files.writeString(path, new Gson().toJson(this));
    }

    public static String token(String file, String provider) throws IOException
    {
        if (file.isBlank())
        {
            throw new IOException(provider + ": configure a readable token file in Connections");
        }

        String token = Files.readString(Path.of(file)).strip();

        if (token.isBlank() || token.contains("\n") || token.contains("\r"))
        {
            throw new IOException(provider + ": token file is empty or invalid");
        }

        return token;
    }
}
