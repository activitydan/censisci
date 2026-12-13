import { App } from "@capacitor/app";
import { Capacitor, registerPlugin, SystemBars, SystemBarsStyle } from "@capacitor/core";
import { estremiValidi, vistaValida } from "./spazio";
import { formatoValido } from "./formato-scatto";
import type { EstremiAr, FormatoScatto, Posizione, Punto, VistaAr } from "./tipi";

/**
 * Ponte con l'app installata (Android, e iPhone con le stesse voci). Nel browser `nativo` è falso e niente di questo viene usato:
 * la stessa interfaccia gira come web-app e come app installata.
 */
/** `spazio`: gli estremi nello spazio, per poterli ritoccare sulla foto. */
type MisuraNativa = { cm: number; circa?: boolean; a?: Punto; b?: Punto; spazio?: EstremiAr };
type EsitoMisura = { annullato: boolean; formato?: unknown; foto?: string; larghezza?: number; altezza?: number; misure?: { cm: number; circa?: unknown; a?: Punto; b?: Punto; spazio?: unknown }[]; vista?: unknown; punto?: unknown; direzione?: unknown };

interface PonteRilievo {
  dispositivo(): Promise<{ marca: string; modello: string; android: string; sistema?: string; versione: string }>;
  chiediPermessi(): Promise<{ fotocamera: boolean; posizione: boolean; precisa?: boolean }>;
  avviaPosizione(): Promise<{ attivo: boolean }>;
  fermaPosizione(): Promise<void>;
  posizione(): Promise<{ punto?: unknown }>;
  leggiPosizione(o: { attesa: number }): Promise<{ punto?: unknown; negata?: boolean }>;
  arDisponibile(): Promise<{ disponibile: boolean }>;
  misuraAr(o: { formato: FormatoScatto }): Promise<EsitoMisura>;
  salvaPdf(o: { nome: string; dati: string }): Promise<{ uri: string; nome: string; cartella: string }>;
  apriPdf(o: { uri: string }): Promise<void>;
  condividiPdf(o: { nome: string; dati: string; titolo: string }): Promise<void>;
}

export const nativo = Capacitor.isNativePlatform();
const ponte = registerPlugin<PonteRilievo>("Rilievo");

function inBase64(blob: Blob): Promise<string> {
  return new Promise((risolvi, rifiuta) => {
    const lettore = new FileReader();
    lettore.onload = () => risolvi(String(lettore.result).split(",")[1] ?? "");
    lettore.onerror = () => rifiuta(lettore.error);
    lettore.readAsDataURL(blob);
  });
}

export async function dispositivoNativo() {
  const d = await ponte.dispositivo();
  const marca = d.marca ? d.marca.charAt(0).toUpperCase() + d.marca.slice(1) : "";
  const modello = d.modello.toLowerCase().startsWith(d.marca.toLowerCase()) ? d.modello : `${marca} ${d.modello}`.trim();
  return { dispositivo: `${modello} · ${d.sistema ?? "Android"} ${d.android}`, browser: `App Censisci ${d.versione}`.trim() };
}

/** Chiede insieme fotocamera e posizione, una volta sola, e dice quali sono concesse. */
export async function permessiNativi(): Promise<{ fotocamera: boolean; posizione: boolean; precisa?: boolean }> {
  try {
    return await ponte.chiediPermessi();
  } catch {
    return { fotocamera: false, posizione: false };
  }
}

/** Quello che arriva dal telefono si controlla prima di usarlo: un punto senza coordinate vere non è un punto. */
function puntoValido(x: unknown): Posizione | null {
  if (!x || typeof x !== "object") return null;
  const p = x as Record<string, unknown>;
  const { lat, lon, precisione, altitudine } = p;
  if (typeof lat !== "number" || typeof lon !== "number" || !Number.isFinite(lat) || !Number.isFinite(lon)) return null;
  return {
    lat,
    lon,
    precisione: typeof precisione === "number" && Number.isFinite(precisione) ? precisione : undefined,
    altitudine: typeof altitudine === "number" && Number.isFinite(altitudine) ? altitudine : null,
  };
}

/**
 * Nell'app la posizione la legge il telefono, non la pagina: così continua anche mentre è aperto il misuratore
 * e si può scegliere il punto più preciso degli ultimi secondi.
 */
export function avviaGpsNativo() {
  void ponte.avviaPosizione().catch(() => undefined);
}

export function fermaGpsNativo() {
  void ponte.fermaPosizione().catch(() => undefined);
}

export async function gpsNativo(): Promise<Posizione | null> {
  try {
    return puntoValido((await ponte.posizione()).punto);
  } catch {
    return null;
  }
}

/** Una lettura fatta apposta: aspetta che il punto diventi preciso, al massimo per il tempo dato. */
export async function leggiGpsNativo(attesa: number): Promise<Posizione | null> {
  try {
    return puntoValido((await ponte.leggiPosizione({ attesa })).punto);
  } catch {
    return null;
  }
}

export async function arNativoDisponibile() {
  try {
    return (await ponte.arDisponibile()).disponibile;
  } catch {
    return false;
  }
}

/**
 * Apre il misuratore del telefono. Nullo se l'utente esce senza scattare. Lancia un errore con il motivo se non parte.
 * Il misuratore parte dal formato dato; se lì dentro viene cambiato, `suFormato` lo riceve comunque si esca.
 */
export async function misuraArNativa(
  formato: FormatoScatto,
  suFormato: (scelto: FormatoScatto) => void,
): Promise<{ foto: Blob; larghezza: number; altezza: number; misure: MisuraNativa[]; vista?: VistaAr; posizione?: Posizione; direzione?: number } | null> {
  const esito = await ponte.misuraAr({ formato });
  const scelto = formatoValido(esito.formato);
  if (scelto && scelto !== formato) suFormato(scelto);
  if (esito.annullato || !esito.foto) return null;
  const foto = await (await fetch(`data:image/jpeg;base64,${esito.foto}`)).blob();
  // I dati nello spazio si controllano qui: se mancano o sono rovinati la misura resta, solo non si potrà spostare
  const misure = (esito.misure ?? []).map((m) => ({ cm: m.cm, circa: m.circa === true ? true : undefined, a: m.a, b: m.b, spazio: estremiValidi(m.spazio) }));
  // La posizione è quella letta dal telefono mentre si misurava, non quella che la pagina aveva prima di aprire il misuratore
  // Anche la direzione è quella dello scatto: la legge il misuratore, perché la bussola della pagina intanto è ferma
  const direzione = typeof esito.direzione === "number" && Number.isFinite(esito.direzione) ? ((Math.round(esito.direzione) % 360) + 360) % 360 : undefined;
  return { foto, larghezza: esito.larghezza ?? 0, altezza: esito.altezza ?? 0, misure, vista: vistaValida(esito.vista), posizione: puntoValido(esito.punto) ?? undefined, direzione };
}

/** Salva il PDF in Download/Censisci e dice con che nome. */
export async function salvaPdfNativo(pdf: Blob, nome: string) {
  return ponte.salvaPdf({ nome, dati: await inBase64(pdf) });
}

export function apriPdfNativo(uri: string) {
  return ponte.apriPdf({ uri });
}

export async function condividiPdfNativo(pdf: Blob, nome: string, titolo: string) {
  await ponte.condividiPdf({ nome, dati: await inBase64(pdf), titolo });
}

/** Sulla fotocamera, che è scura, le icone delle barre del telefono diventano chiare. */
export function barreScure(scure: boolean) {
  if (nativo) void SystemBars.setStyle({ style: scure ? SystemBarsStyle.Dark : SystemBarsStyle.Light }).catch(() => undefined);
}

/**
 * Tasto Indietro del telefono: chiude la finestra aperta, altrimenti torna alla pagina di prima;
 * dall'elenco dei progetti mette l'app in secondo piano.
 */
export function ascoltaTastoIndietro() {
  if (!nativo) return;
  void App.addListener("backButton", ({ canGoBack }) => {
    const finestre = document.querySelectorAll<HTMLDialogElement>("dialog[open]");
    const ultima = finestre[finestre.length - 1];
    if (ultima) {
      // Stesso evento del tasto Esc: ogni finestra sa già come chiudersi
      ultima.dispatchEvent(new Event("cancel", { cancelable: true }));
      return;
    }
    if (window.location.pathname !== "/" && canGoBack) window.history.back();
    else if (window.location.pathname !== "/") window.location.replace("/");
    else void App.minimizeApp();
  });
}
