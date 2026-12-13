import { dispositivoNativo, nativo } from "./nativo";

/** Nome del telefono e del browser, per i metadati della foto. */
type DatiAgente = {
  getHighEntropyValues?: (voci: string[]) => Promise<{ model?: string; platform?: string; platformVersion?: string }>;
  brands?: { brand: string; version: string }[];
  platform?: string;
};

function browserDaAgente(ua: string) {
  const prova = (re: RegExp, nome: string) => {
    const m = ua.match(re);
    return m ? `${nome} ${m[1]}` : null;
  };
  return (
    prova(/EdgA?\/(\d+)/, "Edge") ??
    prova(/SamsungBrowser\/(\d+)/, "Samsung Internet") ??
    prova(/CriOS\/(\d+)/, "Chrome") ??
    prova(/FxiOS\/(\d+)/, "Firefox") ??
    prova(/Firefox\/(\d+)/, "Firefox") ??
    prova(/Chrome\/(\d+)/, "Chrome") ??
    prova(/Version\/(\d+(?:\.\d+)?).*Safari/, "Safari") ??
    "Browser non riconosciuto"
  );
}

export async function descriviDispositivo(): Promise<{ dispositivo: string; browser: string }> {
  if (nativo) {
    try {
      return await dispositivoNativo();
    } catch {
      /* si ripiega sulla stringa del browser */
    }
  }
  const ua = navigator.userAgent;
  const browser = browserDaAgente(ua);
  const agente = (navigator as Navigator & { userAgentData?: DatiAgente }).userAgentData;

  if (agente?.getHighEntropyValues) {
    try {
      const d = await agente.getHighEntropyValues(["model", "platform", "platformVersion"]);
      const sistema = d.platform === "Android" ? `Android ${(d.platformVersion ?? "").split(".")[0]}`.trim() : (d.platform ?? "");
      const nome = [d.model, sistema].filter(Boolean).join(" · ");
      if (nome) return { dispositivo: nome, browser };
    } catch {
      /* si ripiega sulla stringa del browser */
    }
  }

  const ios = ua.match(/(iPhone|iPad).*?OS (\d+)[_.](\d+)/);
  if (ios) return { dispositivo: `${ios[1]} · iOS ${ios[2]}.${ios[3]}`, browser };
  const android = ua.match(/Android (\d+(?:\.\d+)?)(?:; ([^;)]+?))?(?: Build|\))/);
  if (android) {
    const modello = android[2] && android[2] !== "K" ? android[2].trim() : "";
    return { dispositivo: [modello, `Android ${android[1]}`].filter(Boolean).join(" · "), browser };
  }
  if (/Windows/.test(ua)) return { dispositivo: "Computer Windows", browser };
  if (/Mac OS X/.test(ua)) return { dispositivo: "Mac", browser };
  return { dispositivo: "Dispositivo non riconosciuto", browser };
}

/** Direzione in cui punta il telefono, dalla bussola. Su iPhone il browser non la dà senza un permesso a parte. */
let direzione: number | null = null;
let inAscolto = false;

type EventoBussola = DeviceOrientationEvent & { webkitCompassHeading?: number };

function suOrientamento(e: Event) {
  const evento = e as EventoBussola;
  if (typeof evento.webkitCompassHeading === "number") direzione = evento.webkitCompassHeading;
  else if (evento.absolute && typeof evento.alpha === "number") direzione = (360 - evento.alpha) % 360;
}

export function avviaBussola() {
  if (inAscolto || typeof window === "undefined") return;
  inAscolto = true;
  window.addEventListener("deviceorientationabsolute", suOrientamento);
  window.addEventListener("deviceorientation", suOrientamento);
}

export function fermaBussola() {
  inAscolto = false;
  window.removeEventListener("deviceorientationabsolute", suOrientamento);
  window.removeEventListener("deviceorientation", suOrientamento);
}

export function ultimaDirezione() {
  return direzione === null ? undefined : Math.round(direzione);
}
