import { useEffect, useState, type ReactNode } from "react";
import { CampoLento, Etichetta, Intestazione } from "@/components/ui";
import { arDisponibile } from "@/lib/ar";
import { nativo } from "@/lib/nativo";
import { formatoPeso } from "@/lib/formato";
import { gpsDisponibile } from "@/lib/posizione";
import { useArchivio } from "@/lib/store";

function Riga({ nome, children }: { nome: string; children: ReactNode }) {
  return (
    <div className="flex items-baseline justify-between gap-4 border-b border-bordo-tenue py-2 last:border-0">
      <dt className="text-sm text-tenue">{nome}</dt>
      <dd className="text-right text-sm text-testo">{children}</dd>
    </div>
  );
}

export function PaginaImpostazioni() {
  const impostazioni = useArchivio((s) => s.impostazioni);
  const salva = useArchivio((s) => s.salvaImpostazioni);
  const progetti = useArchivio((s) => s.progetti.length);
  const [ar, setAr] = useState<boolean | null>(null);
  const [spazio, setSpazio] = useState<number | null>(null);

  useEffect(() => {
    void arDisponibile().then(setAr);
    void navigator.storage?.estimate?.().then((s) => setSpazio(s.usage ?? null));
  }, []);

  const fotocamera = !!navigator.mediaDevices?.getUserMedia;

  return (
    <>
      <Intestazione titolo="Impostazioni" />
      <main className="grid flex-1 content-start items-start gap-4 p-4 lg:grid-cols-2 lg:p-6">
        <section className="scheda">
          <h2 className="border-b border-bordo px-4 py-3 text-lg font-semibold">Intestazione del PDF</h2>
          <div className="grid gap-3 p-4">
            <Etichetta nome="Ente o ufficio" nota="Compare in alto in ogni scheda.">
              <CampoLento valore={impostazioni.ente} onSalva={(v) => void salva({ ente: v.trim() })} placeholder="Es. Comune di Ragusa · Ufficio tributi" autoComplete="organization" />
            </Etichetta>
            <Etichetta nome="Riga sotto l'ente" nota="Scritta piccola sotto il nome dell'ente, nella fascia in alto del PDF.">
              <CampoLento valore={impostazioni.sottoEnte ?? ""} onSalva={(v) => void salva({ sottoEnte: v.trim() })} placeholder="Es. Servizi per le entrate e il territorio degli Enti locali" autoComplete="off" />
            </Etichetta>
            <Etichetta nome="Nome della scheda" nota="In alto a destra nel PDF, prima del codice. Se resta vuoto: Scheda di censimento.">
              <CampoLento valore={impostazioni.tipoScheda ?? ""} onSalva={(v) => void salva({ tipoScheda: v.trim() })} placeholder="Es. Scheda oggetto CUP" autoComplete="off" />
            </Etichetta>
            <Etichetta nome="Rilevatore" nota="Compare nella tabella dei dati di ogni scheda.">
              <CampoLento valore={impostazioni.operatore} onSalva={(v) => void salva({ operatore: v.trim() })} placeholder="Nome e cognome" autoComplete="name" />
            </Etichetta>
          </div>
        </section>

        <section className="scheda">
          <h2 className="border-b border-bordo px-4 py-3 text-lg font-semibold">Questo dispositivo</h2>
          <div className="p-4">
            <dl className="-my-2">
              <Riga nome="Fotocamera nell'app">{fotocamera ? "Disponibile" : nativo ? "Non disponibile" : "Non disponibile: serve https"}</Riga>
              <Riga nome="Misuratore AR">{ar === null ? "Verifica in corso" : ar ? "Disponibile" : "Non disponibile"}</Riga>
              <Riga nome="Misura con riferimento">Disponibile</Riga>
              <Riga nome="GPS">{gpsDisponibile() ? "Disponibile" : "Non disponibile"}</Riga>
            </dl>
            <p className="mt-4 text-sm text-tenue">
              {nativo
                ? "Il misuratore AR funziona sui telefoni che hanno i Servizi Google Play per AR: se mancano, il telefono propone di installarli alla prima misura. Sugli altri l'oggetto si misura sulla foto con un riferimento di lunghezza nota."
                : "Il misuratore AR funziona sui telefoni Android con i servizi Google Play per la realtà aumentata, aperti con Chrome. Sugli altri, iPhone compresi, l'oggetto si misura sulla foto con un riferimento di lunghezza nota."}
            </p>
          </div>
        </section>

        <section className="scheda">
          <h2 className="border-b border-bordo px-4 py-3 text-lg font-semibold">Archivio</h2>
          <div className="p-4">
            <dl className="-my-2">
              <Riga nome="Progetti salvati">
                <span className="cifre">{progetti}</span>
              </Riga>
              {spazio !== null && (
                <Riga nome="Spazio occupato">
                  <span className="cifre">{formatoPeso(spazio)}</span>
                </Riga>
              )}
            </dl>
            <p className="mt-4 text-sm text-tenue">
              {nativo
                ? "I progetti sono salvati solo su questo telefono, dentro l'app. Se disinstalli l'app o ne cancelli i dati si perdono: scarica i PDF che vuoi conservare."
                : "I progetti sono salvati solo su questo dispositivo, in questo browser. Se cancelli i dati del browser si perdono: scarica i PDF che vuoi conservare."}
            </p>
          </div>
        </section>
      </main>
    </>
  );
}
