package com.davincilink;

/** State added separately so already-running overlays can publish posted-message drags. */
final class DavinciTabInput
{
    static volatile boolean dragging;
    static boolean published;
}
