package mchorse.bbs_mod.ui.assets;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Sketchfab's public search API; downloads use an end-user account. */
public final class AssetCatalog
{
    public static final String COMMUNITY = "https://discord.com/channels/1226883172856369243/1272647417329881191";

    public record Page(List<AssetEntry> entries, String next) {}

    private AssetCatalog() {}

    public static Page sketchfab(String query, String cursor) throws Exception
    {
        String url = cursor.isEmpty() ? "https://api.sketchfab.com/v3/search?type=models&downloadable=true&count=24&q="
            + URLEncoder.encode(query, StandardCharsets.UTF_8) : cursor;

        if (!url.startsWith("https://api.sketchfab.com/v3/")) throw new IllegalArgumentException("Invalid Sketchfab page");

        JsonObject data = AssetHttp.json(url, "").getAsJsonObject();
        List<AssetEntry> entries = new ArrayList<>();

        for (JsonElement item : data.getAsJsonArray("results"))
        {
            JsonObject model = item.getAsJsonObject();
            JsonArray images = model.getAsJsonObject("thumbnails").getAsJsonArray("images");
            String image = images.isEmpty() ? "" : text(images.get(0).getAsJsonObject(), "url");

            entries.add(new AssetEntry("sketchfab:" + text(model, "uid"), text(model, "name"),
                text(model.getAsJsonObject("user"), "displayName"),
                text(model.getAsJsonObject("license"), "label"), text(model, "viewerUrl"), "", image, "scene.zip", ""));
        }

        return new Page(entries, text(data, "next"));
    }

    public static String download(AssetEntry entry, AssetSettings settings) throws Exception
    {
        if (entry.id().startsWith("sketchfab:"))
        {
            JsonObject response = AssetHttp.json("https://api.sketchfab.com/v3/models/" + entry.id().substring(10)
                + "/download", "Token " + AssetSettings.token(settings.sketchfabTokenFile, "Sketchfab")).getAsJsonObject();

            return response.getAsJsonObject("gltf").get("url").getAsString();
        }

        return entry.download();
    }

    private static String text(JsonObject object, String name)
    {
        return object == null || !object.has(name) || object.get(name).isJsonNull() ? "" : object.get(name).getAsString();
    }
}
