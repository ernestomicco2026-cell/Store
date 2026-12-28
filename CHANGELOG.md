# MG4 Store — versioni / changelog

[Italiano](#italiano) · [English](#english)

## Italiano

#### 0.4.7
Novità
- «Salta questa versione» nella scheda di un'app con un aggiornamento: quella versione non viene più installata, nemmeno da «Aggiorna tutto», finché non ne esce una più nuova; «Annulla salto» la riporta. Gli aggiornamenti obbligatori non si possono saltare
- «Altre versioni» nella scheda: si può installare una delle ultime cinque versioni di un'app (launcher compresi), con note e dimensione. Per tornare a una versione più vecchia serve l'auto ferma in P; se Android non permette di tenere i dati, lo store chiede prima di disinstallare. Per il launcher riattiva prima la home originale MG
- Le versioni sconsigliate non compaiono mai

Correzioni
- Avvio: un controllo in più perché lo store non legga le sue impostazioni prima che l'auto abbia finito di avviarsi

#### 0.4.6
- **Modalità officina per tutte le app**: un tasto in Impostazioni → Sistema la attiva per 1, 3 o 7 giorni in tutte le
  app MG4 che la conoscono; sotto, l'elenco delle app installate dice quali la seguono e quali vanno messe in officina
  a mano. Fino alla scadenza lo store non controlla gli aggiornamenti da solo e non manda notifiche (a mano si può).
- **Icone che seguono il tema**: col tema chiaro le icone chiare delle app MG4, col tema scuro quelle scure.
- **Novità dopo l'aggiornamento**: la prima volta che lo store si apre dopo un aggiornamento mostra le sue novità.
- Le app di altri autori dicono «non fa parte delle app di ernestomicco2026-cell», come voce normale «Da sapere».

#### 0.4.5
- **App divise per autore**: la griglia si divide in sezioni, una per profilo GitHub. In cima le app dell'ecosistema
  (ernestomicco2026-cell), sotto, separate da una riga, quelle di altri autori, con un bordo sottile. Anche l'elenco
  degli aggiornamenti è diviso per autore.
- **Prima app di un altro autore**: MG4 360 Camera App di jamakr4 (licenza GPL-3.0), solo per SWI68 e SWI133. Lo store
  ricorda la sua firma alla prima installazione e la aggiorna solo se resta la stessa. Prima di disinstallarla ricorda
  di usare Parking → Restore OEM camera dentro l'app.
- **Tasti X e ingranaggio** uguali a quelli delle altre app MG4; X piccola nelle schede e nelle impostazioni.
- **Licenza** in Impostazioni → Sistema: GNU GPL-3.0 o successive, con il testo completo.

#### 0.4.4
- **Controllo dell'APK prima di installare**: lo store confronta dimensione e sha256 di ogni app scaricata (Store
  compreso) con quelli del catalogo. Se non sono uguali non la installa e mostra il codice **APP-3**.
- **MG4 Vista tolta dallo store**: prima di disinstallarla lo store fa rimettere a posto la telecamera originale,
  così in retromarcia si apre di nuovo anche senza il launcher.
- Compilazione più semplice: gli strumenti mancanti si scaricano da soli, con controllo.

#### 0.4.3
- **Avviso ALPHA più chiaro**: prima di installare un'app ALPHA compare un riquadro giallo con il triangolo di
  pericolo. Dice che l'app è ancora in sviluppo, che può essere pericolosa da usare e che non va usata durante la guida.

#### 0.4.2
- **Task Manager**: lo store riconosce l'edizione installata (normale o di sistema) e aggiorna quella giusta; niente più
  errore «UPDATE_INCOMPATIBLE». Se l'app sull'auto non è di nessuna delle due edizioni, lo store spiega di
  disinstallarla e reinstallarla.
- **Aggiorna tutto senza rete**: se la connessione cade, gli aggiornamenti si mettono in pausa e ripartono da soli
  appena torna (una volta), invece di fallire tutti insieme.
- **Log più chiari**: una riga separa le righe delle versioni vecchie, e il riepilogo dei controlli riguarda solo la
  versione in uso.
- **Icona nuova**, nello stile di MG4 Energia.
- Tolti dal repository i vecchi pezzi da 40 MB della WebView di MG4 Browser (si usano quelli da 8 MB).

#### 0.4.0
- Nuova etichetta **ALPHA** (arancio) per le app ancora molto acerbe: prima di installarle lo store chiede conferma.
- Con la **connessione dati** dell'auto lo store chiede l'ok prima di scaricare, mostrando i MB; in Wi-Fi parte subito.
- **Impostazioni** come nelle altre app MG4: Aggiornamenti, Aspetto e lingua, Sistema (con *Disinstalla*).
- Se il server dei log non accetta ancora i log dello store, restano in coda (al massimo 3) e si riprova il giorno dopo.

#### 0.3.3
- **X per chiudere** in alto a destra, come in MG4 Clima: chiude lo store e torna all'app da cui eri arrivato,
  di solito il launcher (segnalazione SWI132 #5). Anche il tasto indietro torna lì.
- Tema **«Come il launcher»**: lo store cambia giorno/notte insieme al launcher, anche se era aperto dietro.
- **Log e controllo funzioni** nelle impostazioni: *Invia log*, invio automatico (spegnibile) e *Controllo funzioni*
  con ✓ / ✗ per ogni novità della versione.
- **MG4 Browser**: il motore web (WebView 138) è diviso in pezzi da 8 MB, così su una connessione debole il download
  non riparte più da capo.

#### 0.3.2
- Le app in prova hanno un'**etichetta BETA** gialla accanto al nome, nella griglia e nella scheda dell'app.

#### 0.3.1
- **Senza internet** lo store mostra l'ultimo catalogo scaricato, con una striscia che dice da quando è offline:
  le app installate si aprono e si disinstallano anche senza rete.
- Quando la rete torna, lo store **riprova da solo**.
- Schermate di caricamento ed errore rifatte: indicatore animato, testo chiaro e un **codice breve** (per esempio
  `RETE-1` o `HTTP 502`) da mandare nelle segnalazioni, al posto del messaggio tecnico di Android.
- Il pulsante di aggiornamento in alto non cancella più la griglia mentre ricarica.
- Durante il download la griglia non salta più in cima a ogni avanzamento.
- Se un'installazione non riesce, il messaggio dice il motivo con un codice breve.
- Dopo essersi aggiornato da solo, lo store si riapre.
- Corretto un caso in cui lo store poteva restare bloccato se Android chiedeva una conferma.

#### 0.3.0
- **Riquadri delle app più grandi**, più facili da leggere e da toccare.
- Pulsante **Disinstalla** (il cestino), con conferma.
- Se il launcher viene tolto dal menu App di Android, lo store **riaccende la home MG originale**: l'auto non resta
  su *Smartphone starting*.

#### 0.2.1
- Lo store si apre **a schermo intero**, senza le barre di sistema, come il launcher.
- Titolo **Store** al centro, con il software dell'auto e il numero di app sotto.

#### 0.2.0
- **Icone vere** delle app, prese dai loro repository.
- Barra **Aggiornamenti disponibili** con il tasto **Aggiorna tutto**.
- **Notifica** degli aggiornamenti ogni 6 ore, anche con lo store chiuso.
- Lo store **si aggiorna da solo**: la sua versione nuova compare nella griglia quando esce.
- Una sola voce per **MG4 Task Manager**.

#### 0.1.1
- Sotto i messaggi di errore compare il motivo tecnico, utile per le segnalazioni.

#### 0.1.0 (prima versione)
- Griglia delle app adatte al software dell'auto, con Installa, Aggiorna e Apri.
- Riconoscimento automatico dell'auto, senza codici.
- Installazione con un tocco, senza chiavetta USB.
- 8 lingue, tema giorno e notte.

## English

#### 0.4.7
New
- «Skip this version» in the details of an app with an update: that version is no longer installed, not even by «Update all», until a newer one comes out; «Undo skip» brings it back. Mandatory updates can't be skipped
- «Other versions» in the details: you can install one of an app's last five versions (launchers included), with notes and size. Going back to an older version needs the car stopped in P; if Android doesn't allow keeping the data, the store asks before uninstalling. For the launcher it first turns the original MG home back on
- Versions marked as not recommended never show up

Fixes
- Start-up: an extra check so the store doesn't read its settings before the car has finished starting up

#### 0.4.6
- **Workshop mode for all apps**: a button in Settings → System turns it on for 1, 3 or 7 days in all the MG4 apps
  that support it; below, the list of installed apps shows which ones follow it and which must be set by hand. Until
  it ends the store doesn't check for updates by itself and sends no notifications (manual updates still work).
- **Icons that follow the theme**: light icons of the MG4 apps with the light theme, dark ones with the dark theme.
- **What's new after updating**: the first time the store opens after an update it shows what's new.
- Apps by other authors say «not one of the ernestomicco2026-cell apps», as a plain «Good to know» entry.

#### 0.4.5
- **Apps by author**: the grid is split into sections, one per GitHub profile. The ecosystem apps
  (ernestomicco2026-cell) come first; below, after a line, those by other authors, with a thin border. The list of
  updates is split by author too.
- **First app by another author**: MG4 360 Camera App by jamakr4 (GPL-3.0 license), only for SWI68 and SWI133. The
  store remembers its signature at the first install and updates it only if it stays the same. Before uninstalling it,
  it reminds you to use Parking → Restore OEM camera inside the app.
- **X and gear buttons** the same as in the other MG4 apps; small X in the details and settings.
- **License** in Settings → System: GNU GPL-3.0 or later, with the full text.

#### 0.4.4
- **APK check before installing**: the store compares size and sha256 of every downloaded app (Store included)
  with the catalogue. If they don't match it doesn't install it and shows code **APP-3**.
- **MG4 Vista removed from the store**: before uninstalling it, the store restores the original camera, so it opens
  again in reverse even without the launcher.
- Simpler build: missing tools are downloaded automatically, with checks.

#### 0.4.3
- **Clearer ALPHA warning**: before installing an ALPHA app, a yellow box with the danger triangle appears. It says the
  app is still in development, may be dangerous to use and must not be used while driving.

#### 0.4.2
- **Task Manager**: the store recognises the installed edition (normal or system) and updates the right one; no more
  "UPDATE_INCOMPATIBLE" error. If the app on the car is neither edition, the store explains to uninstall and reinstall
  it.
- **Update all without network**: if the connection drops, updates pause and resume by themselves as soon as it is
  back (once), instead of all failing together.
- **Clearer logs**: a line separates the lines of older versions, and the check summary covers only the current
  version.
- **New icon**, in the style of MG4 Energia.
- Removed from the repository the old 40 MB pieces of the MG4 Browser WebView (the 8 MB pieces are used).

#### 0.4.0
- New **ALPHA** label (orange) for very early apps: the store asks for confirmation before installing them.
- On the car's **mobile data** the store asks before downloading, showing the size in MB; on Wi-Fi it starts right away.
- **Settings** like in the other MG4 apps: Updates, Look and language, System (with *Uninstall*).
- If the log server does not accept the store's logs yet, they stay queued (at most 3) and it tries again the next day.

#### 0.3.3
- **X to close** in the top right corner, like in MG4 Clima: it closes the store and takes you back to the app you
  came from, usually the launcher (report SWI132 #5). The back key goes there too.
- **"Same as launcher"** theme: the store switches day/night together with the launcher, even when it was open
  in the background.
- **Logs and function check** in the settings: *Send log*, automatic sending (can be turned off) and *Function check*
  with ✓ / ✗ for each new feature of the version.
- **MG4 Browser**: the web engine (WebView 138) is split into 8 MB pieces, so on a weak connection the download no
  longer starts over from scratch.

#### 0.3.2
- Apps in testing show a yellow **BETA label** next to their name, in the grid and on the app page.

#### 0.3.1
- **Without internet** the store shows the last downloaded catalog, with a bar saying how long it has been offline:
  installed apps can still be opened and uninstalled.
- When the network comes back, the store **tries again by itself**.
- Loading and error screens redone: animated indicator, clear text and a **short code** (for example `RETE-1` or
  `HTTP 502`) to include in reports, instead of Android's technical message.
- The refresh button at the top no longer clears the grid while reloading.
- While downloading, the grid no longer jumps back to the top at every step.
- If an installation fails, the message gives the reason with a short code.
- After updating itself, the store reopens.
- Fixed a case where the store could get stuck if Android asked for a confirmation.

#### 0.3.0
- **Bigger app tiles**, easier to read and to tap.
- **Uninstall** button (the bin), with confirmation.
- If the launcher is removed from the Android Apps menu, the store **turns the original MG home back on**: the car
  doesn't get stuck on *Smartphone starting*.

#### 0.2.1
- The store opens **full screen**, without the system bars, like the launcher.
- **Store** title in the centre, with the car's software and the number of apps below.

#### 0.2.0
- **Real icons** of the apps, taken from their repositories.
- **Updates available** bar with the **Update all** button.
- Update **notification** every 6 hours, even with the store closed.
- The store **updates itself**: its new version appears in the grid when it's out.
- A single entry for **MG4 Task Manager**.

#### 0.1.1
- The technical reason now appears under error messages, useful for reports.

#### 0.1.0 (first version)
- Grid of the apps that fit the car's software, with Install, Update and Open.
- Automatic car recognition, no codes.
- One-tap installation, no USB stick.
- 8 languages, day and night theme.
