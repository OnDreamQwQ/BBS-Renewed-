package mchorse.bbs_mod.bobj;

/**
 * Ein Shape Key, duenn besetzt: nur die Werte von {@code posData}, die er bewegt, mit ihrer Differenz
 * zur Ruhelage (Unreals Morph-Target-Deltas, glTF "sparse" Accessors). Die volle Bahn je Key belegte
 * am Moggity-Gesicht (34 Keys) 305 MB, obwohl jeder Key nur wenige Prozent der Werte bewegt.
 *
 * @param index aufsteigende Indizes in {@code posData} (Ecke * 3 + Achse)
 * @param differenz Ziel minus Ruhelage, je Index
 */
public record ShapeDelta(int[] index, float[] differenz)
{}
