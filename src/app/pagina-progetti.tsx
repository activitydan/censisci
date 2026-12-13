import { Camera, Copy, FileText, LayoutGrid, List, MoreVertical, Pencil, Search, SquarePen, Trash2 } from "lucide-react";
import { useMemo, useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { Bottone, BottoneIcona, classiCrea, Etichetta, Finestra, Intestazione } from "@/components/ui";
import { scriviMisura, tempoFa } from "@/lib/formato";
import { useArchivio } from "@/lib/store";
import type { Progetto } from "@/lib/tipi";
import { cn } from "@/lib/utils";

type Ordine = "modificato" | "scattata" | "titolo";

const ORDINI: { id: Ordine; nome: string }[] = [
  { id: "modificato", nome: "Ultima modifica" },
  { id: "scattata", nome: "Data dello scatto" },
  { id: "titolo", nome: "Nome" },
];

export function PaginaProgetti() {
  const progetti = useArchivio((s) => s.progetti);
  const vista = useArchivio((s) => s.impostazioni.vista);
  const salvaImpostazioni = useArchivio((s) => s.salvaImpostazioni);
  const [cerca, setCerca] = useState("");
  const [ordine, setOrdine] = useState<Ordine>("modificato");
  const [azioni, setAzioni] = useState<Progetto | null>(null);
  const [daRinominare, setDaRinominare] = useState<Progetto | null>(null);
  const [daEliminare, setDaEliminare] = useState<Progetto | null>(null);

  const visibili = useMemo(() => {
    const chiave = cerca.trim().toLowerCase();
    const filtrati = chiave
      ? progetti.filter((p) => [p.titolo, p.codice, p.luogo, p.note, ...Object.values(p.flag).flat()].some((t) => t.toLowerCase().includes(chiave)))
      : [...progetti];
    return filtrati.sort((a, b) =>
      ordine === "titolo" ? a.titolo.localeCompare(b.titolo, "it") : ordine === "scattata" ? b.meta.scattata.localeCompare(a.meta.scattata) : b.modificato.localeCompare(a.modificato),
    );
  }, [progetti, cerca, ordine]);

  return (
    <>
      <Intestazione titolo="Progetti">
        <Link to="/scatta" className={classiCrea}>
          <Camera /> Nuovo censimento
        </Link>
      </Intestazione>

      <main className="flex-1 p-4 lg:p-6">
        {progetti.length === 0 ? (
          <div className="mx-auto max-w-sm py-16 text-center">
            <h2 className="text-lg font-semibold">Nessun progetto</h2>
            <p className="mt-2 text-base text-tenue">Scatta la prima foto: misuri l'oggetto, scegli i flag, controlli la posizione e ottieni la scheda in PDF.</p>
          </div>
        ) : (
          <>
            <div className="flex flex-wrap items-center gap-2">
              <div className="relative min-w-0 flex-[1_1_14rem]">
                <Search className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-tenue" />
                <input className="campo pl-9" type="search" aria-label="Cerca tra i progetti" placeholder="Nome, codice, luogo, flag" value={cerca} onChange={(e) => setCerca(e.target.value)} />
              </div>
              <select className="campo w-auto flex-none" aria-label="Ordina per" value={ordine} onChange={(e) => setOrdine(e.target.value as Ordine)}>
                {ORDINI.map((o) => (
                  <option key={o.id} value={o.id}>
                    {o.nome}
                  </option>
                ))}
              </select>
              <div role="group" aria-label="Vista" className="inline-flex rounded-md border border-bordo-forte">
                {(["griglia", "elenco"] as const).map((v, i) => (
                  <button
                    key={v}
                    type="button"
                    aria-label={v === "griglia" ? "Vista a griglia" : "Vista a elenco"}
                    aria-pressed={vista === v}
                    onClick={() => void salvaImpostazioni({ vista: v })}
                    className={cn(
                      "inline-flex size-9 items-center justify-center transition-colors duration-150 pointer-coarse:size-12",
                      i === 0 ? "rounded-l-[4px]" : "rounded-r-[4px] border-l border-bordo-forte",
                      vista === v ? "bg-selezione text-azione" : "text-testo-2 hover:bg-fondo-2",
                    )}
                  >
                    {v === "griglia" ? <LayoutGrid className="size-[18px]" /> : <List className="size-[18px]" />}
                  </button>
                ))}
              </div>
            </div>

            <p className="cifre mt-3 text-xs text-tenue" aria-live="polite">
              {visibili.length === progetti.length ? `${progetti.length} ${progetti.length === 1 ? "progetto" : "progetti"}` : `${visibili.length} di ${progetti.length}`}
            </p>

            {visibili.length === 0 ? (
              <p className="py-12 text-center text-base text-tenue">Nessun progetto corrisponde a "{cerca}".</p>
            ) : vista === "griglia" ? (
              <ul className="mt-3 grid grid-cols-2 gap-3 sm:grid-cols-[repeat(auto-fill,minmax(13.5rem,1fr))] sm:gap-4">
                {visibili.map((p) => (
                  <li key={p.id} className="scheda relative animate-compare overflow-hidden">
                    <Link to={`/progetto/${p.id}/pdf`} className="block transition-colors duration-150 hover:bg-fondo-2 focus-visible:outline-offset-[-2px]">
                      <div className="aspect-[4/3] border-b border-bordo bg-fondo-3">
                        <img src={p.miniatura} alt="" loading="lazy" className="size-full object-cover" />
                      </div>
                      <div className="flex items-start gap-2 py-2.5 pr-12 pl-3">
                        <FileText className="mt-0.5 size-4 shrink-0 text-tenue" />
                        <div className="min-w-0">
                          {/* Nella griglia la colonna è stretta: il titolo va su due righe invece di troncarsi subito */}
                          <h2 className="line-clamp-2 text-sm font-semibold break-words">{p.titolo}</h2>
                          <p className="truncate text-xs text-tenue first-letter:uppercase">{tempoFa(p.modificato)}</p>
                        </div>
                      </div>
                    </Link>
                    <BottoneIcona nome={`Azioni per ${p.titolo}`} onClick={() => setAzioni(p)} className="absolute right-0.5 bottom-1">
                      <MoreVertical />
                    </BottoneIcona>
                  </li>
                ))}
              </ul>
            ) : (
              <ul className="scheda mt-3 overflow-hidden">
                {visibili.map((p) => (
                  <li key={p.id} className="relative border-b border-bordo-tenue last:border-0">
                    <Link to={`/progetto/${p.id}/pdf`} className="flex items-center gap-3 py-2.5 pr-14 pl-3 transition-colors duration-150 hover:bg-fondo-2 focus-visible:outline-offset-[-2px]">
                      <img src={p.miniatura} alt="" loading="lazy" className="size-12 shrink-0 rounded-sm border border-bordo object-cover" />
                      <div className="min-w-0 flex-1">
                        <h2 className="truncate text-sm font-semibold">{p.titolo}</h2>
                        <p className="truncate text-xs text-tenue">
                          {p.codice}
                          {p.luogo ? ` · ${p.luogo}` : ""} · modificato {tempoFa(p.modificato)}
                        </p>
                      </div>
                      {p.misure.length > 0 && <span className="cifre hidden shrink-0 text-sm text-testo-2 sm:block">{p.misure.map((m) => scriviMisura(m)).join(" × ")}</span>}
                    </Link>
                    <BottoneIcona nome={`Azioni per ${p.titolo}`} onClick={() => setAzioni(p)} className="absolute top-1/2 right-1 -translate-y-1/2">
                      <MoreVertical />
                    </BottoneIcona>
                  </li>
                ))}
              </ul>
            )}
          </>
        )}
      </main>

      <MenuAzioni progetto={azioni} onChiudi={() => setAzioni(null)} onRinomina={setDaRinominare} onElimina={setDaEliminare} />
      <Rinomina progetto={daRinominare} onChiudi={() => setDaRinominare(null)} />
      <Elimina progetto={daEliminare} onChiudi={() => setDaEliminare(null)} />
    </>
  );
}

function MenuAzioni({ progetto, onChiudi, onRinomina, onElimina }: { progetto: Progetto | null; onChiudi: () => void; onRinomina: (p: Progetto) => void; onElimina: (p: Progetto) => void }) {
  const naviga = useNavigate();
  const duplica = useArchivio((s) => s.duplicaProgetto);
  if (!progetto) return null;
  const p = progetto;
  const voce = "flex min-h-12 w-full items-center gap-3 px-4 text-left text-base text-testo transition-colors duration-150 hover:bg-fondo-2 [&_svg]:size-[18px] [&_svg]:text-tenue";
  const poi = (azione: () => void) => () => {
    onChiudi();
    azione();
  };
  return (
    <Finestra aperta onChiudi={onChiudi} titolo={p.titolo}>
      <ul className="-m-4 py-1">
        <li>
          <button type="button" className={voce} onClick={poi(() => naviga(`/progetto/${p.id}/pdf`))}>
            <FileText /> Apri il PDF
          </button>
        </li>
        <li>
          <button type="button" className={voce} onClick={poi(() => naviga(`/progetto/${p.id}`))}>
            <SquarePen /> Modifica i dati
          </button>
        </li>
        <li>
          <button type="button" className={voce} onClick={poi(() => onRinomina(p))}>
            <Pencil /> Rinomina
          </button>
        </li>
        <li>
          <button type="button" className={voce} onClick={poi(() => void duplica(p.id))}>
            <Copy /> Duplica
          </button>
        </li>
        <li className="border-t border-bordo-tenue">
          <button type="button" className={cn(voce, "text-errore-700 [&_svg]:text-errore-700")} onClick={poi(() => onElimina(p))}>
            <Trash2 /> Elimina
          </button>
        </li>
      </ul>
    </Finestra>
  );
}

function Rinomina({ progetto, onChiudi }: { progetto: Progetto | null; onChiudi: () => void }) {
  return progetto ? <ModuloRinomina key={progetto.id} progetto={progetto} onChiudi={onChiudi} /> : null;
}

function ModuloRinomina({ progetto, onChiudi }: { progetto: Progetto; onChiudi: () => void }) {
  const aggiorna = useArchivio((s) => s.aggiornaProgetto);
  const [nome, setNome] = useState(progetto.titolo);
  const salva = () => {
    if (!nome.trim()) return;
    void aggiorna(progetto.id, { titolo: nome.trim() });
    onChiudi();
  };
  return (
    <Finestra
      aperta
      onChiudi={onChiudi}
      titolo="Rinomina il progetto"
      azioni={
        <>
          <Bottone variante="tenue" onClick={onChiudi}>
            Annulla
          </Bottone>
          <Bottone variante="primario" disabled={!nome.trim()} onClick={salva}>
            Salva
          </Bottone>
        </>
      }
    >
      <form
        onSubmit={(e) => {
          e.preventDefault();
          salva();
        }}
      >
        <Etichetta nome="Nome">
          <input className="campo" data-fuoco value={nome} onChange={(e) => setNome(e.target.value)} />
        </Etichetta>
      </form>
    </Finestra>
  );
}

function Elimina({ progetto, onChiudi }: { progetto: Progetto | null; onChiudi: () => void }) {
  const elimina = useArchivio((s) => s.eliminaProgetto);
  if (!progetto) return null;
  return (
    <Finestra
      aperta
      onChiudi={onChiudi}
      titolo="Eliminare il progetto?"
      azioni={
        <>
          <Bottone variante="tenue" onClick={onChiudi}>
            Annulla
          </Bottone>
          <Bottone
            variante="pericolo"
            onClick={() => {
              void elimina(progetto.id);
              onChiudi();
            }}
          >
            <Trash2 /> Elimina
          </Bottone>
        </>
      }
    >
      <p className="text-base text-testo-2">
        "{progetto.titolo}" ({progetto.codice}) viene tolto dal telefono con la sua foto. Non si può recuperare.
      </p>
    </Finestra>
  );
}
