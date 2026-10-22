package com.davincilink;

/** Qt may change the actual client size while BBS' requested viewport stays unchanged. */
final class DavinciWindowsGeometry
{
    static volatile long window, actual;
}
