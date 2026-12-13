import { FolderOpen, ListChecks, Settings, type LucideIcon } from "lucide-react";
import { NavLink, Outlet } from "react-router-dom";
import { cn } from "@/lib/utils";

const VOCI: { a: string; nome: string; icona: LucideIcon; fine?: boolean }[] = [
  { a: "/", nome: "Progetti", icona: FolderOpen, fine: true },
  { a: "/flag", nome: "Flag", icona: ListChecks },
  { a: "/impostazioni", nome: "Impostazioni", icona: Settings },
];

export function Marchio({ className }: { className?: string }) {
  return (
    <span className={cn("inline-flex items-center gap-2.5 text-lg font-semibold text-testo", className)}>
      <img src="/favicon.svg" alt="" className="size-7 rounded-md" />
      Censisci
    </span>
  );
}

/** Guscio dell'app: barra laterale su schermo grande, barra in basso sul telefono. */
export function Guscio() {
  return (
    <div className="px-sicuro flex min-h-dvh">
      <aside className="sticky top-0 hidden h-dvh w-[264px] shrink-0 flex-col border-r border-bordo bg-white lg:flex">
        <div className="flex h-16 items-center px-5">
          <Marchio />
        </div>
        <nav aria-label="Pagine dell'app" className="flex flex-col gap-1 px-3 py-2">
          {VOCI.map((v) => (
            <NavLink
              key={v.a}
              to={v.a}
              end={v.fine}
              className={({ isActive }) =>
                cn(
                  "flex h-10 items-center gap-3 rounded-md px-3 text-base font-medium transition-colors duration-150",
                  isActive ? "bg-fondo-3 font-semibold text-testo" : "text-testo-2 hover:bg-fondo-2 hover:text-testo",
                )
              }
            >
              <v.icona className="size-[18px]" />
              {v.nome}
            </NavLink>
          ))}
        </nav>
        <p className="mt-auto px-5 py-4 text-xs text-tenue">I dati restano su questo dispositivo.</p>
      </aside>

      <div className="flex min-w-0 flex-1 flex-col pb-[calc(3.75rem+var(--sicuro-basso))] lg:pb-0">
        <Outlet />
      </div>

      <nav aria-label="Pagine dell'app" className="pb-sicuro px-sicuro fixed inset-x-0 bottom-0 z-30 border-t border-bordo bg-white lg:hidden">
        <ul className="flex h-[3.75rem]">
          {VOCI.map((v) => (
            <li key={v.a} className="flex-1">
              <NavLink
                to={v.a}
                end={v.fine}
                className={({ isActive }) =>
                  cn(
                    "flex h-full flex-col items-center justify-center gap-1 text-2xs font-medium transition-colors duration-150",
                    isActive ? "font-semibold text-azione" : "text-tenue hover:text-testo",
                  )
                }
              >
                {({ isActive }) => (
                  <>
                    <v.icona className="size-[22px]" strokeWidth={isActive ? 2.25 : 1.75} />
                    {v.nome}
                  </>
                )}
              </NavLink>
            </li>
          ))}
        </ul>
      </nav>
    </div>
  );
}
