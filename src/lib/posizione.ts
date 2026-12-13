import { avviaGpsNativo, fermaGpsNativo, gpsNativo, leggiGpsNativo, nativo } from "./nativo";
import type { Posizione } from "./tipi";

/**
 * Posizione. Nell'app la legge il telefono (satelliti e reti insieme, anche mentre è aperto il misuratore);
 * nel browser la dà la pagina. In tutti e due i casi vale il punto più preciso degli ultimi secondi:
 * non il primo che arriva, che di solito è grossolano, né uno rimasto da un posto di prima.
 */
type Letto = { p: Posizione; quando: number };

/** Si sceglie tra i punti letti in questo intervallo: abbastanza corto da non pescare dove si era prima. */
const FINESTRA = 5000;
/** Oltre questa età un punto non vale più: meglio nessuna posizione che una sbagliata. */
const SCADENZA = 20000;

let ultima: Letto | null = null;
let ascolto: number | null = null;
let orologio: ReturnType<typeof setInterval> | null = null;
const recenti: Letto[] = [];

function daGps(c: GeolocationCoordinates): Posizione {
  return { lat: c.latitude, lon: c.longitude, precisione: c.accuracy, altitudine: c.altitude };
}

/** Il più preciso tra i punti recenti; se da qualche secondo non ne arrivano, l'ultimo; se sono tutti vecchi, niente. */
export function scegli(letti: Letto[], adesso: number): Posizione | null {
  let scelto: Letto | null = null;
  let ultimo: Letto | null = null;
  for (const l of letti) {
    const eta = adesso - l.quando;
    if (eta > SCADENZA) continue;
    if (!ultimo || l.quando > ultimo.quando) ultimo = l;
    if (eta <= FINESTRA && (!scelto || (l.p.precisione ?? Infinity) < (scelto.p.precisione ?? Infinity))) scelto = l;
  }
  return (scelto ?? ultimo)?.p ?? null;
}

/** Il punto è abbastanza buono da smettere di aspettare: preciso, oppure discreto dopo un po'. */
function basta(p: Posizione | null, passato: number) {
  const errore = p?.precisione ?? Infinity;
  return errore <= 6 || (passato >= 5000 && errore <= 12);
}

export function gpsDisponibile() {
  return nativo || "geolocation" in navigator;
}

export function avviaPosizione() {
  if (!gpsDisponibile() || ascolto !== null || orologio !== null) return;
  if (nativo) {
    avviaGpsNativo();
    const leggi = () => void gpsNativo().then((p) => (ultima = p ? { p, quando: Date.now() } : ultima));
    orologio = setInterval(leggi, 1000);
    leggi();
    return;
  }
  ascolto = navigator.geolocation.watchPosition(
    (esito) => {
      const adesso = Date.now();
      recenti.push({ p: daGps(esito.coords), quando: adesso });
      while (recenti.length > 60 || (recenti.length && adesso - recenti[0].quando > SCADENZA)) recenti.shift();
      const p = scegli(recenti, adesso);
      if (p) ultima = { p, quando: adesso };
    },
    () => undefined,
    { enableHighAccuracy: true, maximumAge: 0, timeout: 20000 },
  );
}

/** Spegnendo si dimentica tutto: la prossima volta non deve tornare fuori il punto del posto di prima. */
export function fermaPosizione() {
  if (ascolto !== null) navigator.geolocation.clearWatch(ascolto);
  ascolto = null;
  if (orologio !== null) {
    clearInterval(orologio);
    fermaGpsNativo();
  }
  orologio = null;
  ultima = null;
  recenti.length = 0;
}

export function ultimaPosizione(): Posizione | null {
  return ultima && Date.now() - ultima.quando <= SCADENZA ? ultima.p : null;
}

/**
 * Una lettura fatta apposta: aspetta che il punto diventi preciso, al massimo per il tempo dato,
 * e dà il migliore che ha visto. Serve a "Posizione attuale", a "Rileva ora" e a chi ha scattato senza un punto.
 */
export function leggiPosizione(attesa = 12000): Promise<Posizione | null> {
  if (!gpsDisponibile()) return Promise.resolve(null);
  if (nativo) return leggiGpsNativo(attesa);
  return new Promise((risolvi) => {
    const letti: Letto[] = [];
    const inizio = Date.now();
    let finito = false;
    const chiudi = () => {
      if (finito) return;
      finito = true;
      navigator.geolocation.clearWatch(id);
      clearTimeout(scadenza);
      risolvi(scegli(letti, Date.now()));
    };
    const id = navigator.geolocation.watchPosition(
      (esito) => {
        const adesso = Date.now();
        letti.push({ p: daGps(esito.coords), quando: adesso });
        if (basta(scegli(letti, adesso), adesso - inizio)) chiudi();
      },
      (errore) => {
        if (errore.code === errore.PERMISSION_DENIED) chiudi();
      },
      { enableHighAccuracy: true, maximumAge: 0, timeout: attesa },
    );
    const scadenza = setTimeout(chiudi, attesa);
  });
}
