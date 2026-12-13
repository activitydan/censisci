import { Minus, Plus, Trash2 } from "lucide-react";
import { useEffect, useLayoutEffect, useMemo, useRef, useState, type PointerEvent as EventoPuntatore } from "react";
import { formatoCoefficiente, formatoRiferimento, MISURE_FISSE, NOMI_ORIGINE, posizioniQuote, scriviMisura } from "@/lib/formato";
import { inversa4, spostaEstremo } from "@/lib/spazio";
import type { Calibrazione, Misura, Punto, VistaAr } from "@/lib/tipi";
import { cn, nuovoId } from "@/lib/utils";
import { Quota } from "./foto";
import { Avviso, Bottone, BottoneIcona, Etichetta, Finestra, Nota, Segmenti } from "./ui";

export const NOMI_MISURA = [...MISURE_FISSE, "Lunghezza", "Diametro"];

export function nomeLibero(esistenti: Misura[]) {
  const usati = new Set(esistenti.map((m) => m.nome.trim().toLowerCase()));
  return MISURE_FISSE.find((n) => !usati.has(n.toLowerCase())) ?? `Misura ${esistenti.length + 1}`;
}

type Props = {
  aperto: boolean;
  url: string | null;
  larghezza: number;
  altezza: number;
  misure: Misura[];
  calibrazione?: Calibrazione;
  /** Presente se la foto viene dal misuratore AR: permette di ritoccare gli estremi di quelle misure. */
  vistaAr?: VistaAr;
  onSalva: (misure: Misura[], calibrazione: Calibrazione | undefined) => void;
  onChiudi: () => void;
};

export function EditorMisure(props: Props) {
  // Il contenuto si monta a ogni apertura: le modifiche non salvate si perdono con "Annulla"
  return props.aperto ? <Editor {...props} /> : null;
}

type Presa = { chi: string; estremo: "a" | "b" };
const LATO_LENTE = 116;
const INGRANDIMENTI = [1, 2, 4];

function Editor({ url, larghezza: W, altezza: H, misure, calibrazione, vistaAr, onSalva, onChiudi }: Props) {
  const haAr = misure.some((m) => m.origine === "ar");
  // Una misura AR si può ritoccare se il telefono ha consegnato i suoi estremi nello spazio
  const inversa = useMemo(() => (vistaAr ? inversa4(vistaAr.vp) : null), [vistaAr]);
  const ritoccabile = (m: Misura) => m.origine === "ar" && !!m.ar && !!m.a && !!m.b && !!inversa;
  const [passo, setPasso] = useState<"riferimento" | "misure">(calibrazione || haAr ? "misure" : "riferimento");
  const [rif, setRif] = useState<{ a: Punto; b: Punto } | null>(calibrazione ? { a: calibrazione.a, b: calibrazione.b } : null);
  // Quanto è lungo il riferimento lo scrive chi misura, in centimetri
  const [rifCm, setRifCm] = useState(calibrazione ? String(Math.round(calibrazione.mm * 10) / 100).replace(".", ",") : "");
  const [lista, setLista] = useState<Misura[]>(misure);
  const [presa, setPresa] = useState<Presa | null>(null);

  // Riquadro dell'immagine dentro l'area di lavoro
  const area = useRef<HTMLDivElement>(null);
  const [spazio, setSpazio] = useState({ l: 0, a: 0 });
  useEffect(() => {
    const el = area.current;
    if (!el) return;
    const osserva = new ResizeObserver(() => setSpazio({ l: el.clientWidth, a: el.clientHeight }));
    osserva.observe(el);
    return () => osserva.disconnect();
  }, []);
  const bordo = 14;
  const [livello, setLivello] = useState(0);
  const ingrandimento = INGRANDIMENTI[livello];
  const scala = Math.max(0, Math.min((spazio.l - bordo * 2) / W, (spazio.a - bordo * 2) / H)) * ingrandimento;
  const dl = W * scala;
  const da = H * scala;
  const riquadro = useRef<HTMLDivElement>(null);

  // Ingrandendo, resta al centro lo stesso punto della foto
  const centro = useRef({ x: 0.5, y: 0.5 });
  const cambiaLivello = (nuovo: number) => {
    const el = area.current;
    if (el) centro.current = { x: (el.scrollLeft + el.clientWidth / 2) / el.scrollWidth, y: (el.scrollTop + el.clientHeight / 2) / el.scrollHeight };
    setLivello(nuovo);
  };
  useLayoutEffect(() => {
    const el = area.current;
    if (!el) return;
    el.scrollLeft = centro.current.x * el.scrollWidth - el.clientWidth / 2;
    el.scrollTop = centro.current.y * el.scrollHeight - el.clientHeight / 2;
  }, [livello]);

  // Coefficiente e misure calcolate
  const mm = parseFloat(rifCm.replace(",", ".")) * 10;
  const pixel = (a: Punto, b: Punto) => Math.hypot((b.x - a.x) * W, (b.y - a.y) * H);
  const mmPerPx = rif && mm > 0 && pixel(rif.a, rif.b) > 0 ? mm / pixel(rif.a, rif.b) : NaN;
  const calAttuale: Calibrazione | undefined = rif && Number.isFinite(mmPerPx) ? { a: rif.a, b: rif.b, riferimento: "Lunghezza nota", mm, mmPerPx } : undefined;
  // Al secondo passo si va solo con il riferimento fatto; le misure prese in AR non ne hanno bisogno
  const puoMisurare = !!calAttuale || lista.some((m) => m.origine === "ar");
  const calcolate = lista.map((m) => (m.origine === "calibrata" && m.a && m.b ? { ...m, cm: calAttuale ? (pixel(m.a, m.b) * calAttuale.mmPerPx) / 10 : NaN } : m));
  const incomplete = calcolate.some((m) => !Number.isFinite(m.cm));
  const segnate = calcolate.filter((m) => m.a && m.b);
  const lungo = posizioniQuote(segnate.map((m) => ({ a: m.a!, b: m.b! })), W / H);

  const muovi = (e: EventoPuntatore) => {
    if (!presa || !riquadro.current || dl <= 0) return;
    const r = riquadro.current.getBoundingClientRect();
    const punto: Punto = {
      x: Math.min(1, Math.max(0, (e.clientX - r.left) / r.width)),
      y: Math.min(1, Math.max(0, (e.clientY - r.top) / r.height)),
    };
    sposta(presa.chi, presa.estremo, punto);
  };

  const sposta = (chi: string, estremo: "a" | "b", punto: Punto) => {
    if (chi === "rif") return setRif((v) => (v ? { ...v, [estremo]: punto } : v));
    setLista((v) =>
      v.map((m) => {
        if (m.id !== chi) return m;
        if (m.origine !== "ar") return { ...m, [estremo]: punto };
        // Misura AR: il punto scorre sulla superficie rilevata dal telefono e la lunghezza si ricalcola.
        // Dove la superficie non si incontra l'estremo resta fermo.
        const nuovo = m.ar && inversa ? spostaEstremo(inversa, m.ar, estremo, punto) : null;
        return nuovo ? { ...m, [estremo]: punto, ar: nuovo.ar, cm: Math.round(nuovo.cm * 10) / 10 } : m;
      }),
    );
  };

  const maniglia = (chi: string, estremo: "a" | "b", p: Punto, nome: string, riferimento: boolean) => (
    <button
      key={`${chi}-${estremo}`}
      type="button"
      aria-label={nome}
      onPointerDown={(e) => {
        e.currentTarget.setPointerCapture(e.pointerId);
        setPresa({ chi, estremo });
      }}
      onPointerMove={muovi}
      onPointerUp={() => setPresa(null)}
      onPointerCancel={() => setPresa(null)}
      onKeyDown={(e) => {
        const scatto = e.shiftKey ? 0.02 : 0.004;
        const d = { ArrowLeft: [-scatto, 0], ArrowRight: [scatto, 0], ArrowUp: [0, -scatto], ArrowDown: [0, scatto] }[e.key];
        if (!d) return;
        e.preventDefault();
        sposta(chi, estremo, { x: Math.min(1, Math.max(0, p.x + d[0])), y: Math.min(1, Math.max(0, p.y + d[1])) });
      }}
      className="absolute flex size-12 -translate-x-1/2 -translate-y-1/2 touch-none items-center justify-center rounded-full"
      style={{ left: `${p.x * 100}%`, top: `${p.y * 100}%` }}
    >
      <span className={cn("size-4 rounded-full border-2 bg-white", riferimento ? "border-quota" : "border-azione", presa?.chi === chi && presa.estremo === estremo && "opacity-40")} />
    </button>
  );

  // Punto sotto il dito, per la lente
  const puntoPreso = presa ? (presa.chi === "rif" ? rif?.[presa.estremo] : lista.find((m) => m.id === presa.chi)?.[presa.estremo]) : undefined;

  const aggiungiMisura = () => {
    const n = lista.filter((m) => m.origine === "calibrata").length;
    const y = 0.3 + ((n * 0.14) % 0.5);
    setLista([...lista, { id: nuovoId(), nome: nomeLibero(lista), cm: 0, a: { x: 0.28, y }, b: { x: 0.72, y }, origine: "calibrata" }]);
  };

  return (
    <Finestra
      aperta
      pieno
      titolo="Misura sulla foto"
      onChiudi={onChiudi}
      azioni={
        <>
          <Bottone variante="tenue" onClick={onChiudi}>
            Annulla
          </Bottone>
          <Bottone variante="primario" disabled={incomplete} onClick={() => onSalva(calcolate, calAttuale)}>
            Salva le misure
          </Bottone>
        </>
      }
    >
      <div className="flex h-full flex-col">
        <div className="relative min-h-0 flex-1 bg-camera select-none">
         <div ref={area} className="no-scrollbar absolute inset-0 flex touch-pan-x touch-pan-y overflow-auto" style={{ padding: bordo }}>
          {scala > 0 && (
            <div ref={riquadro} className="relative m-auto flex-none" style={{ width: dl, height: da }}>
              {url && <img src={url} alt="" draggable={false} className="absolute inset-0 size-full" />}
              <svg viewBox="0 0 100 100" preserveAspectRatio="none" className="absolute inset-0 size-full" aria-hidden="true">
                {rif && (
                  <>
                    <line x1={rif.a.x * 100} y1={rif.a.y * 100} x2={rif.b.x * 100} y2={rif.b.y * 100} stroke="rgb(11 18 38 / 0.6)" strokeWidth="5" strokeLinecap="round" vectorEffect="non-scaling-stroke" />
                    <line x1={rif.a.x * 100} y1={rif.a.y * 100} x2={rif.b.x * 100} y2={rif.b.y * 100} className="stroke-quota" strokeWidth="2.5" strokeDasharray="7 6" strokeLinecap="round" vectorEffect="non-scaling-stroke" />
                  </>
                )}
                {calcolate.map(
                  (m) =>
                    m.a &&
                    m.b && (
                      <g key={m.id}>
                        <line x1={m.a.x * 100} y1={m.a.y * 100} x2={m.b.x * 100} y2={m.b.y * 100} stroke="rgb(11 18 38 / 0.6)" strokeWidth="5" strokeLinecap="round" vectorEffect="non-scaling-stroke" />
                        <line x1={m.a.x * 100} y1={m.a.y * 100} x2={m.b.x * 100} y2={m.b.y * 100} stroke="#fff" strokeWidth="2.5" strokeLinecap="round" vectorEffect="non-scaling-stroke" />
                      </g>
                    ),
                )}
              </svg>
              {rif && <Quota a={rif.a} b={rif.b} rapporto={W / H} testo={`Rif. ${formatoRiferimento(mm)}`} />}
              {segnate.map((m, i) => (
                <Quota key={m.id} a={m.a!} b={m.b!} rapporto={W / H} lungo={lungo[i]} testo={scriviMisura(m)} />
              ))}
              {calcolate.map(
                (m) =>
                  m.origine === "ar" &&
                  m.a &&
                  m.b &&
                  !(passo === "misure" && ritoccabile(m)) &&
                  [m.a, m.b].map((p, i) => <span key={`${m.id}-${i}`} className="absolute size-2.5 -translate-x-1/2 -translate-y-1/2 rounded-full border-2 border-quota bg-white" style={{ left: `${p.x * 100}%`, top: `${p.y * 100}%` }} />),
              )}
              {rif && passo === "riferimento" && [maniglia("rif", "a", rif.a, "Primo estremo del riferimento", true), maniglia("rif", "b", rif.b, "Secondo estremo del riferimento", true)]}
              {passo === "misure" &&
                lista.map(
                  (m) =>
                    (m.origine === "calibrata" || ritoccabile(m)) &&
                    m.a &&
                    m.b && [maniglia(m.id, "a", m.a, `Primo estremo di ${m.nome || "misura"}`, false), maniglia(m.id, "b", m.b, `Secondo estremo di ${m.nome || "misura"}`, false)],
                )}
            </div>
          )}
         </div>
          <div role="group" aria-label="Ingrandimento della foto" className="absolute right-3 bottom-3 inline-flex items-center rounded-md bg-white shadow-mappa">
            <BottoneIcona nome="Riduci la foto" disabled={livello === 0} onClick={() => cambiaLivello(livello - 1)} className="rounded-r-none">
              <Minus />
            </BottoneIcona>
            <span className="cifre w-10 border-x border-bordo-forte text-center text-sm font-medium text-testo-2">{ingrandimento}×</span>
            <BottoneIcona nome="Ingrandisci la foto" disabled={livello === INGRANDIMENTI.length - 1} onClick={() => cambiaLivello(livello + 1)} className="rounded-l-none">
              <Plus />
            </BottoneIcona>
          </div>
          {/* Lente: mostra ingrandito il punto coperto dal dito */}
          {presa && puntoPreso && url && (
            <div
              className={cn("pointer-events-none absolute top-3 overflow-hidden rounded-full border-2 border-white shadow-sospeso", puntoPreso.x < 0.5 && puntoPreso.y < 0.45 ? "right-3" : "left-3")}
              style={{
                width: LATO_LENTE,
                height: LATO_LENTE,
                backgroundImage: `url(${url})`,
                backgroundRepeat: "no-repeat",
                backgroundColor: "var(--color-camera)",
                backgroundSize: `${dl * 2.4}px ${da * 2.4}px`,
                backgroundPosition: `${LATO_LENTE / 2 - puntoPreso.x * dl * 2.4}px ${LATO_LENTE / 2 - puntoPreso.y * da * 2.4}px`,
              }}
            >
              <span className="absolute top-1/2 left-0 h-px w-full bg-white/90" />
              <span className="absolute top-0 left-1/2 h-full w-px bg-white/90" />
              <span className="absolute top-1/2 left-1/2 size-2 -translate-x-1/2 -translate-y-1/2 rounded-full border border-white bg-quota" />
            </div>
          )}
        </div>

        <div className="h-[42dvh] shrink-0 overflow-y-auto border-t border-bordo bg-white p-4">
          <Segmenti
            nome="Passo"
            className="flex w-full"
            valore={passo}
            onCambia={setPasso}
            voci={[
              { id: "riferimento", nome: "1 · Riferimento" },
              { id: "misure", nome: "2 · Misure", spenta: !puoMisurare },
            ]}
          />

          {passo === "riferimento" ? (
            <div className="mt-3 space-y-3">
              <p className="text-sm text-tenue">Nella foto serve un oggetto di cui sai la lunghezza, sullo stesso piano dell'oggetto da misurare e ripreso di fronte.</p>
              <Etichetta nome="Lunghezza del riferimento, in centimetri">
                <input className="campo cifre" inputMode="decimal" placeholder="Es. 50" value={rifCm} onChange={(e) => setRifCm(e.target.value)} />
              </Etichetta>
              {rif ? (
                <>
                  <p className="text-sm text-testo-2">{mm > 0 ? "Porta i due estremi tratteggiati sui bordi del riferimento." : "Scrivi quanto è lungo il riferimento e porta i due estremi tratteggiati sui suoi bordi."}</p>
                  <dl className="flex items-baseline justify-between gap-3 border-t border-bordo-tenue pt-3">
                    <dt className="text-sm text-tenue">Coefficiente</dt>
                    <dd className="cifre text-base font-semibold">{Number.isFinite(mmPerPx) ? formatoCoefficiente(mmPerPx) : "—"}</dd>
                  </dl>
                  <div className="flex flex-wrap gap-2">
                    <Bottone variante="primario" className="flex-1" disabled={!puoMisurare} onClick={() => setPasso("misure")}>
                      Avanti: misure
                    </Bottone>
                    <Bottone
                      variante="pericolo"
                      onClick={() => {
                        setRif(null);
                        setLista((v) => v.filter((m) => m.origine !== "calibrata"));
                      }}
                    >
                      Togli
                    </Bottone>
                  </div>
                </>
              ) : (
                <Bottone variante="primario" className="w-full" onClick={() => setRif({ a: { x: 0.32, y: 0.78 }, b: { x: 0.68, y: 0.78 } })}>
                  Segna il riferimento sulla foto
                </Bottone>
              )}
            </div>
          ) : (
            <div className="mt-3 space-y-3">
              {!calAttuale && !haAr && <Avviso>Senza riferimento le misure non si possono calcolare: segna prima il riferimento.</Avviso>}
              {calAttuale && lista.length === 0 && <p className="text-sm text-tenue">Aggiungi una misura e porta i due estremi sui bordi dell'oggetto.</p>}
              {lista.some(ritoccabile) && <p className="text-sm text-tenue">Le misure AR si ritoccano qui: trascina un estremo sulla foto e la lunghezza si ricalcola sulla superficie rilevata dal telefono.</p>}
              {calcolate.length > 0 && (
                <ul className="-mx-4 border-y border-bordo-tenue">
                  {calcolate.map((m) => (
                    <li key={m.id} className="flex items-center gap-2 border-b border-bordo-tenue px-4 py-2 last:border-0">
                      <input
                        className="campo min-w-0 flex-1"
                        aria-label="Nome della misura"
                        list="nomi-misura"
                        value={m.nome}
                        onChange={(e) => setLista((v) => v.map((x) => (x.id === m.id ? { ...x, nome: e.target.value } : x)))}
                      />
                      <span className="cifre w-20 shrink-0 text-right text-base font-semibold">{scriviMisura(m)}</span>
                      {m.origine !== "calibrata" && <Nota>{m.origine === "ar" ? "AR" : "A mano"}</Nota>}
                      <BottoneIcona nome={`Elimina ${m.nome || "misura"}`} onClick={() => setLista((v) => v.filter((x) => x.id !== m.id))}>
                        <Trash2 />
                      </BottoneIcona>
                    </li>
                  ))}
                </ul>
              )}
              <datalist id="nomi-misura">
                {NOMI_MISURA.map((n) => (
                  <option key={n} value={n} />
                ))}
              </datalist>
              <Bottone className="w-full" disabled={!calAttuale} onClick={aggiungiMisura}>
                <Plus /> Aggiungi misura
              </Bottone>
              {calAttuale && (
                <p className="text-xs text-tenue">
                  {NOMI_ORIGINE.calibrata}: {formatoRiferimento(calAttuale.mm)}, {formatoCoefficiente(calAttuale.mmPerPx)}.
                </p>
              )}
            </div>
          )}
        </div>
      </div>
    </Finestra>
  );
}
