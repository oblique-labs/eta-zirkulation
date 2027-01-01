# ETA Zirkulation

Android-App, die die Warmwasser-Zirkulation einer ETA-Heizung mit Frischwassermodul (FWM) auf Knopfdruck startet.

> **Kein offizielles ETA-Produkt.** Die App ändert Einstellungen an deiner Heizung. Nutzung auf eigene Gefahr.

## So funktioniert es

Die Heizung kennt nur feste Zirkulationszeiten im 15-Minuten-Raster. Die App trägt deshalb in das freie Zeitfenster 3 des aktuellen Tages ein Fenster ein, das bereits läuft. Die Pumpe startet dann nach wenigen Sekunden.

1. Die App prüft, ob Zeitfenster 3 leer ist und gerade keine feste Zirkulationszeit läuft. Sonst ändert sie nichts.
2. Sie setzt das Fenster, beobachtet die Pumpe und zeigt einen Countdown. Die Laufzeit liest sie aus der Heizung (`Zirkulation Laufzeit`).
3. Nach dem ersten Pumpenlauf löscht sie das Fenster wieder, aber nur, wenn es noch den eigenen Eintrag enthält.
4. Klappt das Löschen nicht, versucht Android es später erneut, auch nach einem Neustart.

## Voraussetzungen

- Android 8 oder neuer
- ETAtouch mit REST-Schnittstelle ab Version 1.1, LAN-Zugriff über meinETA freigeschaltet und am Gerät aktiviert
- Zeitfenster 3 an allen Tagen leer (`00:00 - 00:00`)
- Handy im selben Netzwerk wie die Heizung

Entwickelt für eine Anlage mit Software 3.51.1 und API 1.2.

## An die eigene Anlage anpassen

- **IP-Adresse:** in der App unten antippen. Der Vorgabewert steht in `App.java`.
- **Menüadressen:** Sie stehen in `EtaClient.java` und können bei anderen Anlagen abweichen, vor allem `79/10531` für das FWM. Die Adressen der eigenen Anlage zeigt `http://<IP>:8080/user/menu`.

## Sicherheit

Die App spricht unverschlüsselt und ohne Anmeldung mit der Heizung. Port 8080 der Heizung deshalb nie per Portfreigabe ins Internet öffnen. Für den Zugriff von unterwegs ein VPN verwenden.

## Bauen und testen

Benötigt werden JDK 17, Gradle 8.9 und das Android SDK (Plattform 34, Build-Tools 34.0.0). `ANDROID_HOME` muss auf das SDK zeigen.

```
gradle :logictest:test :app:assembleDebug
```

Die Tests laufen gegen eine simulierte Heizung. Die APK liegt danach in `app/build/outputs/apk/debug/`.

## Lizenz

[MIT](LICENSE)
