# Censisci

L'app si chiama Censisci dal 6 dicembre 2026 (prima si chiamava Rilievo): serve a censire in strada. La cartella del progetto e l'identificativo `it.rilievo.app` restano quelli di prima, così l'APK si installa sopra il vecchio.

App per telefono (web-app installabile): si scatta una foto, si misura l'oggetto, si scelgono i flag, si controlla la posizione e si ottiene la scheda in PDF.

## Avvio

```
npm install
npm run dev
```

Da Claude: voce `rilievo` in `CLAUDE AGENT\.claude\launch.json` (porta 5210).

La fotocamera e il misuratore AR funzionano solo in **https** (o su `localhost`): per provarla su un telefono va pubblicata, per esempio su Vercel (`vercel.json` è già pronto).

## App Android (APK)

La stessa interfaccia è impacchettata come app Android con Capacitor 9: cartella `android/`. Nell'app il misuratore AR è nativo (ARCore), il PDF si salva in `Download/Censisci` e si condivide con il foglio di condivisione del telefono.

Per rifare l'APK dopo una modifica:

```
npm run apk
```

Il file esce in `Censisci.apk`, nella cartella del progetto. Servono Java 21 (cartella `.jdks/temurin-21` dell'utente) e l'Android SDK (`AppData/Local/Android/Sdk`), già installati su questo PC.

- **Firma.** La chiave sta in `android/firma/` (file `rilievo.keystore` e `firma.properties` con la password). Va conservata: senza quella chiave un nuovo APK non si installa sopra il vecchio, e disinstallare l'app cancella i progetti salvati sul telefono.
- **Versione.** Per ogni APK da distribuire si alzano `versionCode` e `versionName` in `android/app/build.gradle`.
- **Codice nativo** in `android/app/src/main/java/it/rilievo/app/`: `MisuraArActivity` (misuratore), `QuoteView` (mirino, quote e presa dei punti col dito), `Scena` (quello che si disegna in un fotogramma), `FiltroDistanza` (toglie il tremolio alla profondità), `Mira` (linea di mira di un punto dello schermo e cerchio del mirino), `Ritaglio` (parte visibile di una linea), `PulsanteTondo` e `IconaRighello` (comandi disegnati a mano), `RilievoPlugin` (permessi, misuratore, salvataggio e condivisione del PDF). Il ponte verso la pagina è `src/lib/nativo.ts`.
- **Permessi.** Fotocamera e posizione si chiedono insieme da `RilievoPlugin.chiediPermessi`, non dalla pagina: Capacitor tiene una sola richiesta alla volta e due domande contemporanee si bloccano.

## Schermate

| Percorso | File | Cosa fa |
| --- | --- | --- |
| `/` | `src/app/pagina-progetti.tsx` | Progetti a griglia o elenco, ricerca, ordine, menu (apri PDF, modifica, rinomina, duplica, elimina) |
| `/scatta` | `src/app/pagina-scatta.tsx` | Nell'app apre subito il misuratore AR; la fotocamera semplice (scatto, galleria, «Misura AR» per tornare) si apre solo se il misuratore non parte. Dalla 1.15 «Misura dopo» non c'è più. Nel browser parte dalla fotocamera |
| `/progetto/:id` | `src/app/pagina-scheda.tsx` | Foto con quote, dimensioni, dati, flag, posizione |
| `/progetto/:id/pdf` | `src/app/pagina-visore.tsx` | Visore del PDF con Scarica e Condividi |
| `/flag` | `src/app/pagina-flag.tsx` | Menu a tendina: nome, voci, una o più scelte |
| `/impostazioni` | `src/app/pagina-impostazioni.tsx` | Intestazione del PDF, cosa sa fare il dispositivo, archivio |

## Come si misura

1. **Misuratore AR**: il telefono riconosce le superfici e dà la posizione reale del punto al centro dello schermo; la misura è la distanza tra due punti. Nell'app Android è nativo (ARCore, `MisuraArActivity`); nel browser usa WebXR (`src/lib/ar.ts`), solo su Android con ARCore in Chrome. Nell'app, dalla versione 1.1: il punto poggia di preferenza su un piano riconosciuto e sulla mappa di profondità solo dove davanti c'è un oggetto; quando si preme + vale la mira di un attimo prima del tocco, in media sui fotogrammi fermi; un punto già fissato si prende col dito e si sposta, con una lente sopra il dito. Allo scatto ogni misura porta con sé i due estremi nello spazio e la superficie su cui poggiano (`Misura.ar`), e il progetto la matrice con cui il telefono guardava la scena (`Progetto.vistaAr`): così in «Misura sulla foto» un estremo si trascina e la lunghezza si ricalcola sulla stessa superficie (`src/lib/spazio.ts`). Dalla versione 1.2: il punto che ARCore restituisce viene riportato sulla linea di mira esatta (`Mira.direzione`), perché da solo cade qualche pixel più in là e mentre il telefono si muove se ne allontana; il cerchio del mirino si disegna attorno al puntino con l'orientamento addolcito nel tempo (`Mira.Liscio`); in alto a destra c'è la torcia (`Config.FlashMode.TORCH`), visibile solo se la fotocamera ha il flash, e si spegne uscendo.
   Dalla versione 1.12: ogni punto fissato ricorda il pezzetto di immagine che ha attorno e, quando il telefono si sposta, ricava da quello che vede quanto è lontano davvero (`Aggancio`, due viste come due occhi): se la distanza presa al momento del + era sbagliata, il punto scorre lungo la sua linea di mira fin sulla superficie e la misura si rifà. Mentre si trascina un punto l'immagine resta ferma (non si chiede al telefono un fotogramma nuovo finché il dito non si alza). Le linee delle misure si disegnano sempre finché il telefono sa dov'è. Dove l'orientamento della superficie non è affidabile il cerchio del mirino si disegna rivolto al telefono. La prova di `Aggancio` su una scena finta sta in `prove/aggancio` (`prova.sh`).
2. **Riferimento sulla foto** (`src/components/editor-misure.tsx`): si scrive in centimetri la lunghezza di un oggetto che si conosce, se ne segnano i due estremi sulla foto e l'app ricava il coefficiente in millimetri per pixel. Funziona su ogni telefono. Il riferimento deve stare sullo stesso piano dell'oggetto, ripreso di fronte.
3. **A mano**: si scrive il valore nella scheda.

## Dati

Tutto resta sul dispositivo, in IndexedDB (`src/lib/archivio.ts`): progetti, foto, menu dei flag, impostazioni. Non c'è un server. Il PDF si ricompone ogni volta dai dati (`src/lib/pdf.ts`).

Le uniche richieste verso l'esterno sono le tessere della mappa, che ricevono le coordinate della zona guardata. La mappa principale, nell'app e nel PDF, è la foto dall'alto di Esri con sopra le vie e i loro nomi (`World_Imagery` più `Reference/World_Transportation`); nella finestra «Aggiusta la posizione» si può passare alla stradale di OpenStreetMap.

## Limiti noti

- Il misuratore AR nativo è stato provato sul telefono nelle versioni 1.0 e 1.1.1 (dal video della 1.1.1 vengono le correzioni al mirino della 1.2). Le novità della 1.2 (punto sulla linea di mira, cerchio che non trema, torcia, misuratore aperto per primo con «Misura dopo») sono compilate e, per i conti del mirino, provate sul computer, ma sul telefono vanno ancora provate. Il ritocco delle misure sulla foto è provato nel browser con una scena finta. Il misuratore web (WebXR) non è stato provato su un telefono vero.
- Dalla 1.13 alla 1.15, nessuna provata sul telefono: avvisi sulle voci dei flag e PDF sul modello della scheda oggetto con più foto per progetto (1.13, PDF e editor dei flag provati nel browser); valore di ogni misura correggibile a mano nella scheda (1.14); nella 1.15 tasto CAL (calibrazione: si gira su sé stessi finché il telefono ha visto la stanza), forma riconosciuta la cui distanza si corregge con `Aggancio` sui quattro angoli quando il telefono si sposta, avvisi che dicono «oggetto» e non «cartello», tolto «Misura dopo», scelta nella scheda «Linee e misure sulla foto» (di norma senza) che vale anche nel PDF. La prova del contorno su quadrati finti sta in `prove/precisione`.
- La 1.12 (punti attaccati alla superficie, fermo immagine durante il ritocco) è compilata e `Aggancio` è provato su una scena finta al computer; sul telefono va ancora provata.
- Il misuratore lascia la messa a fuoco che ARCore sceglie (di solito fissa): è la più precisa per le misure, ma sotto i 40 centimetri la foto può risultare meno nitida.
- Il punto di ritorno a prima della 1.1 è in `backup/2026-12-05-prima-della-precisione/`.
- Nell'app la foto scattata dal misuratore AR ha la risoluzione dello schermo (circa 2 megapixel); lo scatto normale usa la risoluzione della fotocamera.
- Su iPhone il browser non offre la realtà aumentata: si misura con il riferimento.
- Senza rete l'app già aperta funziona, ma la mappa non si carica e l'app non si riapre (manca il service worker).
- La bussola su iPhone non viene letta.
