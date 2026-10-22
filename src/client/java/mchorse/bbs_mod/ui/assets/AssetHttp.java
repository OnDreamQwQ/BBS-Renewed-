package mchorse.bbs_mod.ui.assets;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

/** Bounded HTTP requests, with credentials restricted to the provider's API host. */
public final class AssetHttp
{
    private static final HttpClient CLIENT = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(15)).followRedirects(HttpClient.Redirect.NEVER).build();

    private AssetHttp() {}

    public static JsonElement json(String url, String authorization) throws Exception
    {
        try (InputStream body = request(url, authorization))
        {
            byte[] bytes = body.readNBytes(8 * 1024 * 1024 + 1);

            if (bytes.length > 8 * 1024 * 1024)
            {
                throw new IOException("Catalogue response exceeds 8 MiB");
            }

            return JsonParser.parseString(new String(bytes, java.nio.charset.StandardCharsets.UTF_8));
        }
    }

    public static void download(String url, Path target) throws Exception
    {
        try (InputStream body = request(url, ""); java.io.OutputStream output = Files.newOutputStream(target))
        {
            byte[] buffer = new byte[65536];
            long total = 0L;
            int count;

            while ((count = body.read(buffer)) != -1)
            {
                total += count;

                if (total > 512L * 1024L * 1024L)
                {
                    throw new IOException("Download exceeds 512 MiB");
                }

                output.write(buffer, 0, count);
            }
        }
    }

    private static InputStream request(String url, String authorization) throws Exception
    {
        URI uri = URI.create(url);

        for (int redirect = 0; redirect < 6; redirect++)
        {
            if (!"https".equals(uri.getScheme()) || uri.getHost() == null || uri.getUserInfo() != null)
            {
                throw new IOException("Assets require an HTTPS URL");
            }

            HttpRequest.Builder request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(90))
                .header("User-Agent", "BBS-AssetBrowser/1").GET();

            if (!authorization.isEmpty())
            {
                if (!uri.getHost().equals("discord.com") && !uri.getHost().equals("api.sketchfab.com"))
                {
                    throw new IOException("Credential request outside provider API refused");
                }

                request.header("Authorization", authorization);
            }

            HttpResponse<InputStream> response = CLIENT.send(request.build(), HttpResponse.BodyHandlers.ofInputStream());
            int status = response.statusCode();

            if (status >= 300 && status < 400 && authorization.isEmpty())
            {
                response.body().close();
                uri = uri.resolve(response.headers().firstValue("Location")
                    .orElseThrow(() -> new IOException("Redirect without Location")));
                continue;
            }

            if (status != 200)
            {
                response.body().close();
                throw new IOException(uri.getHost() + ": HTTP " + status
                    + (status == 403 ? " — access denied; check account/channel permissions" : ""));
            }

            return response.body();
        }

        throw new IOException("Too many download redirects");
    }
}
