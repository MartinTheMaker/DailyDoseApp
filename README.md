# DailyDose

DailyDose ist eine deutschsprachige Android-App für die persönliche Dokumentation von Medikamenten und Supplements. Die App benötigt weder ein Konto noch eine Internetverbindung. Präparate, Einnahmen und Erinnerungen liegen in einer lokalen Room-Datenbank. Einstellungen für Darstellung und Einführung liegen in DataStore.

## APK herunterladen

[DailyDose 1.0.0 herunterladen (APK)](https://github.com/MartinTheMaker/DailyDoseApp/releases/download/v1.0.0/DailyDose-1.0.0.apk)

Öffne die APK auf einem Gerät mit Android 10 oder neuer. Falls Android danach fragt, erlaube der verwendeten App (zum Beispiel deinem Browser), Apps aus dieser Quelle zu installieren.

## Was die App kann

- **Heute** zeigt geplante Einnahmen und den Tagesfortschritt. Jede Einnahme lässt sich einzeln markieren und wieder öffnen.
- **Präparate** verwaltet aktive und archivierte Einträge mit mehreren Einnahmen, Wochentagen, Dosierungen und Erinnerungen.
- **Verlauf** bietet einen Monatskalender, nachträgliche Korrekturen und Einnahmequoten für 7 und 30 Tage einschließlich heute. Die Quote teilt dokumentierte durch geplante Einnahmen. Die App zeigt auch, wie viele der letzten 30 Tage vollständig dokumentiert wurden.
- **Einstellungen** bietet System-, Hell- und Dunkeldesign, allgemeine und präparatbezogene Erinnerungen, Berechtigungsstatus, eine Testbenachrichtigung und JSON-Sicherungen. Der Import ersetzt nach Bestätigung die bisherigen Präparate, Einnahmen und Erinnerungen in einer Transaktion. Das System öffnet die Dateiauswahl für Import und Export.

## Projekt öffnen und bauen

Voraussetzungen sind Android Studio Panda 4 oder neuer, ein JDK ab 17, Android SDK Platform 37 und Build Tools 36.0.0. Gradle 9.4.1 ist im Wrapper festgelegt, der erste Build lädt Gradle und Abhängigkeiten aus den konfigurierten Repositories. DailyDose läuft ab Android 10 (API 29) und zielt auf Android 17 (API 37). Die App verwendet Kotlin, Compose Material 3, Navigation Compose, Room, Coroutines und Flow, DataStore und AlarmManager.

1. Öffne dieses Projektverzeichnis in Android Studio und lasse Gradle synchronisieren.
2. Wähle ein Android-Gerät oder einen Emulator ab API 29.
3. Starte die App über **Run** oder baue die Debug-APK mit dem Wrapper.

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
.\gradlew.bat :app:connectedDebugAndroidTest
```

Unter Linux und macOS lautet der Aufruf `./gradlew`. Die APK liegt nach dem Build unter `app/build/outputs/apk/debug/app-debug.apk`. Mit aktiviertem USB-Debugging installiert `adb install -r app/build/outputs/apk/debug/app-debug.apk` die APK. Alternativ lässt sich die Datei auf dem Gerät öffnen und über die Android-Paketinstallation installieren.

Der optionale Alarm-Integrationstest verwendet die tatsächlich vom System zugestellte Benachrichtigung. Führe ihn auf einem Testgerät aus. Installiere die Debug-APK, erlaube genaue Alarme und starte die Instrumentierung mit `-Pandroid.testInstrumentationRunnerArguments.alarmIntegration=true`.

## Erinnerungen

Ab Android 13 muss die Benachrichtigungsberechtigung freigegeben werden. In den Android-Einstellungen lässt sich der Kanal **Einnahmeerinnerungen** separat steuern. Ab Android 12 kann in DailyDose optional der Android-Dialog für genaue Alarme geöffnet werden. Ohne Freigabe verwendet die App einen ungenauen Alarm, dessen Zustellung Android bei Doze und anderen Energiesparmaßnahmen verzögern kann. DailyDose plant den nächsten Termin und stellt die Planung nach Neustart, App-Update sowie nach Uhrzeit- oder Zeitzonenwechsel wieder her. Eine zu spät zugestellte Erinnerung verfällt nach zwei Stunden oder mit dem Wechsel des lokalen Kalendertags. Ein erzwungener App-Stopp setzt die Planung bis zum nächsten Start aus. [Android-Dokumentation zu Alarmen](https://developer.android.com/develop/background-work/services/alarms)

## Datenmodell

| Tabelle | Inhalt |
| --- | --- |
| `Preparation` | Aktuelle Stammdaten eines Präparats und Archivstatus |
| `Plan` | Versionen der Einnahmezeiten mit stabiler Termin-ID, Wochentagen, Dosierung, optionaler Erinnerung und Gültigkeitszeitraum |
| `Intake` | Dokumentation pro Termin-ID und lokalem Kalendertag mit Verweis auf die gültige Planversion und Erfassungszeitpunkt |
| `Reminder` | Allgemeine Erinnerungen mit Titel, Uhrzeit, Wochentagen und Aktivstatus |

Änderungen an Präparaten und Plänen gelten ab dem lokalen Bearbeitungstag. Bereits dokumentierte Einnahmen behalten die ursprüngliche Planversion. Ein eindeutiger Schlüssel pro Termin und Tag sichert die Dokumentation gegen Wiederholung. Die Room-Schemata liegen unter `app/schemas`.

- `data` enthält Room, das Repository und DataStore.
- `domain` enthält Kalender-, Fortschritts- und Terminlogik.
- `reminders` enthält Alarmplanung, BroadcastReceiver und Benachrichtigungen.
- `ui` und `viewmodel` enthalten Navigation, Screens und Zustandsverwaltung.

## Grenzen

JSON-Sicherungen sind Klartextdateien bis 16 MiB beim Import. Der gewählte Dateianbieter kann die Datei außerhalb des Geräts speichern. CSV-Export und optionale Beispieldaten sind nicht enthalten. DailyDose dient der persönlichen Dokumentation und ersetzt keine ärztliche Beratung.

## Lizenz

DailyDose steht unter der [MIT-Lizenz](LICENSE).
