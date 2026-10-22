package mchorse.bbs_mod.ui.assets;

import java.nio.file.Path;

/** A catalogue item retains its source, author and license through installation. */
public record AssetEntry(String id, String title, String author, String license,
    String source, String download, String thumbnail, String filename, String model)
{
    @Override
    public String toString()
    {
        return this.title + " — " + this.author;
    }

    public static AssetEntry local(Path models, String model)
    {
        Path folder = models.resolve(model).normalize();
        while (folder.startsWith(models) && !folder.equals(models))
        {
            Path metadata = folder.resolve("BBS-ASSET-SOURCE.json");
            if (java.nio.file.Files.isRegularFile(metadata))
            {
                try
                {
                    AssetEntry source = new com.google.gson.Gson().fromJson(java.nio.file.Files.readString(metadata), AssetEntry.class);
                    if (source == null || source.author() == null || source.license() == null || source.source() == null)
                        throw new IllegalArgumentException("Invalid metadata");
                    return new AssetEntry("local:" + model, model, source.author(), source.license(), source.source(), "", "", "", model);
                }
                catch (Exception error)
                {
                    return new AssetEntry("local:" + model, model, "Metadata error", "Cannot read " + metadata.getFileName(), "", "", "", "", model);
                }
            }
            folder = folder.getParent();
        }
        return new AssetEntry("local:" + model, model, "Local library", "See model source files", "", "", "", "", model);
    }
}
