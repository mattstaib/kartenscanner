# Kartenscanner 🃏✨

Eine werbefreie Android-App, mit der Kinder ihre Sammelkarten scannen, den Marktwert sehen und ihre Sammlung verwalten. Karte vor die Kamera halten, Bild und Preis prüfen, fertig.

Entstanden ist sie für zwei Sammlerinnen im Primarschulalter: Die bestehenden Scanner-Apps kosten Geld und sind voller Werbung. Diese hier hat kein Konto, keine Werbung und keine Cloud.

<p align="center">
  <img src="docs/kartendetail.png" width="250" alt="Kartendetail mit Preis in CHF und EUR, Favoriten-Herz und Stückzahl">
  <img src="docs/set-fortschritt.png" width="250" alt="Set-Fortschritt: gesammelte Karten farbig, fehlende grau">
  <img src="docs/tausch-check.png" width="250" alt="Tausch-Check: zwei Stapel im Wertvergleich">
</p>

## Was die App kann

- **Stapel-Scannen:** Die Kamera bleibt offen, und eine Karte nach der anderen wird erkannt. Unten läuft die Summe des Stapels mit.
- **Wechsel mit einem Tipp:** Jede Sammlerin hat ein Profil mit Farbe und Zeichen. Ein Tipp auf das Profil genügt, und der Kamerarahmen nimmt dessen Farbe an.
- **Erst schauen, dann speichern:** Ein Scan zeigt nur Karte und Preis. In die Sammlung kommt eine Karte erst am Ende des Stapels, und schon vorhandene Karten sind dabei abgewählt. So lässt sich der Preis beliebig oft nachschauen.
- **Preise für Europa:** Angezeigt wird der Cardmarket-Trendpreis in CHF und EUR. Fehlt ein Preis, steht das da, statt dass geschätzt wird.
- **Glitzer-Schalter:** Für Karten mit eigenem Reverse-Holo-Preis schaltet ein Knopf auf den Glitzerpreis um.
- **Sammlung:** Bilderraster mit Gesamtwert, den drei wertvollsten Karten als Schatzkiste, Sortierung und Lieblingskarten.
- **Set-Fortschritt:** Pro Set ist zu sehen, welche Karten schon da sind und welche fehlen.
- **Tausch-Check:** Zwei Stapel werden verglichen, und die App sagt, ob der Tausch ungefähr fair ist.
- **Vergleich:** Zwei Sammlungen nebeneinander, inklusive der Doppelten, die die eine der anderen geben könnte.
- **Sicherung:** Export und Import der Sammlungen als JSON-Datei.

Die Oberfläche gibt es auf Deutsch, Englisch, Französisch, Italienisch und Spanisch. Sie folgt der Sprache des Handys, und Englisch ist die Ersatzsprache für alle anderen. Sie ist auf Kinder ausgelegt, die lesen können: grosse Schrift, wenige Knöpfe, Rückfrage vor jedem Löschen.

Deutsche und englische Karten werden immer erkannt. Ist das Handy auf Französisch, Italienisch oder Spanisch eingestellt, kommen Karten in dieser Sprache dazu. Jede weitere Sprache bedeutet pro Karte eine zusätzliche Abfrage bei der Kartendatenbank, deshalb nicht alle fünf auf einmal.

## Wie die Erkennung funktioniert

1. **Text lesen:** ML Kit liest den Text der Karte direkt auf dem Gerät, ohne Internet.
2. **Nummer finden:** Aus dem Text wird die Sammlernummer gezogen, etwa `025/165`. Typische Lesefehler werden repariert, zum Beispiel ein als „O" gelesenes Seltenheits-Symbol.
3. **Nachschlagen:** Die Set-Grösse grenzt die möglichen Sets ein. Die Kandidaten kommen aus der freien Kartendatenbank [TCGdex](https://tcgdex.dev).
4. **Absichern:** Der Kartenname muss im gelesenen Text vorkommen. Bei gleichnamigen Karten mit derselben Nummer entscheiden Illustrator, KP und Schreibweise der Nummer. Bleibt es knapp, fragt die App nach.
5. **Rückfall:** Ist die Nummer falsch gelesen, sucht die App über Set-Grösse und Namen. Als letzter Ausweg gibt es eine Suche nach dem Kartennamen.

Die Preise stammen aus den Cardmarket-Daten von TCGdex, der Wechselkurs von [frankfurter.dev](https://frankfurter.dev) (Referenzkurs der Europäischen Zentralbank).

## Datenschutz

Alle Profile und Sammlungen liegen in einer Datei auf dem Gerät. Ins Internet gehen nur Abfragen nach Karten, Kartenbildern und dem Wechselkurs. Kamerabilder verlassen das Gerät nicht.

## Selber bauen

Voraussetzungen sind das Android SDK (Plattform 35) und ein JDK ab Version 17.

Für das eigene Handy gibt es die Variante «home». Sie ist mit dem lokalen Debug-Schlüssel signiert, was für die Installation per USB genügt:

```sh
./gradlew assembleHome
adb install -r app/build/outputs/apk/home/app-home.apk
```

Mit `karten.applicationId=...` in der `local.properties` bekommt die Home-Variante eine eigene App-ID, zum Beispiel um eine schon installierte Version weiter aktualisieren zu können.

Die Store-Variante für Google Play hat immer die App-ID `ch.cardscan.app` und wird mit dem eigenen Upload-Schlüssel signiert. Wo der liegt, steht in der `local.properties` (`karten.upload.storeFile`, `karten.upload.password`). Ohne diese Angaben bleibt das Paket unsigniert.

```sh
./gradlew bundleRelease   # -> app/build/outputs/bundle/release/app-release.aab
```

Die Text-Logik hat Unit-Tests:

```sh
./gradlew testDebugUnitTest
```

Die App läuft ab Android 8.0. Entwickelt und ausprobiert wurde sie auf einem Pixel 7a.

## Aufbau

| Datei | Aufgabe |
|---|---|
| `OcrParser.kt` | Sammlernummern und Namen aus dem gelesenen Text ziehen (reines Kotlin, getestet) |
| `Tcgdex.kt` | Datenbank-Abfragen und Auswahl der richtigen Karte |
| `Scanner.kt` | Kamera, Texterkennung und die Entscheidung, wann eine neue Karte im Bild ist |
| `AppModel.kt` | Profile, Sammlungen, Speicherung, Sicherung |
| `ScanScreen.kt`, `CollectionScreen.kt`, `TradeScreen.kt`, `MoreScreen.kt` | Die vier Bereiche der App |
| `Components.kt` | Gemeinsame Bausteine und Farben |

Gebaut mit Kotlin, Jetpack Compose, CameraX, ML Kit, Coil und kotlinx.serialization.

## Grenzen

- Die Preise sind Richtwerte für gut erhaltene Karten. Der Zustand einer Karte wird nicht bewertet.
- Die Kamera erkennt nicht, ob eine Karte glitzert. Das stellt man mit dem Schalter selbst ein.
- Scannen braucht Internet für das Nachschlagen. Die gespeicherte Sammlung lässt sich auch ohne ansehen.
- Sehr alte Karten und Sonderdrucke ohne übliche Nummer werden teils nur über die Namenssuche gefunden.

## Lizenz

Der Code steht unter der [MIT-Lizenz](LICENSE).

## Hinweis

Dies ist ein privates Fan-Projekt ohne Verbindung zu Nintendo, The Pokémon Company, Creatures, GAME FREAK oder Cardmarket. Pokémon und die Kartenbilder sind Eigentum ihrer jeweiligen Rechteinhaber. Die Bilder in den Screenshots stammen aus TCGdex und dienen nur der Veranschaulichung.
