import { Pencil, Plus, Trash2, X } from "lucide-react";
import { useState } from "react";
import { Avviso, Bottone, BottoneIcona, classiCrea, Etichetta, Finestra, Intestazione, Nota, Segmenti } from "@/components/ui";
import { useArchivio } from "@/lib/store";
import type { GruppoFlag } from "@/lib/tipi";
import { nuovoId } from "@/lib/utils";

export function PaginaFlag() {
  const gruppi = useArchivio((s) => s.gruppi);
  const progetti = useArchivio((s) => s.progetti);
  const [inModifica, setInModifica] = useState<GruppoFlag | "nuovo" | null>(null);
  const [daEliminare, setDaEliminare] = useState<GruppoFlag | null>(null);

  const usi = (g: GruppoFlag) => progetti.filter((p) => (p.flag[g.id] ?? []).length > 0).length;

  return (
    <>
      <Intestazione titolo="Flag">
        <button type="button" className={classiCrea} onClick={() => setInModifica("nuovo")}>
          <Plus /> Nuovo menu
        </button>
      </Intestazione>

      <main className="flex-1 p-4 lg:p-6">
        <p className="max-w-[65ch] text-base text-tenue">Qui si creano i menu a tendina. Ogni menu compare nella scheda di tutti i progetti e, con la voce scelta, nel PDF.</p>

        {gruppi.length > 0 && (
          <ul className="mt-4 grid gap-4 lg:grid-cols-2">
            {gruppi.map((g) => {
              const n = usi(g);
              return (
                <li key={g.id} className="scheda animate-compare">
                  <div className="flex items-center gap-2 border-b border-bordo py-2 pr-2 pl-4">
                    <h2 className="min-w-0 flex-1 truncate text-lg font-semibold">{g.nome}</h2>
                    <Nota>{g.multipla ? "Più voci" : "Una voce"}</Nota>
                    <BottoneIcona nome={`Modifica ${g.nome}`} onClick={() => setInModifica(g)}>
                      <Pencil />
                    </BottoneIcona>
                    <BottoneIcona nome={`Elimina ${g.nome}`} onClick={() => setDaEliminare(g)}>
                      <Trash2 />
                    </BottoneIcona>
                  </div>
                  <ul className="px-4 py-2">
                    {g.opzioni.map((o) => (
                      <li key={o} className="border-b border-bordo-tenue py-2 text-base text-testo last:border-0">
                        {o}
                        {g.avvisi?.[o] && <span className="mt-0.5 block text-sm text-tenue">Avviso nel PDF: {g.avvisi[o]}</span>}
                      </li>
                    ))}
                  </ul>
                  <p className="border-t border-bordo px-4 py-2 text-xs text-tenue">{n === 0 ? "Non ancora usato" : n === 1 ? "Usato in 1 progetto" : `Usato in ${n} progetti`}</p>
                </li>
              );
            })}
          </ul>
        )}
      </main>

      {inModifica && <ModuloGruppo key={inModifica === "nuovo" ? "nuovo" : inModifica.id} gruppo={inModifica === "nuovo" ? null : inModifica} onChiudi={() => setInModifica(null)} />}
      {daEliminare && <EliminaGruppo gruppo={daEliminare} usi={usi(daEliminare)} onChiudi={() => setDaEliminare(null)} />}
    </>
  );
}

function ModuloGruppo({ gruppo, onChiudi }: { gruppo: GruppoFlag | null; onChiudi: () => void }) {
  const salvaGruppo = useArchivio((s) => s.salvaGruppo);
  const altri = useArchivio((s) => s.gruppi).filter((g) => g.id !== gruppo?.id);
  const [nome, setNome] = useState(gruppo?.nome ?? "");
  const [multipla, setMultipla] = useState(gruppo?.multipla ?? false);
  const [opzioni, setOpzioni] = useState<{ id: string; testo: string; avviso: string }[]>(() =>
    (gruppo?.opzioni ?? []).map((testo) => ({ id: nuovoId(), testo, avviso: gruppo?.avvisi?.[testo] ?? "" })),
  );
  const [nuova, setNuova] = useState("");
  const [nuovoAvviso, setNuovoAvviso] = useState("");

  const pulite = [...new Set([...opzioni.map((o) => o.testo.trim()), nuova.trim()].filter(Boolean))];
  const doppio = altri.some((g) => g.nome.trim().toLowerCase() === nome.trim().toLowerCase());
  const valido = nome.trim().length > 0 && pulite.length > 0 && !doppio;

  const aggiungi = () => {
    if (!nuova.trim()) return;
    setOpzioni([...opzioni, { id: nuovoId(), testo: nuova.trim(), avviso: nuovoAvviso.trim() }]);
    setNuova("");
    setNuovoAvviso("");
  };

  const salva = () => {
    if (!valido) return;
    // Gli avvisi seguono la voce: se la voce cambia nome, l'avviso resta con lei
    const avvisi: Record<string, string> = {};
    for (const o of [...opzioni, { testo: nuova, avviso: nuovoAvviso }]) {
      const voce = o.testo.trim();
      if (voce && o.avviso.trim() && !avvisi[voce]) avvisi[voce] = o.avviso.trim();
    }
    void salvaGruppo({ id: gruppo?.id ?? nuovoId(), nome: nome.trim(), opzioni: pulite, multipla, ...(Object.keys(avvisi).length ? { avvisi } : {}) });
    onChiudi();
  };

  return (
    <Finestra
      aperta
      onChiudi={onChiudi}
      titolo={gruppo ? "Modifica il menu" : "Nuovo menu a tendina"}
      azioni={
        <>
          <Bottone variante="tenue" onClick={onChiudi}>
            Annulla
          </Bottone>
          <Bottone variante="primario" disabled={!valido} onClick={salva}>
            Salva il menu
          </Bottone>
        </>
      }
    >
      <div className="grid gap-4">
        <Etichetta nome="Nome del menu">
          <input className="campo" data-fuoco placeholder="Es. Stato di conservazione" value={nome} onChange={(e) => setNome(e.target.value)} />
        </Etichetta>
        {doppio && <Avviso>Esiste già un menu con questo nome.</Avviso>}

        <div>
          <span className="mb-1 block text-sm font-medium text-testo-2">Quante voci si possono scegliere</span>
          <Segmenti
            nome="Quante voci si possono scegliere"
            className="flex w-full"
            valore={multipla ? "piu" : "una"}
            onCambia={(v) => setMultipla(v === "piu")}
            voci={[
              { id: "una", nome: "Una sola" },
              { id: "piu", nome: "Più di una" },
            ]}
          />
        </div>

        <fieldset>
          <legend className="mb-1 block text-sm font-medium text-testo-2">Voci</legend>
          <p className="mb-2 text-sm text-tenue">Sotto ogni voce puoi scrivere un avviso, per esempio «Maggiorazione del costo del 100%»: quando la voce è scelta in un progetto, l'avviso compare nel PDF.</p>
          <ul className="grid gap-3">
            {opzioni.map((o, i) => (
              <li key={o.id} className="grid gap-1">
                <div className="flex items-center gap-1">
                  <input className="campo min-w-0 flex-1" aria-label={`Voce ${i + 1}`} value={o.testo} onChange={(e) => setOpzioni(opzioni.map((x) => (x.id === o.id ? { ...x, testo: e.target.value } : x)))} />
                  <BottoneIcona nome={`Togli la voce ${o.testo || i + 1}`} onClick={() => setOpzioni(opzioni.filter((x) => x.id !== o.id))}>
                    <X />
                  </BottoneIcona>
                </div>
                <input
                  className="campo mr-13 min-w-0 text-sm"
                  aria-label={`Avviso nel PDF per la voce ${o.testo || i + 1}`}
                  placeholder="Avviso nel PDF (facoltativo)"
                  value={o.avviso}
                  onChange={(e) => setOpzioni(opzioni.map((x) => (x.id === o.id ? { ...x, avviso: e.target.value } : x)))}
                />
              </li>
            ))}
            <li className="grid gap-1">
              <form
                className="flex items-center gap-2"
                onSubmit={(e) => {
                  e.preventDefault();
                  aggiungi();
                }}
              >
                <input className="campo min-w-0 flex-1" aria-label="Nuova voce" placeholder={opzioni.length ? "Altra voce" : "Prima voce, es. Buono"} value={nuova} onChange={(e) => setNuova(e.target.value)} enterKeyHint="done" />
                <Bottone type="submit" disabled={!nuova.trim()}>
                  <Plus /> Aggiungi
                </Bottone>
              </form>
              {nuova.trim() && (
                <input className="campo min-w-0 text-sm" aria-label="Avviso nel PDF per la nuova voce" placeholder="Avviso nel PDF (facoltativo)" value={nuovoAvviso} onChange={(e) => setNuovoAvviso(e.target.value)} />
              )}
            </li>
          </ul>
        </fieldset>
      </div>
    </Finestra>
  );
}

function EliminaGruppo({ gruppo, usi, onChiudi }: { gruppo: GruppoFlag; usi: number; onChiudi: () => void }) {
  const eliminaGruppo = useArchivio((s) => s.eliminaGruppo);
  return (
    <Finestra
      aperta
      onChiudi={onChiudi}
      titolo="Eliminare il menu?"
      azioni={
        <>
          <Bottone variante="tenue" onClick={onChiudi}>
            Annulla
          </Bottone>
          <Bottone
            variante="pericolo"
            onClick={() => {
              void eliminaGruppo(gruppo.id);
              onChiudi();
            }}
          >
            <Trash2 /> Elimina
          </Bottone>
        </>
      }
    >
      <p className="text-base text-testo-2">
        "{gruppo.nome}" sparisce dalle schede e dai PDF.{usi > 0 ? ` ${usi === 1 ? "Un progetto ha" : `${usi} progetti hanno`} una voce scelta in questo menu: non comparirà più.` : ""}
      </p>
    </Finestra>
  );
}
