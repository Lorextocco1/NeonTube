<p align="center">
  <img src="app/src/main/res/drawable/ic_neontube_launcher_art.png" alt="NeonTube Logo" width="180" />
</p>

<h1 align="center">NeonTube</h1>

<p align="center">
  Client Android alternativo per YouTube con estetica Neon / Material Design 3, funzionamento 100% locale o con sincronizzazione bidirezionale dell'account, download organizzati per formato e modalità offline automatica.
</p>

---

## Nota dell'autore

Ho sempre voluto creare un YouTube personale, fin dalla mia prima applicazione, che ai tempi era un tool per le mod di *Dragon Ball Xenoverse 2* per la precisione. Dopo aver realizzato cinque o sei app diverse — tra applicazioni Linux e soprattutto applicazioni Android, piattaforma con cui mi trovo particolarmente in affinità — sono riuscito a costruire il mio YouTube personale, sistemando tutte quelle cose che non mi piacevano del YouTube originale e implementando anche un sistema di download suddiviso e ordinato.

Qui sotto ci sono tutti i dettagli: cosa ho utilizzato, quali sono le funzioni che ho cambiato o aggiunto e, soprattutto, il fatto che l'app può restare completamente locale. Ma volendo — ed è qui che mi sono davvero impegnato — puoi collegare il tuo account YouTube/Google e avere la condivisione degli iscritti, della cronologia (che ho finalmente separato in due cronologie distinte tra **Video** e **Shorts**), dei **Guarda più tardi** e delle **playlist**: c'è tutto, è come essere sul YouTube originale. Inoltre il collegamento non è unilaterale: se aggiungi un video in *Guarda più tardi*, crei una playlist o guardi un video nella mia app, tutto viene registrato e sincronizzato anche sul tuo account YouTube.

Soprattutto, a differenza di molti altri client e fork di YouTube, qui non ci sono infinite schermate di impostazioni: l'app è pronta all'uso così come la vedi, salvo ovviamente l'essenziale — ovvero la cartella di destinazione dei file scaricati e le opzioni di qualità, formato o traccia audio nel momento in cui premi il pulsante **Download**. Non ho la pretesa che sia il miglior client di YouTube mai realizzato, ma a mio parere merita almeno un'occhiata: grazie all'immediatezza, alla facilità d'uso e a uno stile visivo personale basato su effetti neon e Material Design 3, saprà soddisfarvi.

---

## A cosa serve

**NeonTube** nasce per offrire un'esperienza di visione su Android pulita, veloce e ordinata, senza pubblicità nei feed e senza menu dispersivi. Può essere usata fin da subito **in modalità locale** (salvando iscrizioni, cronologia, playlist e file scaricati solo sul dispositivo) oppure **collegando il proprio account Google/YouTube** per mantenere tutto sincronizzato in tempo reale tra dispositivi.

---

## Funzioni principali

- **Home personalizzata e ricerca avanzata**
  - Feed Home dinamico basato sui tuoi gusti, sulla cronologia e sui consigli del tuo account (con caricamento progressivo infinito).
  - Barra di ricerca fluttuante con suggerimenti, cronologia delle ricerche e schede dedicate per video e canali.
- **Iscritti e Pagine Canale complete**
  - Feed unificato dei canali seguiti con paginazione progressiva in memoria controllata per poter scorrere anche i video meno recenti senza rallentamenti.
  - Filtro rapido per singolo canale e finestra **"Tutti i canali"** con ricerca interna.
  - Pagina canale completa con tab **Tutti**, **Video**, **Shorts**, **Playlist** (caricamento incrementale) e **Post della community**, oltre alla **campanella notifiche** gestita in background.
- **Raccolta ordinata e Cronologia separata**
  - **Cronologia video** e **Cronologia Shorts** completamente separate, entrambe con anteprima orizzontale e schermata espansa dedicata.
  - Sezioni **Guarda più tardi** e **Playlist** (incluse playlist create direttamente dai video o dagli Shorts tramite pannello rapido).
- **Sincronizzazione account YouTube bidirezionale (opzionale)**
  - Accesso integrato al proprio account Google/YouTube per importare e aggiornare Iscritti, Cronologia, Guarda più tardi e Playlist salvate.
  - Scrittura bidirezionale: riproduzioni (con avanzamento temporale), aggiunte/rimozioni in *Guarda più tardi*, iscrizioni ai canali e creazione/modifica delle playlist vengono riflesse anche su YouTube.
- **Player Video, Shorts e Player Musicale offline**
  - **Player Video globale** riducibile a mini-player fluttuante con gesture, coda di riproduzione per le playlist, **sottotitoli** selezionabili e cambio **traccia audio / doppiaggio multilingua**.
  - **Player Shorts** verticale a schermo intero con scorrimento continuo, controlli rapidi e salvataggio in cronologia/playlist.
  - **Player Musicale dedicato** riservato ai brani scaricati nella sezione *Audio*, con controlli dedicati per l'ascolto in stile lettore musicale.
- **Sistema Download organizzato & Modalità Offline automatica**
  - Finestra di download diretta con scelta di **Video + Audio** o **Solo Audio**, selezione risoluzione, qualità audio e lingua del doppiaggio, oltre al download di intere playlist.
  - Scelta libera della destinazione: memoria interna privata dell'app oppure una cartella personalizzata del dispositivo tramite Storage Access Framework (SAF).
  - Sezione **Download** suddivisa automaticamente in tab: **Tutti**, **Shorts**, **Video**, **Playlist** e **Audio** (con possibilità di creare anche playlist locali dedicate ai soli contenuti scaricati).
  - **Rilevamento assenza di rete**: quando il dispositivo è offline, l'app passa automaticamente alla sezione **Download** trasformandosi in un vero player offline autonomo.

---

## Differenze rispetto a YouTube originale

| Aspetto | YouTube originale | NeonTube |
| :--- | :--- | :--- |
| **Pubblicità e rumore visivo** | Annunci nei feed, banner sponsorizzati e suggerimenti invasivi | Nessuna pubblicità nei feed; interfaccia pulita con stile Neon scuro |
| **Cronologia Video e Shorts** | Shorts raggruppati in un piccolo riquadro dentro un'unica cronologia mista | **Due cronologie completamente separate e paritarie** (*Cronologia video* e *Cronologia Shorts*) |
| **Download e formati** | Limitati all'abbonamento e bloccati dentro l'app | Download liberi con scelta di risoluzione, solo traccia audio, lingua doppiaggio e cartella personalizzata |
| **Archivio offline** | Lista unica poco differenziata | Sezione **Download** divisa in *Shorts*, *Video*, *Playlist* e *Audio*, più playlist offline dedicate |
| **Musica / Solo Audio** | Gestita tramite app separata o mista ai video normali | Player musicale dedicato integrato per le tracce scaricate in solo audio |
| **Assenza di connessione** | Schermata di errore / accesso parziale | Passaggio automatico alla modalità **YouTube Offline** con accesso diretto ai soli contenuti scaricati |
| **Impostazioni** | Decine di sottomenu e opzioni sparse | Zero configurazioni superflue: solo scelta cartella di salvataggio e parametri al click su *Download* |
| **Privacy e account** | Account obbligatorio per la maggior parte delle funzioni personali | Utilizzabile al 100% in locale oppure con sincronizzazione bidirezionale opzionale dell'account Google/YouTube |

---

## Strumenti e tecnologie utilizzate

- **Linguaggio:** Kotlin
- **Interfaccia utente:** Jetpack Compose & Material Design 3 (`Edge-to-Edge`, animazioni ed effetti glow neon personalizzati)
- **Architettura:** MVVM con `ViewModel`, `StateFlow`, `Navigation Compose`, Kotlin Coroutines & Flow
- **Riproduzione multimediale:** AndroidX Media3 (`ExoPlayer`, `MediaSession`, controlli di sistema e notifica multimediale)
- **Estrazione stream e feed:** NewPipe Extractor + client HTTP/InnerTube (`OkHttp`, `Retrofit`, `Moshi`)
- **Database locale:** Room (`SQLite` con KSP) per cronologia, iscrizioni, playlist, preferiti e indice download
- **Storage e file:** Android Storage Access Framework (`DocumentFile`) & memoria interna gestita
- **Task in background e notifiche:** AndroidX WorkManager + NotificationManager per controlli periodici dei nuovi upload dei canali seguiti
- **Caricamento immagini:** Coil (`coil-compose`)
- **Build system:** Gradle Kotlin DSL (Android SDK 24 – 36)

---

## Compilazione

1. Clona la repository e aprila con **Android Studio** (JDK 11+ / Android SDK 36).
2. Sincronizza il progetto con Gradle ed esegui sulla tua device o emulatore:
   ```bash
   gradle :app:assembleDebug
   ```
3. Per eseguire i test unitari locali:
   ```bash
   gradle :app:testDebugUnitTest
   ```
