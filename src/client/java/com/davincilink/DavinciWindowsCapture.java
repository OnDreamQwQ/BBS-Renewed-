package com.davincilink;

import mchorse.bbs_mod.utils.FFMpegUtils;

import java.io.IOException;

/** WGC delivers changed frames, including when another window covers Resolve. */
final class DavinciWindowsCapture extends DavinciProcessFrames
{
    DavinciWindowsCapture(String hwnd, int width, int height) throws IOException
    {
        super(start(hwnd, width, height), "Resolve WGC capture");
    }

    private static Process start(String hwnd, int width, int height) throws IOException
    {
        return DavinciWgcMain.start(hwnd, width, height);
    }
}
