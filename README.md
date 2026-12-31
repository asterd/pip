# Pip

Assistente animato per Android. Sta sul bordo dello schermo: toccandolo cerchi app, prendi note, imposti timer e promemoria, tieni la lista della spesa, fai calcoli. Include sette giochi.

**[Scarica Pip 0.33](https://github.com/asterd/pip/raw/main/download/Pip.apk)** · circa 1,2 MB · Android 12 o successivo · italiano, inglese e spagnolo

![Pip con i suoi quattro aspetti e gli accessori delle feste](docs/aspetti.png)

## Cosa fa

![Il pannello di Pip: alzato con comandi e tutte le app, le lettere sotto al pollice, cosa fare di un testo copiato, un promemoria](docs/pannello.png)

- **App:** le recenti e quelle che usi di solito a quell'ora. La ricerca accetta pezzi di nome, iniziali ed errori di battitura.
- **Lettere:** scorri le lettere in basso, sali sull'app e lascia. Trascina il pannello in su per i comandi rapidi e tutte le app; tieni premuta un'app per fissarla in cima.
- **Testi copiati o condivisi:** Pip propone di chiamare, scrivere su WhatsApp senza salvare il contatto, aprire la mappa, ricordartelo. Legge gli appunti solo quando tocchi la riga.
- **Promemoria, timer e sveglie:** scrivi o detta `ricordami domani alle 9 di chiamare Anna` oppure `timer pasta 8`. Anche ripetuti: `ricordami ogni lunedì alle 9 di buttare la plastica`. Tocca un promemoria per cambiare testo, giorno, ora, ripetizione e avviso: può suonare come una sveglia, come una notifica (con la suoneria che vuoi), solo vibrare o restare in silenzio. Gli avvisi si posticipano di 10 minuti, di un'ora o a domani; i timer si mettono in pausa e si modificano. L'avviso dei nuovi promemoria si sceglie nelle impostazioni.
- **Promemoria durante il giorno:** `ricordami di bere ogni 2 ore` avvisa solo dalle 8 alle 22.
- **Memoria:** scrivi `ho messo il passaporto nel cassetto` e poi chiedi `dov'è il passaporto?`. Vale anche per le cose fatte: `ho cambiato il filtro`, poi `quando ho cambiato il filtro?`. Dalla terza volta dice anche ogni quanto lo fai.
- **Promemoria al momento giusto:** `ricordami di richiamare Anna dopo la chiamata`, `quando stacco il caricatore`, `quando metto in carica`, `quando metto le cuffie`, `la prossima volta che sblocco il telefono`. Servono Pip attivo e nessun permesso in più.
- **Foglietto a vista:** `tieni a vista gate B22` lascia una nota sopra le altre app. Si trascina, si piega con un tocco e si toglie con la crocetta.
- **Dal testo selezionato:** in molte app, selezionando un testo compare *Pip* nel menu: da lì chiami, salvi, ricordi o tieni a vista.
- **Lista della spesa:** `aggiungi latte, uova e pane alla spesa`, poi spunti quello che prendi. La lista si può anche inviare.
- **Concentrazione:** `concentrati 25 min` avvia il conto alla rovescia, poi Pip propone una pausa e un altro giro.
- **Respiro:** scrivi `respira` e segui Pip che si gonfia e si sgonfia, per uno, due o cinque minuti.
- **Tu e Pip:** usandolo guadagni cuori, che non si perdono mai, e sblocchi sei accessori.
- **Widget:** prossimo promemoria o spesa nella schermata Home, con microfono e nuovo promemoria a un tocco. Si aggiunge dalle impostazioni di Pip.
- **Note** al volo, che ritrovi anche dalla ricerca, e **numeri rapidi** da chiamare.
- **Risposte:** `18% di 240`, `5 miglia in km`, `quanti giorni a Pasqua`.
- **Comandi:** torcia, indicazioni, ricerca sul web, `testa o croce`, `2 dadi`, `numero da 1 a 100`, `scegli tra pizza, sushi o pasta`. I più usati sono pronti da toccare in **Chiedi a Pip**; mentre scrivi, Pip suggerisce gli altri. Il risultato appare sempre in una scheda in cima al pannello.
- **Telefono, scrivendo o a voce:** `volume al 50%`, `pausa`, `prossima canzone`, `vibrazione`, `scrivi a Anna che arrivo tardi`, `aggiungi al calendario cena venerdì alle 20`. Wi-Fi, Bluetooth, luminosità e modalità aereo si aprono nella schermata giusta, perché Android non permette alle app di cambiarli. Messaggi e chiamate li confermi sempre tu.
- **Personalizzazione:** quattro aspetti, quattro icone, accessori per le feste.

### Sfondi

![I quattordici sfondi animati di Pip](docs/sfondi.png)

Quattordici scene animate, calcolate dalla scheda grafica, oppure una tua foto, che resta sul telefono. Si possono usare in due modi:

- **Tutto Pip:** il pannello che si apre toccando Pip, le impostazioni, il menu dei giochi, le abitudini, i numeri rapidi e le informazioni.
- **Solo il pannello:** per averlo diverso dal resto.

Nel pannello lo sfondo riempie il riquadro che scorre, sotto alle icone; con **Dietro al pannello** scegli se lasciare trasparente il resto dello schermo o riempirlo con lo stesso sfondo, sfocato.

![Il pannello con Aurora, Abisso, Ciliegi e Neon](docs/pannello-sfondi.png)

La galleria si apre dalle impostazioni o scrivendo `sfondi`. Per togliere uno sfondo c'è **Rimuovi** accanto a ogni voce, sia nella galleria sia nelle impostazioni. Lo sfondo del telefono non viene mai modificato. Le scene si muovono da Android 13 in su; su Android 12 diventano sfumature.

### Movimento

Il pannello segue il dito e si può fermare o invertire a metà strada. Con *Rimuovi animazioni* attivo in Android, le animazioni sono disattivate.

Le regole vengono dallo studio di guide aperte sul design delle interfacce: [emilkowalski/skills](https://github.com/emilkowalski/skills), [tactile-design](https://github.com/kosta4a/tactile-design), [genjutsu](https://github.com/AThevon/genjutsu), [impeccable](https://github.com/pbakaus/impeccable), [make-interfaces-feel-better](https://github.com/jakubkrehel/make-interfaces-feel-better) e [anti-slop](https://github.com/miqdadbadjuber/anti-slop). Nessun loro codice è incluso.

### Suggerimenti su misura

Pip propone qualcosa solo quando serve, a partire da quello che gli hai già detto o fatto fare. Tutto resta sul telefono.

- **Il solito timer,** se a quest'ora lo usi spesso.
- **Quello che continui a rimandare:** dopo tre rinvii propone di spostarlo a domani mattina.
- **Quello che è ora di rifare,** in base ai ricordi: «Cambiato il filtro: 34 giorni fa. Di solito passano 30 giorni».
- **La batteria,** se la sera è scarica e la mattina dopo hai una sveglia.
- **La spesa,** il sabato mattina.

Ne mostra uno alla volta nel pannello, e al massimo uno al giorno sul bordo dello schermo. Con la crocetta sparisce per tre giorni; alla seconda, quel tipo non torna più. Si spengono e si azzerano dalle impostazioni.

Anche le sue frasi cambiano: dipendono dal momento, da un record o da un promemoria finalmente fatto, e da quanto siete amici.

### Rapido, e mai in mezzo

- **Tocco:** apre il pannello, che si prepara appena il dito tocca Pip.
- **Swipe verso l'interno:** apre con la tastiera pronta. **Swipe verso l'alto:** detta.
- **Tieni premuta l'icona di Pip** per dettare, cercare, creare un promemoria o vedere la spesa.
- **Si fa da parte** con video, giochi e libri a schermo intero, e non manda messaggi durante le chiamate, mentre scrivi o in Non disturbare. Se chiudi subito un suo messaggio, il successivo arriva più tardi.
- **Per nasconderlo un'ora,** tienilo premuto e trascinalo in basso, oppure scrivi `nasconditi fino a domani`.
- **Modalità discreta** nelle impostazioni: semitrasparente, fermo e senza messaggi.

### Sette giochi

![Il menu dei giochi, tre piani e una scelta di Sotto il letto, due castelli di Lancia Pip, un livello di Weights, un capo di Pioggia di coccole, Paese Morbido, Acchiappa le fragole, un rompicapo](docs/giochi.png)

- ***Sotto il letto*:** un'avventura in prima persona, a metà fra uno sparatutto e un gioco di ruolo, in cui nessuno si fa male. Scendi in un sogno di cuscini e calmi gli imbronciati lanciando coccole. I piani sono infiniti e diversi ogni volta, con obiettivi, stranezze come il pavimento di budino e un gran broncio ogni cinque. Salendo di livello scegli un talento; per strada trovi 48 giocattoli, amici che ti seguono e incontri strambi. La partita si riprende da dove l'avevi lasciata.
- ***Lancia Pip*:** si gioca in orizzontale. Con la fionda si buttano giù 24 castelli di cuscini, biscotti e cioccolato, in quattro mondi. Ogni tiro ha un potere da attivare in volo, l'ordine lo scegli tu e ci sono tre aiuti da usare quando serve. Con tre stelle si apre la sfida: tiri contati, gusci e una corona da vincere. C'è anche la modalità senza fine.
- ***Weights*:** Pip regge una trave e tu ci posi sopra quello che arriva, senza farla inclinare troppo. Il ghiaccio si scioglie, i gomitoli rotolano, i palloncini tirano su, dalle uova nascono pulcini pesanti. 24 livelli e la modalità Resistenza.
- ***Fame di numeri*:** unisci i batuffoli per fare la somma richiesta. A tempo, senza fretta, nella sfida del giorno, o nei 48 rompicapo in cui non deve avanzare nulla.
- ***Paese Morbido*:** quattro mondi, 32 livelli, poi si prosegue senza fine. Doppio salto, una meccanica nuova per mondo, tre medaglie nascoste per livello, tempi da battere.
- ***Pioggia di coccole*:** ondate disegnate a mano, nemici che si tuffano, mirano o si riparano, tre capi. Sfiorare le lacrime carica l'abbraccione.
- ***Acchiappa le fragole*:** impila la frutta in testa e portala nel cesto. Più la pila è alta, più rende e più è facile perderla. Ogni giorno c'è una quota.

In *Fragole* e *Coccole* fra un turno e l'altro scegli un potenziamento, e le missioni ne sbloccano di nuovi.

<sub>Schermate generate dai test con dati inventati: sul telefono compaiono le icone vere delle app.</sub>

## Installare Pip

Pip non è sul Play Store, quindi Android chiede qualche conferma in più. I nomi delle voci possono cambiare un po' da un telefono all'altro.

### 1. Installa il file

1. Dal telefono, scarica [`Pip.apk`](https://github.com/asterd/pip/raw/main/download/Pip.apk) e aprilo.
2. Se Android blocca l'installazione, tocca **Impostazioni** nell'avviso e attiva **Consenti da questa origine** per il browser o il gestore file che stai usando.
3. Torna indietro e tocca **Installa**. Se Play Protect segnala un'app sconosciuta, puoi farla analizzare prima di continuare.
4. A installazione finita, disattiva di nuovo **Consenti da questa origine**.

Su alcuni Samsung l'installazione è fermata da **Blocco automatico**, in *Impostazioni → Sicurezza e privacy*. Se lo disattivi per installare Pip, riattivalo subito dopo.

### 2. Sblocca le impostazioni con restrizioni

Per le app installate fuori dallo store, Android può mostrare alcuni permessi in grigio o con l'avviso **Impostazione con restrizioni**. Si sbloccano così:

1. Apri Pip e tocca **Consenti** accanto a *Mostra sopra altre app*. Prova ad attivarlo e chiudi l'avviso: la voce del punto 3 compare solo dopo questo tentativo.
2. Apri *Impostazioni → App → Pip*, oppure tieni premuta l'icona di Pip e tocca **Informazioni app**.
3. Tocca **⋮** in alto a destra, poi **Consenti impostazioni con restrizioni**, e conferma con PIN o impronta. Su alcuni telefoni la voce è direttamente nella pagina.
4. Torna in Pip e tocca di nuovo **Consenti**.

Vedi anche la [guida di Google](https://support.google.com/android/answer/12623953). Fallo solo per app di cui ti fidi. Se il telefono è gestito dalla tua azienda, la voce può essere bloccata: in quel caso chiedi a chi lo amministra.

### 3. Dai i permessi che ti servono

![Le impostazioni di Pip prima e dopo l'attivazione](docs/impostazioni.png)

| Permesso | A cosa serve | |
| --- | --- | --- |
| Mostra sopra altre app | Tenere Pip sul bordo dello schermo | Necessario |
| Batteria senza restrizioni | Evitare che Android lo chiuda | Consigliato |
| Notifiche | Promemoria e timer | Consigliato |
| Accesso ai dati di utilizzo | App recenti e abitudini | Facoltativo |
| Contatti, registro chiamate, telefono | Cercare e chiamare le persone | Facoltativo |
| Microfono | Dettare i comandi | Facoltativo |

Poi tocca **Attiva Pip**. Senza permessi puoi comunque provarlo con **Prova Pip** o dal riquadro nelle impostazioni rapide.

### 4. Apri Pip con un gesto

- **Icona o doppio tocco sul retro:** dopo aver attivato Pip aprono il pannello. Per tornare alle impostazioni usa *Icona e doppio tocco* nelle impostazioni di Pip.
- **Assistente del telefono:** in Pip tocca **Imposta** accanto a *Assistente del telefono* e scegli Pip. Si apre scorrendo in diagonale da un angolo in basso o, con i tre pulsanti, tenendo premuto quello centrale. Sostituisce l'assistente attuale; per tornare indietro riselezionalo nella stessa schermata.

### Salvare e ripristinare i dati

Nelle impostazioni, **Salva i tuoi dati** crea un file con note, promemoria, spesa, memoria, cuori, numeri rapidi, app fissate, record e impostazioni. Con **Ripristina i dati** lo ricarichi, anche su un altro telefono: ciò che c'è già resta. Il file non è cifrato, quindi conservalo in un posto sicuro. Restano fuori i permessi, le abitudini, i timer in corso e la foto usata come sfondo.

### Aggiornare

Scarica la nuova versione e installala sopra quella vecchia: note e promemoria restano. **Non disinstallare Pip prima**, perché li cancelleresti.

### Se qualcosa non va

- **Pip sparisce quando non lo usi:** è il risparmio energetico del telefono.
  1. In Pip concedi *Batteria senza restrizioni*. In alternativa: *Impostazioni → App → Pip → Batteria → Senza restrizioni*.
  2. Sui Motorola con Android 16 apri *Batteria → Gestisci le app in background*, scegli Pip e consentigli di restare sempre attivo: è un elenco separato da *Senza restrizioni*. Sui telefoni Samsung aggiungi Pip a *App mai in sospensione*, in *Batteria → Limiti utilizzo in background*. Su Xiaomi, Oppo, OnePlus, Realme, Vivo, Huawei e Honor consenti l'*avvio automatico*. In Pip la voce *Risparmio energetico del telefono* porta alla schermata giusta, quando esiste.
  3. Non usare «Termina» o «Arresto forzato», né app che puliscono la memoria: dopo un arresto forzato Android non permette a Pip di ripartire finché non lo riapri.

  In fondo alle impostazioni di Pip, *Ultima interruzione* dice quando e perché si è chiuso.
- **La notifica «Pip è attivo» dà fastidio:** in Pip, nelle impostazioni, tocca **Nascondi** accanto a *Notifica «Pip è attivo»* e spegni la categoria nella schermata che si apre. Pip resta acceso, e promemoria e timer continuano ad avvisarti.
- **«App non installata»:** la versione presente è firmata con un'altra chiave, per esempio perché l'hai compilata tu. Va disinstallata prima, e i suoi dati si perdono.

## Privacy

Pip non ha il permesso di usare internet, non contiene pubblicità e non raccoglie statistiche. Note, promemoria e abitudini restano sul telefono. Se per la dettatura scegli il servizio vocale del telefono, è quel servizio che può inviare l'audio in rete.

## Verificare il file

SHA-256 di `Pip.apk` 0.33:

    41aaae83c9dae8f4eee91cc58859a57706f6888bcd991c21016a8c031a088f9b

## Compilare

Servono JDK 17 o successivo e l'SDK Android 35.

    ./gradlew assembleRelease     # app/build/outputs/apk/release
    ./gradlew testDebugUnitTest   # test e schermate in app/build/screens

Su Windows usa `gradlew.bat`. La versione release è firmata con la chiave di debug locale (`~/.android/debug.keystore`): un aggiornamento si installa sopra
quello precedente solo se firmato con la stessa chiave. La chiave non va mai messa nel repository.

## Dove si trova cosa

| File | Contenuto |
| --- | --- |
| `PipService`, `HandleView` | Pip sul bordo dello schermo, fumetti, avvisi |
| `Guard` | Tiene acceso il servizio, riavvii, motivo dell'ultima chiusura |
| `PanelView`, `Panel` | Il pannello e la schermata che lo ospita |
| `Brain`, `BrainEn`, `BrainEs` | Comprensione delle frasi, in italiano, inglese e spagnolo |
| `Hints` | Suggerimenti e frasi di Pip |
| `Recall`, `Cues`, `Presence` | Memoria, promemoria legati a un momento, presenza sullo schermo e foglietto |
| `Extra`, `Calm`, `Widget` | Spesa, concentrazione e amicizia; respiro; widget per la Home |
| `Orders` | Comandi per il telefono: volume, musica, messaggi, calendario |
| `Backup` | Salvataggio e ripristino dei dati |
| `AppSearch` | Ricerca delle app, tollerante agli errori |
| `RemindActivity` | Creazione e modifica di promemoria e timer |
| `Reminders`, `Data`, `Quick`, `Habits` | Dati salvati sul telefono |
| `PipView`, `Skin`, `Outfit`, `Art` | Disegno e animazioni |
| `Stage`, `Game`, `GameMenu`, `Quest`, `LevelMap` | Base comune dei giochi, menu, missioni, mappe dei livelli |
| `Sling*`, `Weights*`, `Munch*`, `Puzzle*`, `Land*`, `Puff*`, `Catch*` | Sei dei giochi: regole e, in `*View`, disegno |
| `Dream`, `DreamView`, `Rays` | *Sotto il letto*: regole e piani, schermata, disegno in 3D |
| `Castles` | I 24 castelli, costruiti a mano |
| `Reach`, `Clip` | Lettere sotto al pollice; cosa fare di un testo copiato |
| `Motion` | Molle, risposta al tocco, comparsa delle schermate |
| `Scene`, `Shaders`, `SceneActivity` | Sfondi: disegno e galleria |
| `Flat` | Fisica dei castelli: urti, attrito, pile |
| `Cast` | I personaggi dei giochi: fantasmino, cactus, budino, lumaca e gli altri |
