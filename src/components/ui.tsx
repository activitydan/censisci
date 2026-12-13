import { ArrowLeft, Check, ChevronDown, X } from "lucide-react";
import { useEffect, useId, useRef, useState, type ButtonHTMLAttributes, type ReactNode } from "react";
import { Link } from "react-router-dom";
import { cn } from "@/lib/utils";

type Variante = "primario" | "secondario" | "tenue" | "pericolo";

const VARIANTI: Record<Variante, string> = {
  primario: "bg-azione text-white hover:bg-azione-forte",
  secondario: "border border-bordo-forte bg-white text-testo-2 hover:bg-fondo-2 hover:text-testo",
  tenue: "text-testo-2 hover:bg-fondo-3 hover:text-testo",
  pericolo: "border border-bordo-forte bg-white text-errore-700 hover:bg-errore-50",
};

const BASE_BOTTONE =
  "inline-flex h-9 items-center justify-center gap-2 rounded-md px-3 text-sm font-medium whitespace-nowrap transition-colors duration-150 disabled:pointer-events-none disabled:opacity-50 pointer-coarse:h-12 [&_svg]:size-4 [&_svg]:shrink-0";

export function Bottone({
  variante = "secondario",
  className,
  children,
  ...props
}: ButtonHTMLAttributes<HTMLButtonElement> & { variante?: Variante; children: ReactNode }) {
  return (
    <button type="button" className={cn(BASE_BOTTONE, VARIANTI[variante], className)} {...props}>
      {children}
    </button>
  );
}

/**
 * I due tasti che creano qualcosa di nuovo, in alto nella pagina (censimento, menu): solo la scritta,
 * nera e marcata, con un'ombra leggera sotto. Niente riquadro: lo ha chiesto Dan.
 */
export const classiCrea =
  "-mr-2 inline-flex h-10 items-center justify-center gap-1.5 rounded-md px-2 text-base font-semibold whitespace-nowrap text-testo transition-[opacity,scale] duration-150 [text-shadow:0_1px_2px_color-mix(in_srgb,var(--color-testo)_32%,transparent)] hover:opacity-75 active:scale-[0.97] active:opacity-60 pointer-coarse:h-12 [&_svg]:size-[18px] [&_svg]:shrink-0 [&_svg]:[filter:drop-shadow(0_1px_1.5px_color-mix(in_srgb,var(--color-testo)_32%,transparent))]";

export function classiBottone(variante: Variante = "secondario", className?: string) {
  return cn(BASE_BOTTONE, VARIANTI[variante], className);
}

/** Pulsante con la sola icona: il nome si legge con il lettore di schermo e al passaggio. */
export function BottoneIcona({
  nome,
  variante = "tenue",
  className,
  children,
  ...props
}: ButtonHTMLAttributes<HTMLButtonElement> & { nome: string; variante?: Variante; children: ReactNode }) {
  return (
    <button
      type="button"
      aria-label={nome}
      title={nome}
      className={cn(
        "inline-flex size-9 shrink-0 items-center justify-center rounded-md transition-colors duration-150 disabled:pointer-events-none disabled:opacity-50 pointer-coarse:size-12 [&_svg]:size-[18px]",
        VARIANTI[variante],
        className,
      )}
      {...props}
    >
      {children}
    </button>
  );
}

/** Nota breve senza colore: "AR", "A mano". */
export function Nota({ children, className }: { children: ReactNode; className?: string }) {
  return (
    <span className={cn("inline-flex h-[22px] items-center rounded-sm border border-bordo-forte px-1.5 text-xs font-medium whitespace-nowrap text-testo-2", className)}>
      {children}
    </span>
  );
}

/** Scelta tra poche voci, una sola accesa. */
export function Segmenti<T extends string>({
  voci,
  valore,
  onCambia,
  nome,
  className,
}: {
  /** `spenta`: la voce si vede ma non si può scegliere. */
  voci: { id: T; nome: string; spenta?: boolean }[];
  valore: T;
  onCambia: (v: T) => void;
  nome: string;
  className?: string;
}) {
  return (
    <div role="group" aria-label={nome} className={cn("inline-flex rounded-md border border-bordo-forte bg-white", className)}>
      {voci.map((v, i) => (
        <button
          key={v.id}
          type="button"
          aria-pressed={v.id === valore}
          disabled={v.spenta}
          onClick={() => onCambia(v.id)}
          className={cn(
            "h-9 flex-1 px-3 text-sm font-medium whitespace-nowrap transition-colors duration-150 disabled:pointer-events-none disabled:text-spento pointer-coarse:h-12",
            i > 0 && "border-l border-bordo-forte",
            i === 0 && "rounded-l-[4px]",
            i === voci.length - 1 && "rounded-r-[4px]",
            v.id === valore ? "bg-selezione text-azione" : "text-testo-2 hover:bg-fondo-2",
          )}
        >
          {v.nome}
        </button>
      ))}
    </div>
  );
}

/** Intestazione di pagina: titolo, eventuale ritorno, azioni a destra. */
export function Intestazione({ titolo, indietro, sotto, children }: { titolo: string; indietro?: string; sotto?: string; children?: ReactNode }) {
  return (
    <header className="pt-sicuro sticky top-0 z-20 border-b border-bordo bg-white">
      <div className="flex h-16 items-center gap-2 px-4 lg:px-6">
        {indietro && (
          <Link
            to={indietro}
            aria-label="Indietro"
            className="-ml-2 inline-flex size-11 shrink-0 items-center justify-center rounded-md text-testo-2 pointer-coarse:size-12 transition-colors duration-150 hover:bg-fondo-3 hover:text-testo"
          >
            <ArrowLeft className="size-5" />
          </Link>
        )}
        <div className="min-w-0 flex-1">
          <h1 className="truncate text-xl font-semibold">{titolo}</h1>
          {sotto && <p className="truncate text-xs text-tenue">{sotto}</p>}
        </div>
        {children}
      </div>
    </header>
  );
}

/** Nome del campo sopra, controllo sotto. */
export function Etichetta({ nome, nota, children, className }: { nome: string; nota?: string; children: ReactNode; className?: string }) {
  return (
    <label className={cn("block", className)}>
      <span className="mb-1 block text-sm font-medium text-testo-2">{nome}</span>
      {children}
      {nota && <span className="mt-1 block text-xs text-tenue">{nota}</span>}
    </label>
  );
}

/**
 * Finestra modale: sul telefono sale dal basso, su schermo grande sta al centro.
 * Usa <dialog>, così fuoco, Esc e sfondo inerte li gestisce il browser.
 */
export function Finestra({
  aperta,
  onChiudi,
  titolo,
  children,
  azioni,
  pieno = false,
}: {
  aperta: boolean;
  onChiudi: () => void;
  titolo: string;
  children: ReactNode;
  azioni?: ReactNode;
  pieno?: boolean;
}) {
  const ref = useRef<HTMLDialogElement>(null);
  const idTitolo = useId();

  useEffect(() => {
    const d = ref.current;
    if (!d) return;
    if (aperta && !d.open) {
      d.showModal();
      // Il browser mette il fuoco sul primo pulsante: se c'è un campo da compilare, va lì
      d.querySelector<HTMLElement>("[data-fuoco]")?.focus();
    }
    if (!aperta && d.open) d.close();
  }, [aperta]);

  if (!aperta) return null;

  return (
    <dialog
      ref={ref}
      aria-labelledby={idTitolo}
      onCancel={(e) => {
        e.preventDefault();
        onChiudi();
      }}
      onClick={(e) => {
        if (e.target === ref.current) onChiudi();
      }}
      className={cn(
        "m-0 max-h-none max-w-none bg-white p-0 text-testo backdrop:bg-velo",
        pieno
          ? "fixed inset-0 h-dvh w-screen"
          : "fixed inset-x-0 top-auto bottom-0 w-full animate-sale rounded-t-lg shadow-finestra sm:inset-0 sm:m-auto sm:h-fit sm:w-[26rem] sm:animate-compare sm:rounded-lg",
      )}
    >
      {/* Il margine in basso e ai lati sta qui: vale per ogni finestra, con o senza pulsanti in fondo */}
      <div className={cn("pb-sicuro px-sicuro flex flex-col", pieno ? "h-dvh" : "max-h-[88dvh]")}>
        <div className={cn("flex shrink-0 items-center gap-2 border-b border-bordo px-4", pieno ? "pt-sicuro" : "")}>
          <h2 id={idTitolo} className="min-w-0 flex-1 truncate py-4 text-lg font-semibold">
            {titolo}
          </h2>
          <BottoneIcona nome="Chiudi" onClick={onChiudi} className="-mr-2">
            <X />
          </BottoneIcona>
        </div>
        <div className={cn("min-h-0 flex-1 overflow-y-auto", pieno ? "" : "p-4")}>{children}</div>
        {azioni && <div className="flex shrink-0 flex-wrap justify-end gap-2 border-t border-bordo p-4">{azioni}</div>}
      </div>
    </dialog>
  );
}

/** Menu a tendina con più voci spuntabili: il pulsante mostra le scelte, l'elenco si apre in una finestra. */
export function TendinaMultipla({ nome, opzioni, valore, onCambia }: { nome: string; opzioni: string[]; valore: string[]; onCambia: (v: string[]) => void }) {
  const [aperta, setAperta] = useState(false);
  const tutte = [...opzioni, ...valore.filter((v) => !opzioni.includes(v))];
  const cambia = (voce: string) => onCambia(valore.includes(voce) ? valore.filter((v) => v !== voce) : tutte.filter((v) => v === voce || valore.includes(v)));

  return (
    <>
      <button type="button" aria-haspopup="dialog" onClick={() => setAperta(true)} className="campo flex items-center gap-2 text-left">
        <span className={cn("min-w-0 flex-1 truncate", valore.length === 0 && "text-tenue")}>{valore.length ? valore.join(", ") : "Nessuna voce"}</span>
        <ChevronDown className="size-4 shrink-0 text-tenue" />
      </button>
      <Finestra aperta={aperta} onChiudi={() => setAperta(false)} titolo={nome} azioni={<Bottone variante="primario" onClick={() => setAperta(false)}>Fatto</Bottone>}>
        <ul className="-m-4">
          {tutte.map((voce) => {
            const scelta = valore.includes(voce);
            return (
              <li key={voce} className="border-b border-bordo-tenue last:border-0">
                <button
                  type="button"
                  role="checkbox"
                  aria-checked={scelta}
                  onClick={() => cambia(voce)}
                  className={cn("flex min-h-12 w-full items-center gap-3 px-4 py-2 text-left text-base transition-colors duration-150 hover:bg-fondo-2", scelta && "bg-selezione hover:bg-selezione")}
                >
                  <span className={cn("flex size-5 shrink-0 items-center justify-center rounded-sm border", scelta ? "border-azione bg-azione text-white" : "border-bordo-forte bg-white")}>
                    {scelta && <Check className="size-3.5" strokeWidth={3} />}
                  </span>
                  <span className="min-w-0 flex-1 break-words">{voce}</span>
                </button>
              </li>
            );
          })}
        </ul>
      </Finestra>
    </>
  );
}

/** Messaggio di avviso dentro la pagina: ocra se chiede un'azione, rosso se qualcosa non è riuscito. */
export function Avviso({ tono = "attenzione", children, className }: { tono?: "attenzione" | "errore" | "neutro"; children: ReactNode; className?: string }) {
  return (
    <div
      role={tono === "errore" ? "alert" : "status"}
      className={cn(
        "rounded-md px-3 py-2 text-sm",
        tono === "attenzione" && "bg-attenzione-50 text-attenzione-700",
        tono === "errore" && "bg-errore-50 text-errore-700",
        tono === "neutro" && "bg-fondo-2 text-testo-2",
        className,
      )}
    >
      {children}
    </div>
  );
}

/**
 * Campo che salva da solo: tiene il testo mentre si scrive e lo consegna dopo una breve pausa,
 * oppure quando la pagina si chiude.
 */
export function CampoLento({
  valore,
  onSalva,
  righe,
  className,
  ...props
}: {
  valore: string;
  onSalva: (v: string) => void;
  righe?: number;
  className?: string;
  placeholder?: string;
  inputMode?: "text" | "decimal";
  list?: string;
  "aria-label"?: string;
  autoComplete?: string;
}) {
  const [testo, setTesto] = useState(valore);
  const timer = useRef<number | undefined>(undefined);
  const inAttesa = useRef<string | null>(null);
  const salva = useRef(onSalva);
  useEffect(() => {
    salva.current = onSalva;
  });
  useEffect(
    () => () => {
      window.clearTimeout(timer.current);
      if (inAttesa.current !== null) salva.current(inAttesa.current);
    },
    [],
  );

  const cambia = (v: string) => {
    setTesto(v);
    inAttesa.current = v;
    window.clearTimeout(timer.current);
    timer.current = window.setTimeout(() => {
      inAttesa.current = null;
      salva.current(v);
    }, 400);
  };

  return righe ? (
    <textarea className={cn("campo", className)} rows={righe} value={testo} onChange={(e) => cambia(e.target.value)} {...props} />
  ) : (
    <input className={cn("campo", className)} value={testo} onChange={(e) => cambia(e.target.value)} {...props} />
  );
}
