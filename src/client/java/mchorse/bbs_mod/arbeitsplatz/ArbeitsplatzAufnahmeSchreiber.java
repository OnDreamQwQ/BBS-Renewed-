package mchorse.bbs_mod.arbeitsplatz;

import mchorse.bbs_mod.utils.FFMpegUtils;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.Channels;
import java.nio.channels.WritableByteChannel;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * Feeds ffmpeg on its own thread, like OBS: the render thread hands a frame over and never waits for the encoder.
 * 2026-10-20 on the shared client: libx264 at 1080p60 under load 36 blocked the render thread in the pipe write
 * (jstack 4 of 5 samples), the workplace drew 1.3 fps. When the encoder lags, frames are dropped and the last one
 * fills the slots (duplicates), so the file keeps its wall-clock timing.
 */
final class ArbeitsplatzAufnahmeSchreiber
{
    private static final int PUFFER = 4;
    private static final Object[] ENDE = new Object[0];
    private static String[] encoder;

    private final Process ffmpeg;
    private final WritableByteChannel kanal;
    private final BlockingQueue<ByteBuffer> frei = new ArrayBlockingQueue<>(PUFFER);
    private final BlockingQueue<Object[]> voll = new ArrayBlockingQueue<>(PUFFER + 1);
    private final Thread faden;
    private volatile long geschrieben;
    private volatile String fehler;

    ArbeitsplatzAufnahmeSchreiber(Path datei, int breite, int hoehe, int fps) throws IOException
    {
        List<String> befehl = new ArrayList<>(List.of(FFMpegUtils.getFFMPEG(), "-y", "-loglevel", "error", "-f", "rawvideo", "-pix_fmt", "rgba",
            "-s", breite + "x" + hoehe, "-r", String.valueOf(fps), "-i", "-", "-vf", "vflip,pad=ceil(iw/2)*2:ceil(ih/2)*2"));

        befehl.addAll(List.of(encoder()));
        befehl.addAll(List.of("-pix_fmt", "yuv420p", datei.toAbsolutePath().toString()));

        this.ffmpeg = new ProcessBuilder(befehl)
            .redirectError(ProcessBuilder.Redirect.appendTo(datei.resolveSibling(datei.getFileName() + ".ffmpeg.log").toFile()))
            .start();
        this.kanal = Channels.newChannel(this.ffmpeg.getOutputStream());

        for (int i = 0; i < PUFFER; i++)
        {
            this.frei.add(ByteBuffer.allocateDirect(breite * hoehe * 4));
        }

        this.faden = new Thread(this::laufen, "BBS workplace recording");
        this.faden.setDaemon(true);
        this.faden.start();
    }

    /** GPU encoder when it works on this machine (checked once), libx264 otherwise. */
    private static synchronized String[] encoder()
    {
        if (encoder == null)
        {
            boolean nvenc;

            try
            {
                Process p = new ProcessBuilder(FFMpegUtils.getFFMPEG(), "-hide_banner", "-loglevel", "error", "-f", "lavfi", "-i",
                    "color=s=256x256:d=0.1", "-c:v", "h264_nvenc", "-f", "null", "-").redirectErrorStream(true).start();

                p.getInputStream().transferTo(java.io.OutputStream.nullOutputStream());
                nvenc = p.waitFor(10, TimeUnit.SECONDS) && p.exitValue() == 0;
            }
            catch (IOException | InterruptedException e)
            {
                nvenc = false;
            }

            encoder = nvenc ? new String[] {"-c:v", "h264_nvenc", "-preset", "p5", "-cq", "18"}
                : new String[] {"-c:v", "libx264", "-preset", "veryfast", "-crf", "18"};
        }

        return encoder;
    }

    /** Render thread: copies the frame if a buffer is free and returns true; false = encoder lags, frame dropped. */
    boolean abgeben(ByteBuffer daten, long bis)
    {
        ByteBuffer b = this.frei.poll();

        if (b == null)
        {
            return false;
        }

        daten.rewind();
        b.clear();
        b.put(daten).flip();
        this.voll.add(new Object[] {b, bis});

        return true;
    }

    /** Render thread: no more frames; the thread drains what it has and closes the pipe. */
    void beenden()
    {
        this.voll.add(ENDE);
    }

    /** Off the render thread: waits for the writer and ffmpeg. Returns null when the file is complete. */
    String warten() throws InterruptedException
    {
        this.faden.join(TimeUnit.SECONDS.toMillis(60));

        boolean fertig = this.ffmpeg.waitFor(60, TimeUnit.SECONDS) && this.ffmpeg.exitValue() == 0;

        if (!fertig)
        {
            this.ffmpeg.destroyForcibly();
        }

        return this.fehler != null ? this.fehler : fertig ? null : "ffmpeg failed, see .ffmpeg.log";
    }

    long geschrieben()
    {
        return this.geschrieben;
    }

    String encoderName()
    {
        return encoder()[1];
    }

    private void laufen()
    {
        try
        {
            while (true)
            {
                Object[] eintrag = this.voll.take();

                if (eintrag == ENDE)
                {
                    break;
                }

                ByteBuffer b = (ByteBuffer) eintrag[0];

                for (long bis = (long) eintrag[1]; this.geschrieben < bis; this.geschrieben++)
                {
                    b.rewind();

                    while (b.hasRemaining())
                    {
                        this.kanal.write(b);
                    }
                }

                this.frei.add(b);
            }
        }
        catch (IOException | InterruptedException | RuntimeException e)
        {
            this.fehler = String.valueOf(e);
        }
        finally
        {
            try
            {
                this.kanal.close();
            }
            catch (IOException e)
            {
                this.fehler = this.fehler == null ? String.valueOf(e) : this.fehler;
            }
        }
    }
}
