# MG4 Store — regole del progetto

App store per l'infotainment MG4 (`com.mg4.store`, SWI68, SWI69, SWI132, SWI133). Le app passano dal Worker
Cloudflare «store»; il catalogo `apps.json` lo scrive l'azione «Aggiorna store» partendo da `fonti.json`.

## Come rispondere
- Rispondere sempre in italiano, in modo leggibile, con spiegazioni semplici.
- Se manca qualcosa (un file, un APK, una chiave, uno strumento, un contratto con un'altra app), fermarsi e chiedere
  a Ernesto. Non inventare.
- Quando un lavoro ha una «parte 2», prima fare le domande e costruire solo dopo le risposte.

## Git e GitHub
- Niente va su GitHub (codice, APK, README, `releases/latest.json`, `fonti.json`) senza l'ok esplicito di Ernesto.
  Prima si consegna l'APK da provare, poi, solo dopo l'ok, si fa commit e push.
- Messaggio di commit sempre generico: `Aggiornamento`.
  Autore: `ernestomicco2026-cell <ernesto.micco@gmail.com>`.
  I dettagli delle modifiche vanno solo nel changelog del README.
- Non toccare gli APK vecchi in `releases/` né le Release di GitHub: restano tutti.
  La Release la crea da sola l'azione «Release automatica» (`.github/workflows/release-automatica.yml`) quando si
  pubblica `releases/latest.json`: non crearla a mano.
- I file del repository si cancellano solo se Ernesto lo chiede.
- Altre chat aggiornano il catalogo in parallelo: prima di lavorare `git pull --ff-only`.
- Dopo ogni pubblicazione (di un'app o dello Store) lanciare a mano «Aggiorna store», una volta sola.

## File segreti ed esclusi da git
- Esclusi da git (vedi `.gitignore`): `tools/app-key.txt`, `tools/log-token.txt`, `tools/log-relay.txt`,
  `tools/android.jar`, `tools/d8.jar`, `tools/apksig.jar`, `build/`, `app/res/values*/strings.xml` (generati).
- Mai committarli, mai stamparli, mai scriverli in file del repository, nei messaggi o negli zip.
- La chiave dei log si usa solo verso il ponte Cloudflare, mai verso api.github.com.
- `keys/platform.p12` **NON sta nel repository** (decisione di Ernesto del 16/12, vale per tutti i progetti MG4): sta solo
  nell'Occorrente. Per compilare si copia da `ProgettiMG4/Launcher/SWI68/Occorrente/segreti/platform.p12` in `keys/`
  (esclusa da git). Mai committarla, mai generarne una nuova: con una firma diversa l'app non si aggiorna più.
- La chiave platform è di test e pubblica: per questo lo Store controlla dimensione e sha256 di ogni APK prima di installarlo: la firma da sola non basta.

## Testi, grafica, log
- Testi in 8 lingue in `tools/i18n.py` (it, en, es, de, pt, fr, tr, pl), niente testi scritti nel codice.
- Palette MG4 fissa (ALPHA FF7A3D, DANGER E5484D, BETA F5B335): nessun colore nuovo senza chiedere. Schermo 1920×720.
- Log solo tramite il ponte Cloudflare (cartelle `STORE-<modello>/<id>/<data>/` del repository `mg4-launcher-logs`),
  nessun dato personale, date con `Locale.US`; le prove non vanno nelle cartelle vere senza ok.
- Ogni novità o correzione ha la sua verifica nel Controllo funzioni (`Controlli.java`, riga `verifica.<nome>` nei
  log). Dalla 0.4.6 il copione di MG4 Collaudo non serve più (decisione di Ernesto).

## Regole comuni con le altre app MG4 (0.4.8)
- **Officina comune** (contratto uguale in tutte le app, non cambiarlo): Settings.Global `mg4_officina_fino` = fine in
  ms UTC come testo (vuota, «0», non numerica o passata = spenta), `mg4_officina_da` = pacchetto di chi l'ha cambiata
  per ultima (solo log e riquadro), meta-data `mg4.officina_comune` = 1. Qualunque app MG4 può accenderla e spegnerla.
  In officina lo Store non installa e non propone niente (niente controllo automatico, notifiche, novità, «Aggiorna
  tutto», Installa/Aggiorna). Regole in `OfficinaRegole.java`, Android in `Officina.java`, allarme `OfficinaFine.java`.
- **Tema dal launcher**: se Settings.Global `mg4_tema` vale «giorno» o «notte» decide il launcher (osservatore dal
  vivo, scelta del tema nascosta con la riga «Il tema segue MG4 Launcher», scelta salvata non cancellata); altrimenti
  scelta dello Store o uiMode. Regole in `TemaRegole.java`.
- I testi comuni (officina e tema) devono restare identici in tutte le app: stanno in `tools/i18n.py` e, per le altre
  chat, in Occorrente (`testi-comuni-officina-tema.md`).

## README
- Il README resta corto: in "Versioni" e "Changelog" c'è solo l'ultima versione. A ogni nuova versione la sezione precedente
  si sposta in cima a `CHANGELOG.md` (italiano e inglese), poi si scrive quella nuova.
- Changelog in italiano e in inglese (sezioni «Versioni» e «Changelog»).
- Solo numeri di versione, niente date.

## A ogni nuova versione dello Store
- Alzare `VERSION_CODE` e `VERSION_NAME` in `version.properties`.
- Aggiornare il changelog del README (IT + EN) e i link di scaricamento in cima e nelle istruzioni.
- Dopo l'ok di Ernesto: copiare l'APK in `releases/MG4Store-<versione>.apk` e aggiornare `releases/latest.json`
  (versione, percorso, dimensione, sha256, note). L'azione «Aggiorna store» copia l'APK in `apk/store/` e scrive la
  voce `store` di `apps.json` con dimensione e sha256: non scriverli a mano.
- Il launcher include lo Store (`tools/MG4Store.apk` nei repository del launcher): avvisare Ernesto che va rimesso
  nei launcher.
- Aggiornare la cartella `ProgettiMG4/Store/Occorrente` (HANDOFF, consegne, sorgenti senza chiavi, prompt, collaudo).
- Alla fine: controllo del codice (`javac -Xlint:all`, rilettura delle modifiche) con la tabella degli errori.
- Prove: `python3 tools/prova_aggiorna.py`, `python3 tools/prova_spdx.py`, `python3 tools/i18n.py` (controllo dei
  testi, 0 problemi), `prove/logica/esegui.sh` (regole senza Android) e, dopo `./build.sh`,
  `prove/robolectric/esegui.sh` (scrive le schermate in `screenshots/`).
- Regola comune X e ingranaggio: tasti grandi 72×72 a 40 px dai bordi (verifica.tasti); X piccola (cerchio 64) in
  schede, impostazioni e finestre sopra.

## Come compilare
```bash
./build.sh
```
- Serve Java (JDK 17 o più recente), `python3`, `zip`, `unzip`, `curl`.
- La versione viene letta da `version.properties`.
- Se mancano `tools/android.jar` o `tools/d8.jar`, `build.sh` li scarica da dl.google.com (piattaforma Android
  API 28 `platform-28_r06` e R8/D8 8.5.35 da Google Maven) e controlla l'hash SHA-256. Se d8.jar non contiene la
  libreria di firma, scarica anche `tools/apksig.jar` (apksig 8.5.2) e la usa con `SIGN_CP`. Se lo scaricamento non
  riesce, si ferma e dice quale file allegare.
- Senza `tools/app-key.txt` compila lo stesso con la chiave vuota e avvisa: quell'APK non parla con il Worker store
  e non manda i log (solo per provare la grafica, mai da pubblicare).
- Senza `tools/log-token.txt` / `tools/log-relay.txt` (o `MG4_LOG_TOKEN` / `MG4_LOG_RELAY`) compila lo stesso ma
  l'APK non invia i log.
- Passaggi: i18n → aapt2 → javac (bytecode 8) → D8 → firma v1+v2 con `keys/platform.p12`.
- L'APK esce in `build/MG4Store-<VERSION_NAME>.apk` (la cartella `build/` è esclusa da git).

## Regole del catalogo
- Nella griglia l'ultima versione di ogni app. Dalla 0.4.7 (decisione di Ernesto) la scheda ha anche «Altre versioni»:
  l'azione scrive per ogni app di ernestomicco2026-cell (tipo json o cartella, senza edizioni) l'elenco «versioni»
  con le ultime 5 di releases/ del suo repository, copiate in `apk/<id>/versioni/`. `sconsigliate` in fonti.json
  ("1.4.6" o "<2.0.0") le tiene fuori ovunque; `minima` / `obbligatoria` = aggiornamento che non si può saltare.
- «Salta questa versione»: chiave comune Settings.Global «mg4_salta_<pacchetto>» = versione saltata (testo), scritta
  solo dallo Store; vuota con «Annulla salto» o quando l'app arriva a quella versione. Tornare a una versione più
  vecchia: solo in P, APK controllato prima di disinstallare; per il launcher home MG riattivata prima.
- Niente APK di altri autori senza consenso. Radio Fix fuori.
- Avvio: lo Store non è directBootAware e non ascolta LOCKED_BOOT_COMPLETED (lo controlla `prova_spdx.py`).
- App di altri autori (0.4.5): voce con `autore` (o il proprietario del repo), `licenza`, `avviso`; per le Release
  `solo_stabili` se si vogliono solo le versioni stabili con l'impronta sha256 di GitHub. Nello Store hanno una sezione
  per autore, bordo sottile, firma ricordata alla prima installazione (APP-4 se cambia). Oggi: MG4 360 Camera App di
  jamakr4 (com.drivehub.kamera, solo SWI68 e SWI133, consenso dato a Ernesto). Si distribuisce solo l'APK delle sue
  Release, senza modificarlo. Vietato aprire, copiare o tradurre codice di MG4Dash, MG4 Link o MG4 Control.
- La build da banco con il riconoscimento dell'auto sbloccato non si pubblica mai.
- Etichette: `beta` (giallo), `alpha` (arancio, conferma prima di installare).

## Regole comuni arrivate con la 0.4.6
- Officina comune: lo Store è l'unica app che scrive Settings.Global «mg4_officina_fino» (ms UTC come testo; vuota, «0»
  o passata = spenta) con WRITE_SECURE_SETTINGS. Le app che la seguono hanno il meta-data «mg4.officina_comune» = «1».
  Durante l'officina comune niente controllo automatico né notifiche; all'avvio dell'auto una chiave scaduta torna «0».
- Icone tema: app MG4 installate con l'icona del meta-data «mg4.icona_giorno» col tema chiaro e android:icon col tema
  scuro; dal catalogo il campo «icona_giorno» (l'azione la estrae dall'APK). Icone di altri autori come sono.
- Novità: finestra sul modello Confirm.notice() del launcher, una volta per versione dopo un aggiornamento, 2-5 voci
  (`StoreActivity.newsFor`), testi in `tools/i18n.py`.

## Licenza
- Licenza: GNU GPL-3.0 o successive (file `LICENSE`, paragrafo nel README, voce Licenza in Sistema, riga SPDX in cima
  ai file di codice): non toglierli. Il codice sorgente resta pubblico.
