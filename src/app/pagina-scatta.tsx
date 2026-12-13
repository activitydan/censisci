import { Camera, Check, Flashlight, Grid3x3, Image as IconaImmagine, LoaderCircle, Plus, Ratio, Ruler, Sun, Undo2, X } from "lucide-react";
import { Fragment, useCallback, useEffect, useRef, useState, type PointerEvent as EventoDito } from "react";
import { useNavigate, useSearchParams } from "react-router-dom";
import { nomeLibero } from "@/components/editor-misure";
import { Avviso, Bottone } from "@/components/ui";
import { arDisponibile, MisuratoreAR, type MisuraAR, type StatoAR } from "@/lib/ar";
import { avviaBussola, descriviDispositivo, fermaBussola, ultimaDirezione } from "@/lib/dispositivo";
import { leggiExif } from "@/lib/exif";
import { barreScure, misuraArNativa, nativo, permessiNativi } from "@/lib/nativo";
import { distanzaMetri, scriviMisura } from "@/lib/formato";
import { FORMATI, riquadro } from "@/lib/formato-scatto";
import { normalizza, telaInBlob } from "@/lib/immagine";
import { avviaPosizione, fermaPosizione, gpsDisponibile, leggiPosizione, ultimaPosizione } from "@/lib/posizione";
import { useArchivio } from "@/lib/store";
import type { Metadati, Misura, OrigineFoto, Posizione, VistaAr } from "@/lib/tipi";
import { cn, nuovoId } from "@/lib/utils";

type Fase = "avvio" | "pronta" | "negata" | "salvataggio";

/** Immagine trasparente di un punto: toglie al video il simbolo di attesa che Android mostra prima del primo fotogramma. */
const VUOTO = "data:image/gif;base64,R0lGODlhAQABAAAAACH5BAEKAAEALAAAAAABAAEAAAICTAEAOw==";

const STATO_AR_INIZIALE: StatoAR = { superficie: false, puntoAperto: false, segmenti: 0, agganciato: false };

/** Che cosa si chiede alla fotocamera. Si ripete a ogni regolazione: il browser sostituisce le richieste di prima, non le somma. */
const RIPRESA: MediaTrackConstraints = { facingMode: { ideal: "environment" }, width: { ideal: 4096 }, height: { ideal: 2304 } };

type Intervallo = { min: number; max: number; step?: number };

/** Le regolazioni che la fotocamera accetta oltre a quelle di base. Il browser le dà sul telefono, e non tutte su ogni telefono. */
type Regolazione = { zoom?: number; torch?: boolean; exposureCompensation?: number; focusMode?: string; pointsOfInterest?: { x: number; y: number }[] };

/** Quello che la fotocamera in uso sa fare: un comando compare solo se lei lo permette davvero. */
type Capacita = {
  /** Lo zoom della fotocamera stessa. Dove manca si ingrandisce l'immagine, e la foto viene più piccola. */
  zoom?: Intervallo;
  torcia: boolean;
  esposizione?: Intervallo;
  /** Si può chiedere di rimettere a fuoco. */
  fuoco: boolean;
  /** Si può dire su che punto dell'immagine mettere a fuoco. */
  punto: boolean;
  /** Dopo, la messa a fuoco può tornare a seguire da sola. */
  continuo: boolean;
};

const SENZA_CAPACITA: Capacita = { torcia: false, fuoco: false, punto: false, continuo: false };

/** Oltre, lo zoom della fotocamera ingrandisce solo i punti. */
const ZOOM_MASSIMO = 8;
/** Ingrandendo l'immagine la foto si rimpicciolisce: oltre le quattro volte ne resta troppo poca. */
const ZOOM_INGRANDITO = 4;

function intervallo(x: unknown): Intervallo | undefined {
  const i = x as Partial<Intervallo> | null | undefined;
  if (!i || typeof i.min !== "number" || typeof i.max !== "number" || !(i.max > i.min)) return undefined;
  return { min: i.min, max: i.max, step: typeof i.step === "number" && i.step > 0 ? i.step : undefined };
}

function leggiCapacita(t: MediaStreamTrack): Capacita {
  try {
    const c = (t.getCapabilities?.() ?? {}) as Record<string, unknown>;
    const modi = Array.isArray(c.focusMode) ? (c.focusMode as unknown[]) : [];
    return {
      zoom: intervallo(c.zoom),
      torcia: c.torch === true || (Array.isArray(c.torch) && c.torch.includes(true)),
      esposizione: intervallo(c.exposureCompensation),
      fuoco: modi.includes("single-shot"),
      punto: (navigator.mediaDevices.getSupportedConstraints() as Record<string, unknown>).pointsOfInterest === true,
      continuo: modi.includes("continuous"),
    };
  } catch {
    return SENZA_CAPACITA;
  }
}

/** Come sta adesso la fotocamera: grandezza dell'immagine, zoom, torcia. */
function impostate(t: MediaStreamTrack): Record<string, unknown> {
  try {
    return (t.getSettings?.() ?? {}) as Record<string, unknown>;
  } catch {
    return {};
  }
}

function scriviZoom(z: number) {
  return `${String(Math.round(z * 10) / 10).replace(".", ",")}×`;
}

function scriviLuce(v: number) {
  const tondo = Math.round(v * 10) / 10;
  return `${tondo > 0 ? "+" : tondo < 0 ? "−" : ""}${Math.abs(tondo).toFixed(1).replace(".", ",")}`;
}

/**
 * Dopo lo scatto il telefono continua a leggere la posizione per qualche secondo.
 * Se un punto non c'era, si aggiunge appena ne arriva uno preciso. Se c'era ma era grossolano,
 * un punto nettamente più preciso prende il suo posto, purché cada dentro il margine d'errore del primo:
 * vuol dire che si è ancora lì. Chi intanto ha corretto il punto a mano non viene toccato.
 */
function affinaPosizione(id: string, salvata: Posizione | undefined) {
  const errore = salvata ? (salvata.precisione ?? Infinity) : Infinity;
  if (salvata && errore <= 6) return;
  void leggiPosizione(salvata ? 12000 : 20000).then((p) => {
    if (!p) return;
    const stato = useArchivio.getState();
    const attuale = stato.progetti.find((x) => x.id === id);
    if (!attuale) return;
    const ora = attuale.meta.posizione;
    if (salvata) {
      if (!ora || ora.lat !== salvata.lat || ora.lon !== salvata.lon) return;
      if ((p.precisione ?? Infinity) > errore * 0.7) return;
      if (Number.isFinite(errore) && distanzaMetri(salvata, p) > Math.max(errore, 10)) return;
    } else if (ora) return;
    void stato.aggiornaProgetto(id, { meta: { ...attuale.meta, posizione: p, posizioneOriginale: p } });
  });
}

/** Dà un nome alle misure prese in AR: larghezza, altezza, profondità, poi a numero. */
function misureDaAr(prese: MisuraAR[]): Misura[] {
  const esito: Misura[] = [];
  for (const m of prese) {
    // Gli estremi nello spazio servono solo se la misura è disegnata sulla foto
    const ar = m.spazio && m.a && m.b ? { ar: m.spazio } : {};
    esito.push({ id: nuovoId(), nome: nomeLibero(esito), cm: Math.round(m.cm * 10) / 10, ...(m.circa ? { circa: true } : {}), a: m.a, b: m.b, origine: "ar", ...ar });
  }
  return esito;
}

export function PaginaScatta() {
  const naviga = useNavigate();
  const creaProgetto = useArchivio((s) => s.creaProgetto);
  const aggiungiFoto = useArchivio((s) => s.aggiungiFoto);
  // Aperta da una scheda con «Aggiungi foto»: lo scatto non fa un progetto nuovo, si aggiunge a quello
  const [parametri] = useSearchParams();
  const aggiungiA = parametri.get("progetto");
  // Il formato della foto vale per il misuratore e per questa fotocamera, e resta quello scelto l'ultima volta
  const formato = useArchivio((s) => s.impostazioni.formato);
  const salvaImpostazioni = useArchivio((s) => s.salvaImpostazioni);

  const video = useRef<HTMLVideoElement>(null);
  const flusso = useRef<MediaStream | null>(null);
  const radiceAr = useRef<HTMLDivElement>(null);
  const telaAr = useRef<HTMLCanvasElement>(null);
  const misuratore = useRef<MisuratoreAR | null>(null);
  const inUscita = useRef(false);

  const [fase, setFase] = useState<Fase>("avvio");
  const [arPronto, setArPronto] = useState(false);
  // Nell'app installata si apre subito il misuratore: finché è lui in primo piano la pagina mostra solo l'attesa
  const [soloAr, setSoloAr] = useState(nativo);
  const [apriSubito, setApriSubito] = useState(false);
  const [inAr, setInAr] = useState(false);
  const [statoAr, setStatoAr] = useState<StatoAR>(STATO_AR_INIZIALE);
  const [inSospeso, setInSospeso] = useState<MisuraAR[]>([]);
  const [gps, setGps] = useState<Posizione | null>(ultimaPosizione());
  const [errore, setErrore] = useState("");
  const [gpsNegato, setGpsNegato] = useState(false);
  // Al telefono è stata concessa solo la posizione approssimata: il punto può cadere a chilometri
  const [gpsVago, setGpsVago] = useState(false);
  const [menuFormato, setMenuFormato] = useState(false);
  /** Quanto è grande l'immagine che arriva dalla fotocamera: serve a disegnare che cosa entra nella foto. */
  const [quadro, setQuadro] = useState<{ l: number; a: number } | null>(null);

  // La fotocamera completa: zoom, torcia, luminosità, griglia, messa a fuoco
  const traccia = useRef<MediaStreamTrack | null>(null);
  /** Le regolazioni già date: vanno ripetute tutte ogni volta, o il browser può riportare al valore di base quelle non nominate. */
  const regolata = useRef<Regolazione>({});
  const inCoda = useRef<Regolazione | null>(null);
  const occupata = useRef(false);
  /** In che forma il browser accetta le regolazioni: insieme alla grandezza dell'immagine, o da sole. */
  const forma = useRef<"insieme" | "sole" | null>(null);
  /** Lo zoom della fotocamera, finché risponde, e il valore da cui è partito. */
  const zoomVero = useRef(false);
  const zoomIniziale = useRef(1);
  const dita = useRef(new Map<number, { x: number; y: number }>());
  const pizzico = useRef<{ lungo: number; zoom: number } | null>(null);
  const tocco = useRef<{ x: number; y: number; quando: number } | null>(null);
  const orologi = useRef<{ capacita?: ReturnType<typeof setTimeout>; fuoco?: ReturnType<typeof setTimeout>; segno?: ReturnType<typeof setTimeout> }>({});
  const [capacita, setCapacita] = useState<Capacita>(SENZA_CAPACITA);
  /** Vero quando si sa che cosa la fotocamera permette: prima, lo zoom non si mostra. */
  const [comandi, setComandi] = useState(false);
  const [zoom, setZoom] = useState(1);
  /** Lo zoom si fa ingrandendo l'immagine, perché la fotocamera non ne ha uno suo o non risponde. */
  const [zoomIngrandito, setZoomIngrandito] = useState(false);
  const [torcia, setTorcia] = useState(false);
  const [esposizione, setEsposizione] = useState(0);
  const [regolaLuce, setRegolaLuce] = useState(false);
  const [griglia, setGriglia] = useState(false);
  const [segnoFuoco, setSegnoFuoco] = useState(false);

  const fermaCamera = useCallback(() => {
    clearTimeout(orologi.current.capacita);
    clearTimeout(orologi.current.fuoco);
    traccia.current = null;
    inCoda.current = null;
    flusso.current?.getTracks().forEach((t) => t.stop());
    flusso.current = null;
  }, []);

  /** Manda alla fotocamera le regolazioni, tutte insieme. Vero se le ha accettate. */
  const manda = useCallback(async (t: MediaStreamTrack, tutte: Regolazione) => {
    const sole = { advanced: [tutte] } as unknown as MediaTrackConstraints;
    if (forma.current !== "sole") {
      try {
        await t.applyConstraints({ ...RIPRESA, ...sole });
        forma.current = "insieme";
        return true;
      } catch {
        // I browser meno recenti non vogliono le regolazioni della fotocamera insieme alla grandezza dell'immagine:
        // lì si mandano da sole, e la grandezza non la toccano
        if (forma.current === "insieme") return false;
      }
    }
    try {
      await t.applyConstraints(sole);
      forma.current = "sole";
      return true;
    } catch {
      return false;
    }
  }, []);

  /**
   * Chiede una regolazione alla fotocamera. Mentre lei ne sta applicando una le successive si fondono e partono dopo:
   * il gesto dello zoom ne chiede decine al secondo.
   */
  const regola = useCallback(
    (r: Regolazione) => {
      inCoda.current = { ...inCoda.current, ...r };
      if (occupata.current) return;
      occupata.current = true;
      void (async () => {
        try {
          for (let prossima = inCoda.current; prossima; prossima = inCoda.current) {
            inCoda.current = null;
            const t = traccia.current;
            if (!t || t.readyState !== "live") return;
            // La messa a fuoco si chiede per una volta; zoom, torcia e luminosità restano
            const { focusMode, pointsOfInterest, ...restano } = prossima;
            // Uno zoom chiesto mentre si scopriva che la fotocamera non risponde non le va più mandato
            if (!zoomVero.current) delete restano.zoom;
            regolata.current = { ...regolata.current, ...restano };
            const larga = impostate(t).width;
            let presa = await manda(t, { ...regolata.current, ...(pointsOfInterest ? { pointsOfInterest } : {}), ...(focusMode ? { focusMode } : {}) });
            if (!presa && (focusMode || pointsOfInterest)) presa = await manda(t, regolata.current);
            if (traccia.current !== t) return;
            const ora = impostate(t);
            if (typeof larga === "number" && typeof ora.width === "number" && ora.width < larga) {
              // La regolazione ha rimpicciolito l'immagine: su questo telefono non si può fare. Si torna com'era, e i comandi
              // della fotocamera spariscono; lo zoom resta, fatto ingrandendo l'immagine
              regolata.current = {};
              inCoda.current = null;
              zoomVero.current = false;
              await t.applyConstraints(RIPRESA).catch(() => undefined);
              if (traccia.current !== t) return;
              setCapacita(SENZA_CAPACITA);
              setTorcia(false);
              setEsposizione(0);
              setRegolaLuce(false);
              setZoomIngrandito(true);
              setZoom(1);
              pizzico.current = null;
              return;
            }
            // Il tasto della torcia dice come sta davvero la torcia
            if (regolata.current.torch !== undefined) setTorcia(presa && (typeof ora.torch === "boolean" ? ora.torch : regolata.current.torch));
            const chiesto = regolata.current.zoom;
            if (zoomVero.current && chiesto !== undefined && !(presa && typeof ora.zoom === "number" && Math.abs(ora.zoom - chiesto) <= 0.15)) {
              // Lo zoom della fotocamera non risponde: lo si riporta dov'era e da qui in poi si ingrandisce l'immagine
              zoomVero.current = false;
              regolata.current.zoom = zoomIniziale.current;
              await manda(t, regolata.current);
              if (traccia.current !== t) return;
              setZoomIngrandito(true);
              // Quello che si era chiesto si dà subito ingrandendo l'immagine, fin dove si può
              setZoom(Math.min(ZOOM_INGRANDITO, Math.max(1, Math.round(chiesto * 100) / 100)));
            }
          }
        } finally {
          occupata.current = false;
        }
      })();
    },
    [manda],
  );

  /** Legge che cosa sa fare la fotocamera appena accesa. Sul telefono zoom e torcia compaiono un attimo dopo la prima immagine: si rilegge. */
  const preparaComandi = useCallback((t: MediaStreamTrack, giro = 0) => {
    if (traccia.current !== t || t.readyState !== "live") return;
    const c = leggiCapacita(t);
    if (!c.zoom && !c.torcia && !c.esposizione && !c.fuoco && giro < 4) {
      orologi.current.capacita = setTimeout(() => preparaComandi(t, giro + 1), 400);
      return;
    }
    const ora = impostate(t);
    // Lo zoom della fotocamera si usa solo se lei dice a quanto sta: è così che poi si controlla che risponda
    const z = c.zoom && typeof ora.zoom === "number" && ora.zoom >= c.zoom.min && ora.zoom <= c.zoom.max ? ora.zoom : undefined;
    if (z === undefined) c.zoom = undefined;
    zoomVero.current = z !== undefined;
    zoomIniziale.current = z ?? 1;
    setCapacita(c);
    setZoom(z ?? 1);
    setZoomIngrandito(z === undefined);
    setEsposizione(c.esposizione && typeof ora.exposureCompensation === "number" ? ora.exposureCompensation : 0);
    setComandi(true);
  }, []);

  const avviaCamera = useCallback(async (tentativi = 1): Promise<void> => {
    if (inUscita.current) return;
    if (!navigator.mediaDevices?.getUserMedia) return setFase("negata");
    try {
      const s = await navigator.mediaDevices.getUserMedia({ audio: false, video: RIPRESA });
      if (inUscita.current) return s.getTracks().forEach((t) => t.stop());
      fermaCamera();
      flusso.current = s;
      // Una fotocamera appena accesa parte senza regolazioni
      const t = s.getVideoTracks()[0] ?? null;
      traccia.current = t;
      regolata.current = {};
      forma.current = null;
      zoomVero.current = false;
      setComandi(false);
      setCapacita(SENZA_CAPACITA);
      setZoom(1);
      setZoomIngrandito(false);
      setTorcia(false);
      setEsposizione(0);
      setRegolaLuce(false);
      setSegnoFuoco(false);
      if (video.current) {
        video.current.srcObject = s;
        await video.current.play().catch(() => undefined);
      }
      setFase("pronta");
      if (t) preparaComandi(t);
    } catch {
      // Appena chiuso il misuratore la fotocamera può essere ancora occupata: si riprova poco dopo
      if (tentativi > 1) {
        await new Promise((r) => setTimeout(r, 500));
        return avviaCamera(tentativi - 1);
      }
      setFase("negata");
    }
  }, [fermaCamera, preparaComandi]);

  useEffect(() => {
    inUscita.current = false;
    barreScure(true);
    if (nativo) {
      // Nell'app i permessi si chiedono insieme, prima di accendere fotocamera e GPS
      void permessiNativi().then(async (p) => {
        if (inUscita.current) return;
        setGpsNegato(!p.posizione);
        setGpsVago(p.posizione && p.precisa === false);
        const ar = p.fotocamera && (await arDisponibile());
        if (inUscita.current) return;
        setArPronto(ar);
        if (ar) {
          // Il misuratore usa la fotocamera per conto suo: quella della pagina non si accende nemmeno
          if (p.posizione) avviaPosizione();
          setApriSubito(true);
          return;
        }
        setSoloAr(false);
        if (p.fotocamera) await avviaCamera();
        else setFase("negata");
        // Il GPS parte dopo la fotocamera: due richieste insieme al telefono si bloccano a vicenda
        if (p.posizione && !inUscita.current) avviaPosizione();
      });
    } else {
      void avviaCamera();
      avviaPosizione();
      void arDisponibile().then(setArPronto);
    }
    avviaBussola();
    const orologio = setInterval(() => setGps(ultimaPosizione()), 1000);
    return () => {
      inUscita.current = true;
      barreScure(false);
      clearInterval(orologio);
      clearTimeout(orologi.current.segno);
      misuratore.current?.termina();
      misuratore.current = null;
      fermaCamera();
      fermaPosizione();
      fermaBussola();
    };
  }, [avviaCamera, fermaCamera]);

  /**
   * Crea il progetto e apre la scheda. `dove` è la posizione letta dal misuratore mentre si misurava;
   * se un punto non c'è ancora, si aggiunge appena il telefono ne dà uno preciso.
   */
  const salva = async (foto: Blob, larghezza: number, altezza: number, origine: OrigineFoto, misure: Misura[], extra: Partial<Metadati> = {}, vistaAr?: VistaAr, dove?: Posizione) => {
    setFase("salvataggio");
    try {
      const { dispositivo, browser } = await descriviDispositivo();
      const posizione = origine === "galleria" ? undefined : (dove ?? ultimaPosizione() ?? undefined);
      const meta: Metadati = {
        scattata: new Date().toISOString(),
        origineFoto: origine,
        larghezza,
        altezza,
        peso: foto.size,
        dispositivo,
        browser,
        fotocamera: origine === "galleria" ? undefined : flusso.current?.getVideoTracks()[0]?.label || undefined,
        direzione: origine === "galleria" ? undefined : ultimaDirezione(),
        posizione,
        posizioneOriginale: posizione,
        ...extra,
      };
      if (aggiungiA) {
        const aggiunta = await aggiungiFoto(aggiungiA, { foto, meta, misure, vistaAr });
        if (!aggiunta) throw new Error("progetto");
        inUscita.current = true;
        naviga(`/progetto/${aggiungiA}`, { replace: true, state: { apriMisure: misure.length === 0, foto: aggiunta.id } });
        return;
      }
      const progetto = await creaProgetto({ foto, meta, misure, vistaAr });
      if (origine !== "galleria" && gpsDisponibile() && !gpsNegato) affinaPosizione(progetto.id, meta.posizione);
      inUscita.current = true;
      naviga(`/progetto/${progetto.id}`, { replace: true, state: { apriMisure: misure.length === 0 } });
    } catch {
      setErrore("La foto non è stata salvata. Lo spazio sul telefono potrebbe essere finito.");
      inUscita.current = false;
      setSoloAr(false);
      setFase("avvio");
      void avviaCamera();
    }
  };

  // Lo zoom: quello della fotocamera dove c'è e risponde, altrimenti l'immagine ingrandita
  const zoomCamera = !zoomIngrandito ? capacita.zoom : undefined;
  const zoomMin = zoomCamera ? zoomCamera.min : 1;
  const zoomMax = zoomCamera ? Math.min(zoomCamera.max, ZOOM_MASSIMO) : ZOOM_INGRANDITO;
  const zoomBase = Math.min(Math.max(1, zoomMin), zoomMax);
  const conZoom = comandi && zoomMax > zoomBase + 0.05;
  /** Di quanto è ingrandita l'immagine sullo schermo: uno quando lo zoom lo fa la fotocamera. */
  const ingrandimento = zoomIngrandito ? zoom : 1;

  const impostaZoom = (voluto: number) => {
    if (!conZoom || !Number.isFinite(voluto)) return;
    let z = Math.min(zoomMax, Math.max(zoomMin, voluto));
    // La fotocamera accetta solo certi valori: si prende il più vicino
    if (zoomCamera?.step) z = Math.min(zoomMax, Math.max(zoomMin, zoomCamera.min + Math.round((z - zoomCamera.min) / zoomCamera.step) * zoomCamera.step));
    z = Math.round(z * 100) / 100;
    if (z === zoom) return;
    setZoom(z);
    if (zoomCamera) regola({ zoom: z });
  };

  /** Il tasto dello zoom passa da 1× a 2× a 4×, come nel misuratore; con due dita si sceglie quello che si vuole. */
  const giraZoom = () => {
    let prossimo = zoom < zoomBase - 0.05 ? zoomBase : zoom < 1.9 ? 2 : zoom < 3.9 ? 4 : zoomBase;
    if (prossimo > zoomMax) prossimo = zoom < zoomMax - 0.05 ? zoomMax : zoomBase;
    impostaZoom(prossimo);
  };

  /**
   * Un tocco sull'immagine fa rimettere a fuoco, al centro dell'inquadratura, dove sta il cerchio.
   * Poco dopo la fotocamera torna a seguire il fuoco da sola, così non resta ferma su una distanza sbagliata.
   */
  const rimettiAFuoco = () => {
    if (!capacita.fuoco) return;
    regola({ focusMode: "single-shot", ...(capacita.punto ? { pointsOfInterest: [{ x: 0.5, y: 0.5 }] } : {}) });
    setSegnoFuoco(true);
    clearTimeout(orologi.current.segno);
    orologi.current.segno = setTimeout(() => setSegnoFuoco(false), 1200);
    clearTimeout(orologi.current.fuoco);
    if (capacita.continuo) orologi.current.fuoco = setTimeout(() => regola({ focusMode: "continuous" }), 1500);
  };

  const traLeDita = () => {
    const [a, b] = [...dita.current.values()];
    return a && b ? Math.hypot(a.x - b.x, a.y - b.y) : 0;
  };

  const ditoGiu = (e: EventoDito<HTMLDivElement>) => {
    // Un primo dito dopo un gesto interrotto riparte da capo
    if (e.isPrimary) dita.current.clear();
    try {
      e.currentTarget.setPointerCapture(e.pointerId);
    } catch {
      // Il dito non si può seguire fuori dall'immagine: il gesto vale lo stesso finché ci resta sopra
    }
    dita.current.set(e.pointerId, { x: e.clientX, y: e.clientY });
    if (dita.current.size === 1) {
      tocco.current = { x: e.clientX, y: e.clientY, quando: e.timeStamp };
      pizzico.current = null;
    } else {
      tocco.current = null;
      pizzico.current = dita.current.size === 2 && conZoom ? { lungo: traLeDita(), zoom } : null;
    }
  };

  const ditoMosso = (e: EventoDito<HTMLDivElement>) => {
    const d = dita.current.get(e.pointerId);
    if (!d) return;
    d.x = e.clientX;
    d.y = e.clientY;
    const t = tocco.current;
    if (t && Math.hypot(d.x - t.x, d.y - t.y) > 12) tocco.current = null;
    const p = pizzico.current;
    if (p && p.lungo > 24 && dita.current.size === 2) impostaZoom(p.zoom * (traLeDita() / p.lungo));
  };

  const ditoSu = (e: EventoDito<HTMLDivElement>) => {
    dita.current.delete(e.pointerId);
    pizzico.current = null;
    const t = tocco.current;
    tocco.current = null;
    if (t && e.type === "pointerup" && e.timeStamp - t.quando < 500) rimettiAFuoco();
  };

  const scatta = async () => {
    const v = video.current;
    if (!v || !v.videoWidth) return;
    // Con l'immagine ingrandita conta solo la parte al centro, quella che si vede.
    // Di quella si tiene il riquadro del formato scelto, che sta al centro anche lui
    const larga = Math.max(1, Math.round(v.videoWidth / ingrandimento));
    const alta = Math.max(1, Math.round(v.videoHeight / ingrandimento));
    const r = riquadro(formato, larga, alta);
    const x = Math.floor((v.videoWidth - larga) / 2) + r.x;
    const y = Math.floor((v.videoHeight - alta) / 2) + r.y;
    const tela = document.createElement("canvas");
    tela.width = r.l;
    tela.height = r.a;
    tela.getContext("2d")!.drawImage(v, x, y, r.l, r.a, 0, 0, r.l, r.a);
    navigator.vibrate?.(15);
    const foto = await telaInBlob(tela, 0.92);
    await salva(foto, tela.width, tela.height, "fotocamera", misureDaAr(inSospeso));
  };

  const daFile = async (file: File | undefined, origine: OrigineFoto) => {
    if (!file) return;
    setFase("salvataggio");
    try {
      const exif = await leggiExif(file);
      const { blob, larghezza, altezza } = await normalizza(file);
      const extra: Partial<Metadati> = { exif: Object.keys(exif.voci).length ? exif.voci : undefined };
      if (exif.data) extra.scattata = exif.data;
      else if (origine === "galleria" && file.lastModified) extra.scattata = new Date(file.lastModified).toISOString();
      if (exif.posizione) {
        extra.posizione = exif.posizione;
        extra.posizioneOriginale = exif.posizione;
      }
      if (exif.direzione !== undefined) extra.direzione = Math.round(exif.direzione);
      if (origine === "galleria") extra.fotocamera = undefined;
      await salva(blob, larghezza, altezza, origine, misureDaAr(inSospeso), extra);
    } catch {
      setErrore("Il file scelto non è un'immagine leggibile.");
      setFase(flusso.current ? "pronta" : "negata");
    }
  };

  const chiudi = () => naviga(aggiungiA ? `/progetto/${aggiungiA}` : "/", { replace: true });

  /**
   * Nell'app installata il misuratore è una schermata del telefono: restituisce la foto già con le misure.
   * È la prima cosa che si apre; la fotocamera di questa pagina resta solo come ripiego se il misuratore non parte.
   */
  const apriArNativo = async (cameraAccesa: boolean) => {
    setErrore("");
    setSoloAr(true);
    setFase("avvio");
    if (cameraAccesa) {
      fermaCamera();
      // Un attimo perché la pagina lasci davvero la fotocamera al misuratore
      await new Promise((r) => setTimeout(r, 200));
    }
    try {
      const esito = await misuraArNativa(useArchivio.getState().impostazioni.formato, (scelto) => void salvaImpostazioni({ formato: scelto }));
      if (inUscita.current) return;
      // Uscito dal misuratore senza scattare: si torna ai progetti
      if (!esito) return chiudi();
      // La direzione vale solo se l'ha letta il misuratore: quella della pagina è di prima che si aprisse
      await salva(esito.foto, esito.larghezza, esito.altezza, "ar", misureDaAr(esito.misure), { direzione: esito.direzione }, esito.vista, esito.posizione);
    } catch (e) {
      setErrore(e instanceof Error && e.message ? e.message : "Il misuratore AR non si è avviato. Puoi misurare sulla foto dopo lo scatto.");
      setSoloAr(false);
      void avviaCamera(4);
    }
  };

  // Il misuratore si apre da qui, e non dal primo avvio, perché usi i dati aggiornati della pagina
  useEffect(() => {
    if (!apriSubito) return;
    setApriSubito(false);
    void apriArNativo(false);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [apriSubito]);

  /** Va chiamata dentro il tocco: prima si libera la fotocamera, poi si apre la realtà aumentata. */
  const apriAr = () => {
    if (nativo) return void apriArNativo(true);
    if (!radiceAr.current || !telaAr.current) return;
    setErrore("");
    fermaCamera();
    MisuratoreAR.avvia(radiceAr.current, telaAr.current, setStatoAr, () => {
      misuratore.current = null;
      setInAr(false);
      setStatoAr(STATO_AR_INIZIALE);
      void avviaCamera();
    }).then(
      (m) => {
        misuratore.current = m;
        setInAr(true);
      },
      () => {
        setErrore("Il misuratore AR non si è avviato. Puoi misurare sulla foto dopo lo scatto.");
        void avviaCamera();
      },
    );
  };

  const scattaAr = async () => {
    const m = misuratore.current;
    if (!m) return;
    const esito = await m.scatta();
    if (esito.foto) {
      inUscita.current = true;
      m.termina();
      await salva(esito.foto, esito.larghezza, esito.altezza, "ar", misureDaAr(esito.misure));
    } else {
      // Il telefono non concede l'immagine dentro la realtà aumentata: le misure restano e la foto si scatta subito dopo
      setInSospeso(esito.misure);
      m.termina();
    }
  };

  // Il menu del formato si chiude anche con Esc
  useEffect(() => {
    if (!menuFormato) return;
    const tasto = (e: KeyboardEvent) => e.key === "Escape" && setMenuFormato(false);
    window.addEventListener("keydown", tasto);
    return () => window.removeEventListener("keydown", tasto);
  }, [menuFormato]);

  const taglio = quadro ? riquadro(formato, quadro.l, quadro.a) : null;
  const tagliata = !!quadro && !!taglio && (taglio.l < quadro.l || taglio.a < quadro.a);

  const tondo = "inline-flex size-12 items-center justify-center rounded-full bg-camera/70 text-white transition-colors duration-150 hover:bg-camera disabled:opacity-40";
  /** Un comando acceso (torcia, griglia, luminosità cambiata) si vede chiaro, come la torcia del misuratore. */
  const acceso = "bg-white text-camera hover:bg-white";
  const scatto = "flex size-[4.5rem] items-center justify-center rounded-full border-4 border-white transition-opacity duration-150 disabled:opacity-40";

  return (
    <div className="px-sicuro fixed inset-0 flex flex-col bg-camera text-white">
      {/* Mirino */}
      <div className="relative min-h-0 flex-1">
        {/* Il video sta in un riquadro della sua stessa forma, al centro: l'ingrandimento non esce dai suoi bordi e la cornice del formato lo ricalca */}
        <div className={cn("absolute inset-0 flex items-center justify-center overflow-hidden [container-type:size]", fase === "negata" && "hidden")}>
          <div
            className="relative shrink-0 overflow-hidden"
            style={quadro ? { width: `min(100cqw, calc(100cqh * ${quadro.l / quadro.a}))`, height: `min(100cqh, calc(100cqw * ${quadro.a / quadro.l}))` } : { width: "100%", height: "100%" }}
          >
            {/* Finché la fotocamera non manda immagini il video resta invisibile: Android altrimenti ci mette il suo simbolo di attesa */}
            <video
              ref={video}
              playsInline
              muted
              autoPlay
              poster={VUOTO}
              onLoadedMetadata={(e) => setQuadro({ l: e.currentTarget.videoWidth, a: e.currentTarget.videoHeight })}
              onResize={(e) => setQuadro({ l: e.currentTarget.videoWidth, a: e.currentTarget.videoHeight })}
              className={cn("absolute inset-0 size-full object-contain transition-opacity duration-150", fase === "avvio" && "opacity-0")}
              style={ingrandimento > 1 ? { transform: `scale(${ingrandimento})` } : undefined}
            />

            {/* Che cosa entra nella foto: il resto dell'immagine si scurisce. Dentro, se è accesa, la griglia dei terzi */}
            {quadro && taglio && fase === "pronta" && !soloAr && (tagliata || griglia) && (
              <div
                aria-hidden
                className={cn("pointer-events-none absolute", tagliata && "border border-white/70")}
                style={{
                  left: `${(taglio.x / quadro.l) * 100}%`,
                  top: `${(taglio.y / quadro.a) * 100}%`,
                  width: `${(taglio.l / quadro.l) * 100}%`,
                  height: `${(taglio.a / quadro.a) * 100}%`,
                  boxShadow: tagliata ? "0 0 0 100vmax color-mix(in srgb, var(--color-camera) 60%, transparent)" : undefined,
                }}
              >
                {griglia &&
                  [1, 2].map((n) => (
                    <Fragment key={n}>
                      <span className="absolute inset-y-0 w-px bg-white/50" style={{ left: `${(n * 100) / 3}%` }} />
                      <span className="absolute inset-x-0 h-px bg-white/50" style={{ top: `${(n * 100) / 3}%` }} />
                    </Fragment>
                  ))}
              </div>
            )}
          </div>
        </div>

        {/* Sull'immagine: due dita per lo zoom, un tocco per rimettere a fuoco */}
        {fase === "pronta" && !soloAr && <div className="absolute inset-0 touch-none" onPointerDown={ditoGiu} onPointerMove={ditoMosso} onPointerUp={ditoSu} onPointerCancel={ditoSu} />}
        {segnoFuoco && fase === "pronta" && !soloAr && <div aria-hidden className="pointer-events-none absolute top-1/2 left-1/2 size-16 -translate-x-1/2 -translate-y-1/2 rounded-full border-2 border-white" />}

        {/* La luminosità si regola qui, in basso sull'immagine, quando il suo tasto è acceso */}
        {regolaLuce && capacita.esposizione && fase === "pronta" && !soloAr && (
          <div className="absolute inset-x-0 bottom-0 z-10 flex justify-center px-4 pb-3">
            <div className="flex h-12 w-full max-w-sm items-center gap-3 rounded-md bg-camera/70 pl-3">
              <Sun aria-hidden className="size-[18px] shrink-0" />
              <input
                type="range"
                aria-label="Luminosità della foto"
                min={capacita.esposizione.min}
                max={capacita.esposizione.max}
                step={capacita.esposizione.step ?? "any"}
                value={esposizione}
                onChange={(e) => {
                  const v = Number(e.target.value);
                  setEsposizione(v);
                  regola({ exposureCompensation: v });
                }}
                className="h-12 min-w-0 flex-1 accent-white"
              />
              <span className="cifre w-9 shrink-0 text-right text-sm font-medium">{scriviLuce(esposizione)}</span>
              <button
                type="button"
                disabled={Math.abs(esposizione) < 0.05}
                onClick={() => {
                  setEsposizione(0);
                  regola({ exposureCompensation: 0 });
                }}
                className="h-12 shrink-0 rounded-md px-3 text-sm font-medium text-white transition-opacity duration-150 disabled:opacity-40"
              >
                Azzera
              </button>
            </div>
          </div>
        )}

        {/* I comandi in alto lasciano passare i tocchi dove non c'è un tasto: sotto c'è l'immagine con i suoi gesti */}
        <div className={cn("pt-sicuro pointer-events-none absolute inset-x-0 top-0 z-10", soloAr && "hidden")}>
          <div className="pointer-events-auto relative z-10 flex items-center justify-between gap-2 p-3">
            <button type="button" aria-label="Chiudi la fotocamera" onClick={chiudi} className={tondo}>
              <X className="size-5" />
            </button>
            {fase !== "negata" && (
              <div className="flex items-center gap-2">
                <span className="cifre rounded-md bg-camera/70 px-2.5 py-1.5 text-xs font-medium" role="status">
                  {!gpsDisponibile() ? "GPS non disponibile" : gpsNegato ? "Posizione non permessa" : gpsVago ? "Posizione solo approssimata" : gps ? `GPS ± ${Math.max(1, Math.round(gps.precisione ?? 0))} m` : "GPS in ricerca"}
                </span>
                {/* Formato della foto: l'icona apre il menu a tendina */}
                <div className="relative">
                  <button
                    type="button"
                    aria-label={`Formato della foto: ${FORMATI.find((f) => f.id === formato)?.nome ?? ""}`}
                    aria-haspopup="menu"
                    aria-expanded={menuFormato}
                    disabled={fase !== "pronta"}
                    onClick={() => setMenuFormato((aperto) => !aperto)}
                    className={tondo}
                  >
                    <Ratio className="size-5" />
                  </button>
                  {menuFormato && (
                    <>
                      <button type="button" aria-label="Chiudi il menu del formato" tabIndex={-1} onClick={() => setMenuFormato(false)} className="fixed inset-0 cursor-default" />
                      <div role="menu" aria-label="Formato della foto" className="absolute top-full right-0 mt-2 min-w-36 animate-compare rounded-lg bg-camera/95 py-1">
                        {FORMATI.map((f) => (
                          <button
                            key={f.id}
                            type="button"
                            role="menuitemradio"
                            aria-checked={f.id === formato}
                            onClick={() => {
                              void salvaImpostazioni({ formato: f.id });
                              setMenuFormato(false);
                            }}
                            className="flex h-12 w-full items-center justify-between gap-4 px-4 text-left text-base font-medium text-white transition-colors duration-150 hover:bg-white/15"
                          >
                            {f.nome}
                            {f.id === formato && <Check className="size-[18px]" />}
                          </button>
                        ))}
                      </div>
                    </>
                  )}
                </div>
              </div>
            )}
          </div>
          {/* Sotto il formato, come nel misuratore: torcia, zoom, griglia e luminosità. Torcia e luminosità solo se la fotocamera le ha */}
          {fase === "pronta" && (
            <div className="flex flex-col items-end gap-2 px-3">
              {capacita.torcia && (
                <button
                  type="button"
                  aria-label={torcia ? "Spegni la torcia" : "Accendi la torcia"}
                  aria-pressed={torcia}
                  onClick={() => {
                    setTorcia(!torcia);
                    regola({ torch: !torcia });
                  }}
                  className={cn(tondo, "pointer-events-auto", torcia && acceso)}
                >
                  <Flashlight className="size-5" />
                </button>
              )}
              {conZoom && (
                <button type="button" aria-label={`Zoom ${scriviZoom(zoom)}: tocca per cambiarlo`} onClick={giraZoom} className={cn(tondo, "cifre pointer-events-auto text-sm font-medium")}>
                  {scriviZoom(zoom)}
                </button>
              )}
              <button type="button" aria-label={griglia ? "Togli la griglia" : "Mostra la griglia"} aria-pressed={griglia} onClick={() => setGriglia(!griglia)} className={cn(tondo, "pointer-events-auto", griglia && acceso)}>
                <Grid3x3 className="size-5" />
              </button>
              {capacita.esposizione && (
                <button
                  type="button"
                  aria-label={regolaLuce ? "Chiudi la luminosità" : "Regola la luminosità"}
                  aria-expanded={regolaLuce}
                  onClick={() => setRegolaLuce(!regolaLuce)}
                  className={cn(tondo, "pointer-events-auto", (regolaLuce || Math.abs(esposizione) >= 0.05) && acceso)}
                >
                  <Sun className="size-5" />
                </button>
              )}
            </div>
          )}
        </div>

        {fase === "avvio" && (
          <div role="status" aria-label="Avvio della fotocamera" className="absolute inset-0 flex items-center justify-center">
            <LoaderCircle className="size-8 animate-spin text-white/70" />
          </div>
        )}
        {fase === "salvataggio" && (
          <div role="status" aria-label="Salvataggio della foto" className="absolute inset-0 z-20 flex items-center justify-center bg-camera/70">
            <LoaderCircle className="size-8 animate-spin" />
          </div>
        )}

        {fase === "negata" && (
          <div className="absolute inset-0 flex items-center justify-center overflow-y-auto p-5">
            <div className="w-full max-w-sm rounded-lg bg-white p-4 text-testo">
              <h1 className="text-lg font-semibold">La fotocamera non è disponibile</h1>
              <p className="mt-2 text-base text-testo-2">
                {nativo
                  ? "L'app non ha il permesso di usarla: lo concedi dalle impostazioni del telefono, alla voce Applicazioni, Censisci, Autorizzazioni. Intanto puoi scattare con la fotocamera del telefono o scegliere una foto già fatta."
                  : "Il browser non ha il permesso di usarla, oppure la pagina non è aperta in https. Puoi scattare con la fotocamera del telefono o scegliere una foto già fatta."}
              </p>
              <div className="mt-4 flex flex-col gap-2">
                <label className="inline-flex h-12 cursor-pointer items-center justify-center gap-2 rounded-md bg-azione px-3 text-sm font-medium text-white transition-colors duration-150 hover:bg-azione-forte has-focus-visible:outline-2 has-focus-visible:outline-offset-2 has-focus-visible:outline-fuoco">
                  <Camera className="size-4" /> Scatta con la fotocamera del telefono
                  <input type="file" accept="image/*" capture="environment" className="sr-only" onChange={(e) => void daFile(e.target.files?.[0], "fotocamera")} />
                </label>
                <label className="inline-flex h-12 cursor-pointer items-center justify-center gap-2 rounded-md border border-bordo-forte bg-white px-3 text-sm font-medium text-testo-2 transition-colors duration-150 hover:bg-fondo-2 has-focus-visible:outline-2 has-focus-visible:outline-offset-2 has-focus-visible:outline-fuoco">
                  <IconaImmagine className="size-4" /> Scegli dalla galleria
                  <input type="file" accept="image/*" className="sr-only" onChange={(e) => void daFile(e.target.files?.[0], "galleria")} />
                </label>
                <Bottone variante="tenue" onClick={() => void avviaCamera()}>
                  Riprova
                </Bottone>
              </div>
              {errore && (
                <Avviso tono="errore" className="mt-3">
                  {errore}
                </Avviso>
              )}
            </div>
          </div>
        )}
      </div>

      {/* Comandi */}
      {fase !== "negata" && !soloAr && (
        <div className="pb-sicuro shrink-0 bg-camera">
          <div className="min-h-10 px-4 pt-3 text-center text-sm">
            {errore ? (
              <span role="alert" className="text-white">
                {errore}
              </span>
            ) : inSospeso.length > 0 ? (
              <span role="status">
                Misure prese: {inSospeso.map((m) => scriviMisura(m)).join(" · ")}. Ora scatta la foto.
              </span>
            ) : (
              <span className="text-white/75">{arPronto && !nativo ? "Misura in AR prima dello scatto, oppure sulla foto subito dopo." : "Dopo lo scatto misuri l'oggetto sulla foto."}</span>
            )}
          </div>
          <div className="grid grid-cols-3 items-center px-6 pt-2 pb-5">
            <label className={cn(tondo, "cursor-pointer justify-self-start has-focus-visible:outline-2 has-focus-visible:outline-offset-2 has-focus-visible:outline-fuoco", fase !== "pronta" && "pointer-events-none opacity-40")}>
              <IconaImmagine className="size-5" />
              <span className="sr-only">Scegli una foto dalla galleria</span>
              <input type="file" accept="image/*" className="sr-only" disabled={fase !== "pronta"} onChange={(e) => void daFile(e.target.files?.[0], "galleria")} />
            </label>
            <button type="button" aria-label="Scatta la foto" disabled={fase !== "pronta"} onClick={() => void scatta()} className={cn(scatto, "justify-self-center")}>
              <span className="size-14 rounded-full bg-white" />
            </button>
            {arPronto && (
              <button type="button" disabled={fase !== "pronta"} onClick={apriAr} className="inline-flex h-12 items-center gap-2 justify-self-end rounded-full border border-white/70 bg-camera/70 pr-4 pl-3.5 text-sm font-medium text-white transition-colors duration-150 hover:bg-camera disabled:opacity-40">
                <Ruler className="size-[18px]" /> Misura AR
              </button>
            )}
          </div>
        </div>
      )}

      {/* Realtà aumentata: questo riquadro va a tutto schermo sopra l'immagine della fotocamera */}
      <div ref={radiceAr} className={cn("fixed inset-0", inAr ? "z-40" : "pointer-events-none invisible -z-10")}>
        <canvas ref={telaAr} className="absolute inset-0 size-full" />
        {inAr && (
          <>
            <div className="pt-sicuro px-sicuro absolute inset-x-0 top-0">
              <div className="flex items-start gap-3 p-3">
                <button type="button" aria-label="Esci dal misuratore" onClick={() => misuratore.current?.termina()} className={tondo}>
                  <X className="size-5" />
                </button>
                <p role="status" className="mt-1.5 flex-1 rounded-md bg-camera/70 px-3 py-2 text-center text-sm font-medium text-white">
                  {!statoAr.superficie
                    ? "Muovi piano il telefono per riconoscere la superficie"
                    : statoAr.puntoAperto
                      ? "Porta il mirino sul secondo punto e premi +"
                      : statoAr.segmenti === 0
                        ? "Porta il mirino sul primo punto e premi +"
                        : `${statoAr.segmenti} ${statoAr.segmenti === 1 ? "misura presa" : "misure prese"}. Aggiungine un'altra o scatta`}
                </p>
                <span className="size-12 shrink-0" />
              </div>
            </div>
            <div className="pb-sicuro px-sicuro absolute inset-x-0 bottom-0">
              <div className="grid grid-cols-3 items-center px-6 pb-6">
                <button
                  type="button"
                  aria-label="Annulla l'ultimo punto"
                  disabled={!statoAr.puntoAperto && statoAr.segmenti === 0}
                  onClick={() => misuratore.current?.annulla()}
                  className={cn(tondo, "justify-self-start")}
                >
                  <Undo2 className="size-5" />
                </button>
                <button
                  type="button"
                  aria-label="Fissa il punto"
                  disabled={!statoAr.superficie}
                  onClick={() => misuratore.current?.segna()}
                  className="flex size-[4.5rem] items-center justify-center justify-self-center rounded-full bg-white text-testo transition-opacity duration-150 disabled:opacity-40"
                >
                  <Plus className="size-8" />
                </button>
                <button type="button" aria-label="Scatta la foto con le misure" disabled={statoAr.puntoAperto} onClick={() => void scattaAr()} className={cn(scatto, "size-14 justify-self-end")}>
                  <span className="size-10 rounded-full bg-white" />
                </button>
              </div>
            </div>
          </>
        )}
      </div>
    </div>
  );
}
