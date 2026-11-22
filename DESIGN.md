# Design-Regeln

Die App folgt Material Design 3 (Jetpack Compose), mit einer eigenen, kinderfreundlichen Marke:
immer hell (Crème), etwas grössere und fettere Schrift, grosse Tippflächen.
Die Werte stehen in `Theme.kt`, die gemeinsamen Bausteine in `Components.kt`.
Grundlage: die Skills `material-3` und `android-design-guidelines` in `.claude/skills/`.

## Werte statt Zahlen

- **Farben** über `MaterialTheme.colorScheme` (`onSurface`, `onSurfaceVariant`, `error`, …).
  Markenfarben ohne Material-Rolle (`Gold`, `GiveColor`, `CameraScrim`, …) nur aus `Theme.kt`.
  Keine `Color(0x…)` in den Screens.
- **Schrift** über `MaterialTheme.typography`, kein `fontSize` in den Screens
  (Ausnahme: Emojis als Bild, z. B. im leeren Zustand).
  `displaySmall` für Geldbeträge, `headlineMedium` für Screen-Titel, `titleLarge` für Kartennamen,
  `titleMedium` für Abschnitte, `bodyLarge/Medium/Small` für Text, `labelLarge` für Buttons.
- **Abstände** aus `Space` (4/8/12/16/24/32 dp), Seitenrand immer `Gutter` (16 dp).
- **Ecken** aus `MaterialTheme.shapes`: `small` für Kartenbilder, `medium` für Listenzeilen,
  `large` für Panels.
- **Icons** sind Vektor-Icons (`Icons.Filled.*` oder `AppIcons.*`), keine Emojis in Buttons.
  Emojis bleiben dort, wo sie Inhalt sind (Avatare, Medaillen, ✨ Glitzer).

## Wo Aktionen hingehören

| Art der Aktion | Aussehen | Platz |
|---|---|---|
| **Die eine Hauptaktion** eines Screens (Fertig, In die Sammlung, Kamera erlauben) | `PrimaryButton` (gefüllt, 56 dp) | unten; in Aktionsleisten über die ganze Breite |
| Nebenaktion eines Bereichs (Aus der Sammlung, Neue Person, Preise aktualisieren, Backup) | `OutlinedButton`, Icon + Text | am Ende des Bereichs |
| Ausweg ohne Folgen (Nur geschaut, Neu anfangen, Falsch?) | `TextButton` | unter oder neben der Hauptaktion |
| Löschen / Entfernen | Mülleimer-Icon (`IconButton`), im Sheet als roter `TextButton` | rechts am Element, bei Vollbild-Dialogen oben rechts |
| Schliessen eines Vollbild-Dialogs | ✕ als `IconButton` | **oben links** (`FullScreenDialog`) |
| Aktionen eines einzelnen Objekts (Favorit, Löschen) | `IconButton` | oben rechts in der Titelleiste |
| Werkzeuge über der Kamera (Lampe, Suchen) | runde Knöpfe auf dunklem Grund | rechts in der Leiste über dem Rahmen |

- **Pro Screen höchstens ein gefüllter Button.**
- **Antippen öffnet.** Eine Zeile oder Karte antippen öffnet sie (bearbeiten, Details, korrigieren);
  dafür gibt es keinen zusätzlichen «Bearbeiten»-Button.
- **Löschen fragt nach** (`ConfirmDialog`), ausser beim Scan-Stapel: der ist noch nicht gespeichert.
- **Dialoge** (`AlertDialog`) haben nur `TextButton`s: Abbrechen links, Bestätigen rechts,
  zerstörerisches Bestätigen in Rot.
- **Auswählen** mit `ChoiceChip` (Filter, Sortierung, Einstellungen) und `Segmented`
  (zwei bis drei Ansichten desselben Screens, immer zuoberst unter der Personenleiste).
- **Ergänzende Inhalte** zu einem Element (z. B. Karte korrigieren) als `ModalBottomSheet`,
  ganze Aufgaben (Suche, Stapel abschliessen, Kartendetail) als `FullScreenDialog`.
- **Leere Zustände** mit `EmptyState`: Emoji, Titel, Erklärung und, wenn möglich, die Aktion,
  die den Zustand ändert.

## Bedienbarkeit

- Alles Antippbare hat mindestens 48 × 48 dp (Material-Komponenten machen das von selbst;
  eigene Bausteine wie die Avatar-Auswahl ausdrücklich).
- Icons ohne Text bekommen eine `contentDescription` aus `strings.xml`, in allen fünf Sprachen.
