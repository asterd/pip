# Pip

Un piccolo assistente animato per Android: vive sul bordo dello schermo e apre app, note, promemoria, timer, calcoli e quattro giochi.
Kotlin e viste native, nessuna libreria, nessun accesso a internet. Italiano e inglese. Android 12 o successivo.

## Compilare

Servono JDK 17 o successivo e l'SDK Android 35.

    ./gradlew assembleRelease     # app/build/outputs/apk/release
    ./gradlew testDebugUnitTest   # test e schermate in app/build/screens

La versione release è firmata con la chiave di debug locale (`~/.android/debug.keystore`): un aggiornamento si installa sopra
quello precedente solo se firmato con la stessa chiave. La chiave non va mai messa nel repository.

## Dove si trova cosa

| File | Contenuto |
| --- | --- |
| `PipService`, `HandleView` | Pip sul bordo dello schermo, fumetti, avvisi |
| `Guard` | Tiene acceso il servizio, riavvii, motivo dell'ultima chiusura |
| `PanelView`, `Panel` | Il pannello e la schermata che lo ospita |
| `Brain`, `BrainEn` | Comprensione delle frasi, in italiano e in inglese |
| `AppSearch` | Ricerca delle app, tollerante agli errori |
| `Reminders`, `Data`, `Quick`, `Habits` | Dati salvati sul telefono |
| `PipView`, `Skin`, `Outfit`, `Art` | Disegno e animazioni |
| `Stage`, `Game`, `Puff*`, `Land*`, `Munch*` | Giochi |
