import { Camera, FileText, LocateFixed, MapPin, Plus, Ruler, Trash2 } from "lucide-react";
import { useEffect, useRef, useState, type ReactNode } from "react";
import { Link, useLocation, useNavigate, useParams } from "react-router-dom";
import { EditorMisure, NOMI_MISURA, nomeLibero } from "@/components/editor-misure";
import { FotoMisure, useFoto } from "@/components/foto";
import { MappaPosizione, MiniMappa } from "@/components/mappa-posizione";
import { Avviso, Bottone, BottoneIcona, CampoLento, classiBottone, Etichetta, Intestazione, Nota, Segmenti, TendinaMultipla } from "@/components/ui";
import { formatoArea, formatoCm, formatoCoefficiente, formatoCoordinate, formatoDirezione, formatoRiferimento, superficie, superficieIndicativa } from "@/lib/formato";
import { leggiPosizione } from "@/lib/posizione";
import { useArchivio } from "@/lib/store";
import type { Calibrazione, Misura, Progetto } from "@/lib/tipi";
import { cn } from "@/lib/utils";
import { nuovoId } from "@/lib/utils";

const ORIGINE_BREVE = { ar: "AR", calibrata: "Riferimento", manuale: "A mano" } as const;

export function PaginaScheda() {
  const { id } = useParams();
  const progetto = useArchivio((s) => s.progetti.find((p) => p.id === id));
  if (!progetto)
    return (
      <>
        <Intestazione titolo="Progetto non trovato" indietro="/" />
        <main className="p-4 lg:p-6">
          <p className="text-base text-tenue">Questo progetto non è più nell'archivio del telefono.</p>
        </main>
      </>
    );
  return <Scheda key={progetto.id} p={progetto} />;
}

function Riquadro({ titolo, azione, children }: { titolo: string; azione?: ReactNode; children: ReactNode }) {
  return (
    <section className="scheda">
      <header className="flex min-h-12 flex-wrap items-center justify-between gap-2 border-b border-bordo px-4 py-2">
        <h2 className="text-lg font-semibold">{titolo}</h2>
        {azione}
      </header>
      <div className="p-4">{children}</div>
    </section>
  );
}

function Voce({ nome, children }: { nome: string; children: ReactNode }) {
  return (
    <div className="flex items-baseline justify-between gap-4 border-b border-bordo-tenue py-2 last:border-0">
      <dt className="shrink-0 text-sm text-tenue">{nome}</dt>
      <dd className="min-w-0 text-right text-sm break-words text-testo">{children}</dd>
    </div>
  );
}

/** Le misure di una delle foto del progetto: la principale se `quale` è nullo. */
function misureDi(p: Progetto, quale: string | null) {
  return quale ? (p.altre?.find((a) => a.id === quale)?.misure ?? []) : p.misure;
}

/** Le modifiche da fare al progetto per cambiare le misure (e il riferimento) di una delle sue foto. */
function conMisure(p: Progetto, quale: string | null, misure: Misura[], calibrazione?: { valore: Calibrazione | undefined }): Partial<Progetto> {
  const extra = calibrazione ? { calibrazione: calibrazione.valore } : {};
  if (!quale) return { misure, ...extra };
  return { altre: (p.altre ?? []).map((a) => (a.id === quale ? { ...a, misure, ...extra } : a)) };
}

/** Il quadratino di una foto nella fila sotto la foto grande. */
function Miniatura({ fotoId, nome, scelta, onScegli }: { fotoId: string; nome: string; scelta: boolean; onScegli: () => void }) {
  const foto = useFoto(fotoId);
  return (
    <button type="button" onClick={onScegli} aria-label={nome} aria-pressed={scelta} className={cn("size-16 shrink-0 overflow-hidden rounded-sm border-2 bg-fondo-3", scelta ? "border-azione" : "border-bordo")}>
      {foto.url && <img src={foto.url} alt="" className="size-full object-cover" />}
    </button>
  );
}

function Scheda({ p }: { p: Progetto }) {
  const gruppi = useArchivio((s) => s.gruppi);
  const aggiornaProgetto = useArchivio((s) => s.aggiornaProgetto);
  const aggiornaMiniatura = useArchivio((s) => s.aggiornaMiniatura);
  const togliFoto = useArchivio((s) => s.togliFoto);
  const posto = useLocation();
  const naviga = useNavigate();
  // Quale foto si sta guardando: la principale (nullo) o una di quelle aggiunte. Chi ne ha appena aggiunta una arriva su quella
  const [quale, setQuale] = useState<string | null>(() => (posto.state as { foto?: string } | null)?.foto ?? null);
  const aggiunta = quale ? p.altre?.find((a) => a.id === quale) : undefined;
  const scelta = aggiunta ? aggiunta.id : null;
  const vista = aggiunta
    ? { fotoId: aggiunta.fotoId, larghezza: aggiunta.meta.larghezza, altezza: aggiunta.meta.altezza, misure: aggiunta.misure, calibrazione: aggiunta.calibrazione, vistaAr: aggiunta.vistaAr, didascalia: aggiunta.didascalia }
    : { fotoId: p.fotoId, larghezza: p.meta.larghezza, altezza: p.meta.altezza, misure: p.misure, calibrazione: p.calibrazione, vistaAr: p.vistaAr, didascalia: p.didascalia ?? "" };
  const foto = useFoto(vista.fotoId);
  const piuFoto = (p.altre?.length ?? 0) > 0;
  const [editor, setEditor] = useState(() => !!(posto.state as { apriMisure?: boolean } | null)?.apriMisure);
  // Cambia quando le misure vengono riscritte da «Misura sulla foto»: i campi dei valori ripartono da quelli nuovi
  const [giro, setGiro] = useState(0);
  const [mappa, setMappa] = useState(false);
  const [cercaGps, setCercaGps] = useState(false);
  const [avvisoGps, setAvvisoGps] = useState("");

  // "Apri le misure" vale una volta sola: tornando indietro la scheda si apre normale
  useEffect(() => {
    if (posto.state) naviga(".", { replace: true, state: null });
  }, [posto.state, naviga]);

  const aggiorna = (modifiche: Partial<Progetto>) => void aggiornaProgetto(p.id, modifiche);
  const cambiaMisura = (id: string, modifiche: Partial<Misura>) => aggiorna(conMisure(p, scelta, vista.misure.map((m) => (m.id === id ? { ...m, ...modifiche } : m))));
  const correggiValore = (mis: Misura, scritto: string) => {
    const cm = Math.max(0, parseFloat(scritto.replace(",", ".")) || 0);
    // Il campo si salva anche quando lo si lascia senza averlo toccato: una misura AR non deve diventare «a mano» per questo
    if (Math.abs(cm - mis.cm) < 0.05) return;
    // Il valore scritto a mano non segue più i punti sulla foto: la linea resta dov'è, ma la misura è quella scritta
    aggiorna(conMisure(p, scelta, vista.misure.map((m) => (m.id === mis.id ? { ...m, cm, circa: undefined, origine: "manuale" as const, ar: undefined } : m))));
    if (mis.a && !scelta) setTimeout(() => void aggiornaMiniatura(p.id), 0);
  };
  const cambiaDidascalia = (v: string) => aggiorna(scelta ? { altre: (p.altre ?? []).map((a) => (a.id === scelta ? { ...a, didascalia: v } : a)) } : { didascalia: v });
  const eliminaFoto = () => {
    if (!scelta || !window.confirm("Eliminare questa foto e le sue misure?")) return;
    window.clearTimeout(timerTolta.current);
    setTolta(null);
    const via = scelta;
    setQuale(null);
    void togliFoto(p.id, via);
  };

  // L'ultima misura eliminata resta in mano per qualche secondo: un tocco sbagliato sul cestino si rimedia con «Annulla».
  // Vale soprattutto per le misure AR, che senza rifare lo scatto non si riprendono.
  const [tolta, setTolta] = useState<{ misura: Misura; posto: number; foto: string | null } | null>(null);
  const timerTolta = useRef<number | undefined>(undefined);
  useEffect(() => () => window.clearTimeout(timerTolta.current), []);

  const eliminaMisura = (mis: Misura) => {
    const posto = vista.misure.findIndex((x) => x.id === mis.id);
    aggiorna(conMisure(p, scelta, vista.misure.filter((x) => x.id !== mis.id)));
    if (mis.a && !scelta) setTimeout(() => void aggiornaMiniatura(p.id), 0);
    setTolta({ misura: mis, posto: Math.max(0, posto), foto: scelta });
    window.clearTimeout(timerTolta.current);
    timerTolta.current = window.setTimeout(() => setTolta(null), 7000);
  };

  const rimettiMisura = () => {
    if (!tolta) return;
    window.clearTimeout(timerTolta.current);
    setTolta(null);
    const attuale = useArchivio.getState().progetti.find((x) => x.id === p.id);
    if (!attuale || (tolta.foto && !attuale.altre?.some((a) => a.id === tolta.foto))) return;
    const misure = [...misureDi(attuale, tolta.foto)];
    if (misure.some((x) => x.id === tolta.misura.id)) return;
    misure.splice(Math.min(tolta.posto, misure.length), 0, tolta.misura);
    void aggiornaProgetto(p.id, conMisure(attuale, tolta.foto, misure)).then(() => (tolta.misura.a && !tolta.foto ? aggiornaMiniatura(p.id) : undefined));
  };

  // Aprendo «Misura sulla foto» le misure si riscrivono tutte: l'annulla di prima non avrebbe più senso
  const apriEditor = () => {
    window.clearTimeout(timerTolta.current);
    setTolta(null);
    setEditor(true);
  };

  const m = p.meta;
  const area = superficie(vista.misure);
  // Gli avvisi delle voci scelte: li ha scritti chi ha creato i menu, e finiscono nel PDF
  const avvisi = gruppi.flatMap((g) => (p.flag[g.id] ?? []).filter((v) => g.avvisi?.[v]).map((v) => ({ voce: v, testo: g.avvisi![v] })));

  const rilevaOra = async () => {
    setCercaGps(true);
    setAvvisoGps("");
    const punto = await leggiPosizione();
    setCercaGps(false);
    if (!punto) return setAvvisoGps("Il telefono non ha dato la posizione. Puoi indicarla sulla mappa.");
    const attuale = useArchivio.getState().progetti.find((x) => x.id === p.id);
    if (attuale) void aggiornaProgetto(p.id, { meta: { ...attuale.meta, posizione: punto, posizioneOriginale: punto } });
  };

  return (
    <>
      <Intestazione titolo={p.titolo || p.codice} sotto={p.codice} indietro="/">
        <Link to={`/progetto/${p.id}/pdf`} className={classiBottone("primario")}>
          <FileText /> Genera PDF
        </Link>
      </Intestazione>

      <main className="grid flex-1 animate-compare items-start gap-4 p-4 lg:grid-cols-2 lg:p-6">
        <div className="grid min-w-0 gap-4">
          <section className="scheda overflow-hidden">
            {foto.mancante ? (
              <Avviso tono="errore" className="m-4">
                La foto di questo progetto non è più nell'archivio.
              </Avviso>
            ) : (
              <FotoMisure url={foto.url} larghezza={vista.larghezza} altezza={vista.altezza} misure={p.conLinee ? vista.misure : []} calibrazione={p.conLinee ? vista.calibrazione : undefined} />
            )}
            <div className="grid gap-3 border-t border-bordo p-4">
              <div>
                <span className="mb-1 block text-sm font-medium text-testo-2">Linee e misure sulla foto</span>
                <Segmenti
                  nome="Linee e misure sulla foto"
                  className="flex w-full"
                  valore={p.conLinee ? "con" : "senza"}
                  onCambia={(v) => aggiorna({ conLinee: v === "con" })}
                  voci={[
                    { id: "senza", nome: "Senza" },
                    { id: "con", nome: "Con linee e misure" },
                  ]}
                />
                <p className="mt-1 text-xs text-tenue">Vale per questa scheda e per il suo PDF. Le misure restano comunque nella tabella.</p>
              </div>
              <div className="flex items-center gap-2 overflow-x-auto">
                <Miniatura fotoId={p.fotoId} nome="Foto 1" scelta={!scelta} onScegli={() => setQuale(null)} />
                {(p.altre ?? []).map((a, i) => (
                  <Miniatura key={a.id} fotoId={a.fotoId} nome={`Foto ${i + 2}`} scelta={scelta === a.id} onScegli={() => setQuale(a.id)} />
                ))}
                <Link to={`/scatta?progetto=${p.id}`} className={classiBottone("secondario", "shrink-0")}>
                  <Camera /> Aggiungi foto
                </Link>
              </div>
              <Etichetta nome={piuFoto ? `Didascalia della foto ${scelta ? (p.altre ?? []).findIndex((a) => a.id === scelta) + 2 : 1}` : "Didascalia della foto"} nota="Che cosa mostra la foto: nel PDF sta sotto la foto e, con più foto, dà il nome all'elemento nella tabella.">
                <CampoLento key={scelta ?? "prima"} valore={vista.didascalia} onSalva={cambiaDidascalia} placeholder="Es. Insegna principale illuminata" autoComplete="off" />
              </Etichetta>
              {scelta && (
                <Bottone variante="tenue" className="justify-self-start" onClick={eliminaFoto}>
                  <Trash2 /> Elimina questa foto
                </Bottone>
              )}
            </div>
          </section>

          <Riquadro
            titolo={piuFoto ? "Dimensioni in questa foto" : "Dimensioni dell'oggetto"}
            azione={
              <Bottone onClick={apriEditor} disabled={!foto.url}>
                <Ruler /> Misura sulla foto
              </Bottone>
            }
          >
            {vista.misure.length === 0 ? (
              <p className="text-base text-tenue">Nessuna misura. Misura l'oggetto sulla foto con un riferimento di lunghezza nota, oppure scrivi le dimensioni a mano.</p>
            ) : (
              <ul className="-mx-4 -mt-4 mb-1">
                {vista.misure.map((mis) => (
                  <li key={mis.id} className="flex items-center gap-2 border-b border-bordo-tenue px-4 py-2">
                    <CampoLento className="min-w-0 flex-1" aria-label="Nome della misura" list="nomi-misura-scheda" placeholder="Nome" valore={mis.nome} onSalva={(v) => cambiaMisura(mis.id, { nome: v })} />
                    {/* Ogni misura si può correggere a mano, anche quelle prese in AR o sulla foto: da lì in poi vale il valore scritto */}
                    <span className="flex shrink-0 items-center gap-1.5">
                      <CampoLento
                        key={`${mis.id}-${giro}`}
                        className="cifre w-20 text-right"
                        aria-label={`Valore di ${mis.nome || "misura"} in centimetri`}
                        inputMode="decimal"
                        placeholder="0"
                        valore={mis.cm ? formatoCm(mis.cm).replace(/\./g, "") : ""}
                        onSalva={(v) => correggiValore(mis, v)}
                      />
                      <span className="text-sm text-tenue">cm</span>
                    </span>
                    <Nota className="hidden sm:inline-flex">{ORIGINE_BREVE[mis.origine]}</Nota>
                    <BottoneIcona nome={`Elimina ${mis.nome || "misura"}`} onClick={() => eliminaMisura(mis)}>
                      <Trash2 />
                    </BottoneIcona>
                  </li>
                ))}
              </ul>
            )}
            <datalist id="nomi-misura-scheda">
              {NOMI_MISURA.map((n) => (
                <option key={n} value={n} />
              ))}
            </datalist>
            {area !== null && (
              <p className="mt-3 flex items-baseline justify-between gap-3 text-sm">
                <span className="text-tenue">Superficie (larghezza × altezza)</span>
                <span className="cifre text-base font-semibold">{superficieIndicativa(vista.misure) ? "≈ " : ""}{formatoArea(area)}</span>
              </p>
            )}
            {vista.calibrazione && (
              <p className="mt-2 text-xs text-tenue">
                Riferimento: {formatoRiferimento(vista.calibrazione.mm)}. Coefficiente: {formatoCoefficiente(vista.calibrazione.mmPerPx)}.
              </p>
            )}
            <Bottone className="mt-3" onClick={() => aggiorna(conMisure(p, scelta, [...vista.misure, { id: nuovoId(), nome: nomeLibero(vista.misure), cm: 0, origine: "manuale" }]))}>
              <Plus /> Aggiungi a mano
            </Bottone>
          </Riquadro>
        </div>

        <div className="grid min-w-0 gap-4">
          <Riquadro titolo="Dati">
            <div className="grid gap-3">
              <Etichetta nome="Titolo">
                <CampoLento valore={p.titolo} onSalva={(v) => aggiorna({ titolo: v })} />
              </Etichetta>
              <Etichetta nome="Luogo" nota="Indirizzo o descrizione del posto, come va scritto nel PDF.">
                <CampoLento valore={p.luogo} onSalva={(v) => aggiorna({ luogo: v })} autoComplete="off" />
              </Etichetta>
              <Etichetta nome="Note">
                <CampoLento righe={3} valore={p.note} onSalva={(v) => aggiorna({ note: v })} />
              </Etichetta>
            </div>
          </Riquadro>

          <Riquadro titolo="Flag">
            {gruppi.length === 0 ? (
              <div>
                <p className="text-base text-tenue">Non ci sono ancora menu a tendina. Si creano nella sezione Flag e compaiono qui, in ogni progetto.</p>
                <Link to="/flag" className={classiBottone("secondario", "mt-3")}>
                  Vai alla sezione Flag
                </Link>
              </div>
            ) : (
              <div className="grid gap-3 sm:grid-cols-2">
                {gruppi.map((g) => {
                  const scelte = p.flag[g.id] ?? [];
                  const cambia = (v: string[]) => aggiorna({ flag: { ...p.flag, [g.id]: v } });
                  if (g.multipla)
                    return (
                      <div key={g.id}>
                        <span className="mb-1 block text-sm font-medium text-testo-2">{g.nome}</span>
                        <TendinaMultipla nome={g.nome} opzioni={g.opzioni} valore={scelte} onCambia={cambia} />
                      </div>
                    );
                  const fuori = scelte.filter((v) => !g.opzioni.includes(v));
                  return (
                    <Etichetta key={g.id} nome={g.nome}>
                      <select className="campo" value={scelte[0] ?? ""} onChange={(e) => cambia(e.target.value ? [e.target.value] : [])}>
                        <option value="">Nessuna voce</option>
                        {[...g.opzioni, ...fuori].map((o) => (
                          <option key={o} value={o}>
                            {o}
                          </option>
                        ))}
                      </select>
                    </Etichetta>
                  );
                })}
              </div>
            )}
            {avvisi.map((a) => (
              <Avviso key={a.voce} className="mt-3">
                <strong className="font-semibold">{a.voce}:</strong> {a.testo}
              </Avviso>
            ))}
          </Riquadro>

          <Riquadro
            titolo="Posizione"
            azione={
              <Bottone onClick={() => setMappa(true)}>
                <MapPin /> {m.posizione ? "Aggiusta sulla mappa" : "Indica sulla mappa"}
              </Bottone>
            }
          >
            {m.posizione ? (
              <>
                <button type="button" onClick={() => setMappa(true)} aria-label="Apri la mappa per aggiustare la posizione" className="-mx-4 -mt-4 mb-3 block w-[calc(100%+2rem)] overflow-hidden rounded-t-[6px] border-b border-bordo">
                  <MiniMappa posizione={m.posizione} className="h-40 w-full" />
                </button>
                <dl>
                  <Voce nome="Coordinate">
                    <span className="cifre">{formatoCoordinate(m.posizione)}</span>
                  </Voce>
                  {m.posizione.precisione != null && <Voce nome="Precisione del GPS">± {Math.round(m.posizione.precisione)} m</Voce>}
                  {m.direzione !== undefined && <Voce nome="Direzione di ripresa">{formatoDirezione(m.direzione)}</Voce>}
                  {m.posizione.altitudine != null && <Voce nome="Altitudine">{Math.round(m.posizione.altitudine)} m</Voce>}
                </dl>
              </>
            ) : (
              <>
                <p className="text-base text-tenue">La posizione non è stata rilevata allo scatto. Puoi leggerla adesso dal GPS o indicarla sulla mappa.</p>
                {avvisoGps && (
                  <Avviso tono="errore" className="mt-3">
                    {avvisoGps}
                  </Avviso>
                )}
                <Bottone className="mt-3" onClick={() => void rilevaOra()} disabled={cercaGps}>
                  <LocateFixed /> {cercaGps ? "Ricerca in corso" : "Rileva ora dal GPS"}
                </Bottone>
              </>
            )}
          </Riquadro>

        </div>
      </main>

      {tolta && (
        <div className="px-sicuro pointer-events-none fixed inset-x-0 bottom-[calc(3.75rem+var(--sicuro-basso))] z-20 lg:bottom-0 lg:left-[264px]">
          <div className="flex justify-center p-3">
            <div className="pointer-events-auto flex max-w-full animate-compare items-center gap-1 rounded-md border border-bordo-forte bg-white pl-3 text-sm text-testo shadow-sospeso">
              <span role="status" className="min-w-0 truncate">
                {tolta.misura.nome ? `«${tolta.misura.nome}» eliminata` : "Misura eliminata"}
              </span>
              <button type="button" onClick={rimettiMisura} className="inline-flex min-h-12 shrink-0 items-center rounded-sm px-3 font-semibold text-azione underline underline-offset-2">
                Annulla
              </button>
            </div>
          </div>
        </div>
      )}

      <EditorMisure
        aperto={editor}
        url={foto.url}
        larghezza={vista.larghezza}
        altezza={vista.altezza}
        misure={vista.misure}
        calibrazione={vista.calibrazione}
        vistaAr={vista.vistaAr}
        onChiudi={() => setEditor(false)}
        onSalva={(misure, calibrazione) => {
          setEditor(false);
          setGiro((n) => n + 1);
          void aggiornaProgetto(p.id, conMisure(p, scelta, misure, { valore: calibrazione })).then(() => (scelta ? undefined : aggiornaMiniatura(p.id)));
        }}
      />
      <MappaPosizione
        aperta={mappa}
        posizione={m.posizione}
        originale={m.posizioneOriginale}
        onChiudi={() => setMappa(false)}
        onSalva={(punto) => {
          setMappa(false);
          aggiorna({ meta: { ...m, posizione: punto } });
        }}
      />
    </>
  );
}
