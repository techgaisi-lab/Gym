# Gym

Ein schlichter Trainings-Tracker für Android, gestaltet nach One UI und auf Samsung-Geräte abgestimmt. Die App zählt Sätze statt Wiederholungen, merkt sich dein Gewicht pro Satz und zeigt dir jeden Monat einen Rückblick auf dein Training.

<p>
  <img src="docs/training.png" width="250" alt="Startseite mit eigenen Trainings und dem Zitat des Tages">
  <img src="docs/workout.png" width="250" alt="Laufendes Training mit Gewicht pro Satz und Pausentimer">
  <img src="docs/rueckblick.png" width="250" alt="Monatsrückblick mit der Anzahl der Trainings">
</p>

## Funktionen

- Eigene Trainingspläne oder Vorlagen wie Push, Pull und Legs, aus über 180 Übungen mit Anleitung, Tipps und Bildern. Die Suche versteht auch deutsche Begriffe.
- Das laufende Training bleibt in der Benachrichtigung aktiv, auch wenn die App geschlossen wird. Nach drei Minuten Pause kommt eine Erinnerung, die sich selbst wieder entfernt.
- Rekorde, Körpergewicht und ein Rückblick am Monatsersten, den du als Sticker oder Story-Bild in Instagram teilen kannst.
- Jeden Morgen ein Motivationszitat, 365 Stück im Jahr.
- Alle Daten bleiben auf dem Gerät. Export und Import als Datei für den Umzug aufs neue Handy.

## Bauen

Voraussetzungen sind JDK 17 oder neuer und das Android SDK mit Plattform 35.

```sh
./gradlew assembleDebug
```

Die APK liegt danach in `app/build/outputs/apk/debug/`. Für einen signierten Release-Build legst du `keystore/keystore.properties` mit `storeFile`, `storePassword`, `keyAlias` und `keyPassword` an und baust mit `./gradlew assembleRelease`. Ohne diese Datei entsteht eine unsignierte Release-APK.

Die App braucht Android 10 oder neuer. Die Oberfläche ist eine Web-App in `app/src/main/assets/web`, die in einer WebView läuft. Hintergrunddienst, Benachrichtigungen, Wecker und Teilen sind nativ in Java umgesetzt, ohne zusätzliche Bibliotheken.

## Quellen

Die Übungsbilder stammen aus [free-exercise-db](https://github.com/yuhonas/free-exercise-db) (Unlicense). Mitgeliefert werden außerdem die Schrift [Inter](https://github.com/rsms/inter) (SIL Open Font License) und [Preact](https://github.com/preactjs/preact) (MIT). Die Lizenztexte liegen in `third_party/`.
