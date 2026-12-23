<img src="docs/logo.png" width="96" alt="">

# BladeMate

[English](README.md) | Deutsch

Die schnelle, übersichtliche Android-App für OneBlade, Rasierer und Trimmer. Auf Deutsch und Englisch. Ohne Konto, ohne Internet, ohne Werbung.

![Widgets in fünf Stilen](docs/widgets.png)

## Was sie kann

- **Startseite nach deinem Geschmack:** Karten gedrückt halten und verschieben oder ausblenden
- **Klingen-KI:** schätzt auf dem Handy, wie lange jede Klinge noch hält, lernt aus deinen Rasuren und kennt die empfohlene Frist von vier Monaten
- **Mehrere Geräte:** in der Leiste das mittlere Symbol halten und umschalten
- **Mehrere Klingen:** für Gesicht, Körper und Intimbereich, die nächste wählst du vorher aus
- **Rückblick:** Dauer, Tempo und Bewegung nach jeder Rasur
- **Verlauf:** Monatsblatt und erkannte Gewohnheiten
- **Geführte Rasur**, Spiegel, Fotos zum Vergleichen, Erinnerungen, Sicherung und Tabelle
- **Fünf Widgets** in acht Formen, angepasst an One UI, Pixel, Nothing OS, HyperOS und ColorOS
- **Kachel** in den Schnelleinstellungen
- **Mit und ohne Bluetooth:** Geräte ohne Bluetooth trägst du mit einem Tipp selbst ein

## Geräte

| Gerät | Bluetooth | Stand |
|---|---|---|
| OneBlade 360 Connected (QP45, QP46) | ja | Kennungen am QP4530 belegt |
| OneBlade Pro 360 Connected (QP74, QP76) | ja | nicht getestet |
| Shaver 7000, 8000, 9000, i9000 mit Bluetooth | ja | nicht getestet |
| Alle anderen Reihen | nein | Rasuren von Hand eintragen |

Du hast ein anderes Gerät ausprobiert? Schreib ein Issue mit dem Protokoll aus Mehr → dein Gerät → Diagnose. Bluetooth-Adressen darin vorher entfernen.

## Bauen

1. Projekt in Android Studio öffnen und den Gradle-Sync abwarten
2. Handy anschließen, Run drücken

Mindestens Android 8. Bluetooth und Kamera brauchen ein echtes Handy.

## Aufbau

| Ordner | Inhalt |
|---|---|
| `data/` | Speicher, Gerätekatalog, Klingen-KI, Import, Gewohnheiten |
| `ble/` | Bluetooth-Kennungen und Verbindung |
| `ui/` | Oberfläche in Jetpack Compose |
| `widget/` | Zeichner, Anbieter und Einstellungen der Widgets |
| `remind/` | Erinnerungen |

Neue Firmware-Stände stehen in `Firmware` in `data/Device.kt`.

## Übersetzen

Die englischen Texte stehen in `data/English.kt`. Für eine weitere Sprache: Tabelle kopieren, übersetzen und in `data/Lang.kt` eintragen.

## Lizenz

Der eigene Code ist Open Source und steht unter der [MIT-Lizenz](LICENSE). Sie gilt nicht für die Gerätebilder und Marken von Philips und nicht für die unten genannten fremden Teile.

## Rechte

BladeMate ist ein unabhängiges Projekt. Es kommt nicht von Philips und ist nicht mit Philips verbunden. Viele Funktionen sind an die offizielle OneBlade-App angelehnt, der Code ist eigenständig.

Philips und OneBlade sind Marken von Koninklijke Philips N.V. Die Gerätebilder (`device_*.webp`, `widget_preview_*.webp`, `docs/widgets.png`) zeigen Produkte von Philips, die Rechte daran liegen bei Philips.

Verwendet: Bluetooth-Kennungen aus [philips_shaver](https://github.com/mtheli/philips_shaver) (MIT), Schrift Figtree (OFL), Symbole Lucide (ISC), Haze (Apache 2.0). Die Lizenztexte zu Kennungen, Schrift und Symbolen liegen in `lizenzen/`.

<sub>Diese App ist mit AI gebaut.</sub>
