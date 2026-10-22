# Lizenzlage

Die Mod **BBS CML Edition** (der gebaute Jar und sein Quellcode unter `src/`) steht unter der
**MIT-Lizenz**, wie das Original von McHorse und die CML Edition von ElGatoPro300. Ausnahmen —
Blender-Skripte, Assets, fremde Bibliotheken — stehen unten.

> ⛔ **Vor einer Veröffentlichung oder Weitergabe:**
> [`docs/VOR-VEROEFFENTLICHUNG.md`](docs/VOR-VEROEFFENTLICHUNG.md) abarbeiten.

---

## 1 · Umstellung auf MIT (2026-10-22)

Vom 2026-09-15 bis 2026-10-22 stand das Gesamtpaket unter GPL-2.0-or-later, weil ein aus
Blender uebersetzter IK-Loeser (`cubic/ik/blender/`) und darauf aufbauende Rig-Dateien im
Baum lagen. Diese Dateien sind entfernt, zusammen mit allem, was vorsorglich als belastet
galt (`cubic/ik/`, B-Bones, Blender-Haeutung, zwei Transform-Hilfen). Die BOBJ-Knochen und
-Armatur stehen wieder auf der MIT-Fassung des Upstreams. Der letzte GPL-Stand ist im
Tag `gpl-final` festgehalten; aeltere Commits bleiben unter ihrer damaligen Lizenz.

IK und Blender-Rigs fehlen in dieser Fassung. Sie kommen als eigenstaendig geschriebene
MIT-Fassung zurueck, die ohne Blick in Blenders Quelltext entsteht (Clean Room, gegen
Blender nur als Black Box gemessen).

## 2 · ⛔ Assets sind ausdrücklich AUSGENOMMEN

**Nicht-Code fällt NICHT unter die MIT-Lizenz dieses Repositorys.** Das betrifft Texturen,
Modelle, Klänge, Schriften, Icons, Screenshots und alle sonstigen Mediendateien —
unabhängig davon, in welchem Ordner sie liegen.

Diese Dateien behalten die Rechte ihrer jeweiligen Urheber. Wer den Code unter MIT
weiterverwendet, erwirbt damit **keine** Rechte an den Assets.

Konkret im Baum:

| Was | Herkunft | Anmerkung |
|---|---|---|
| Spielermodelle, Emoticon-Modelle, Banner- und Block-Texturen, Klänge (111 Dateien) | aus dem BBS mod geerbt | Rechte bei den ursprünglichen Urhebern, nicht bei diesem Fork. |
| `*_by_michaelcreeper_.bbmodel` (Alex/Steve Bends) | Dritt-Autor, im Dateinamen genannt | Eigener Urheber. Vor einer Weitergabe gesondert zu klären. |
| 216 SVG-Icons unter `icons/svg`, Nano- und Design-Icons | in diesem Fork erzeugt | |
| Screenshots unter `docs/`, `probleme/`, `design/` | in diesem Fork erzeugt | Zeigen Minecraft-Inhalte. |
| `inter-variable.ttf` | Inter | SIL Open Font License, Text liegt bei: `assets/fonts/LICENSE-Inter-OFL.txt` |
| `NotoSans-Regular.ttf`, `NotoSans-Bold.ttf` | Noto Sans | SIL Open Font License, Text liegt bei: `fonts/nano/LICENSE` |

## 3 · Der MIT-Teil und wem er gehört

Der Code dieses Repositorys steht unter der **MIT-Lizenz** — der geerbte Code ebenso wie
das, was in diesem Fork dazugeschrieben wurde. Ausnahmen stehen in Abschnitt 4.

**Rechteinhaber**, gemessen an den Beiträgen auf `port-26.2` (hinzugefügte Zeilen, ohne
Merges, alle Dateitypen):

| | Zeilen gesamt | davon Massen-Commits* | Handgeschrieben |
|---|---|---|---|
| **McHorse** — der ursprüngliche BBS mod | 335.115 | 178.021 | **157.094** |
| **Afrobama** — dieser Fork | 203.052 | 56.804 | **146.248** |
| **ElGatoPro300** — bbs-mod-cml-edition | 528.586 | 392.808 | **135.778** |
| **Wemppy** — bbs-fs (`Wemppy4` + `wemppyy`) | 102.289 | 0 | **102.289** |

\* Commits über 5.000 Zeilen — Mappings-Umstellungen, Massenumbenennungen, generierte
Dateien. Sie zählen urheberrechtlich mit, sagen aber wenig über den Umfang der eigentlichen
Arbeit. Deshalb steht die Handarbeit daneben.

Weitere Beitragende der Upstreams — darunter **SIRSYP** (467.782 Zeilen, davon 88 % in
Massen-Commits), ElRedstoniano, Fanyel, Matias Neto und andere — sind in der Git-Historie
namentlich verzeichnet. `git shortlog -sn` listet sie vollständig.

⛔ **Die Copyright-Vermerke aller Genannten bleiben an ihren Dateien stehen und werden
nicht ersetzt.** MIT verlangt das ausdrücklich: Wer den Vermerk entfernt, verliert damit
die Lizenz — seine Nutzung ist dann unerlaubt. Das gilt in beide Richtungen, für den
geerbten Code wie für den dieses Forks.

Der MIT-Text im Wortlaut:

> Copyright 2025 McHorse
> Copyright 2026 Wemppy
> Copyright 2026 ElGatoPro300
> Copyright 2026 Afrobama
>
> Permission is hereby granted, free of charge, to any person obtaining a copy of this software and associated documentation files (the “Software”), to deal in the Software without restriction, including without limitation the rights to use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of the Software, and to permit persons to whom the Software is furnished to do so, subject to the following conditions:
>
> The above copyright notice and this permission notice shall be included in all copies or substantial portions of the Software.
>
> THE SOFTWARE IS PROVIDED “AS IS”, WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.

## 4 · Ausnahmen im Repository (nicht im Mod-Jar)

| Teil | Ort | Lizenz |
|---|---|---|
| Blender-Addons und -Tests (laufen **in** Blender, nutzen `bpy`) | `blender/` | **GPL-2.0-or-later**, Text in [`blender/COPYING`](blender/COPYING) |
| Einzelne Blender-Skripte (nutzen `bpy`) | `tools/*blender*.py`, `tools/rig*.py`, `dev/tests/`, `docs/rig-abgleich-*` | **GPL-2.0-or-later** wie die Addons |

Keiner dieser Teile wird in den Mod-Jar gebaut.

Gebuendelt im Mod-Jar (Jar-in-Jar, einzeln austauschbar):

| Bibliothek | Lizenz |
|---|---|
| `org.lwjgl:lwjgl-nanovg` 3.4.3 | BSD-3-Clause |
| `org.jflac:jflac-codec` 1.5.2 | LGPL-2.1 |
| `com.googlecode.soundlibs:jlayer` 1.0.1.4 | LGPL-2.1 |

## 5 · Mitgelieferte Fremdbestandteile

Unter `libs/` und `resources/` liegen **fremde Binärdateien**, die weder uns gehören noch
unter unserer Lizenz stehen:

| Datei | Projekt | Lizenz laut Paket |
|---|---|---|
| `libs/acceleratedrendering-…-fabric.3.jar` | Accelerated Rendering (Argon4W) | MIT |
| `libs/veil-fabric-1.21.1-4.0.1.jar` | Veil (amo, Cappin, Ocelot) | LGPL-3.0 |
| `libs/worldedit-mod-7.3.8.jar` | WorldEdit (EngineHub) | GPL-3.0 |
| `resources/audio/soft_oal.dll` | OpenAL Soft | LGPL |
| `gradle/wrapper/gradle-wrapper.jar` | Gradle | Apache-2.0 |

⛔ **Nicht versioniert, absichtlich** — diese Dateien liegen unter `libs/`, sind aber
namentlich in `.gitignore` eingetragen und dürfen **nicht** mitverteilt werden:

| Datei | Projekt | Warum draußen |
|---|---|---|
| `libs/physics-mod-pro-*.jar` (2 Versionen) | Physics Mod Pro (Haubna) | „All rights reserved". Zusätzlich je ~130 MB und damit über GitHubs 100-MB-Grenze. |
| `libs/nvToolsExt64_1.dll` | NVIDIA Tools Extension | Vorkompilierte Bibliothek aus CUDA Toolkit / Nsight. Die NVTX-**API** ist offen (Apache-2.0 im nvtx3-Header, BSD-artig bei v1), die **Binärdatei** unterliegt aber NVIDIAs Redistributionsbedingungen. Aus der Versionierung genommen am 2026-08-24. |

Beide bleiben lokal unter `libs/` liegen, der Build findet sie. Fehlt die NVIDIA-DLL,
fällt `NvtxBridge` still auf No-Op zurück — es bricht nichts.

## 6 · Stand

Diese Datei beschreibt den Stand vom **2026-10-22**. Dies ist keine Rechtsberatung, sondern
die Dokumentation der Herkunft durch die Entwicklung.
