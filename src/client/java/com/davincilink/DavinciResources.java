package com.davincilink;

import java.io.IOException;
import java.io.InputStream;

/** Keep the script and helpers from the same package when an older JAR is still loaded. */
final class DavinciResources
{
    private DavinciResources() {}

    static InputStream open(String name) throws IOException
    {
        return DavinciRuntimeAssets.open(name);
    }
}
