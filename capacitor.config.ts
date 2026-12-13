import type { CapacitorConfig } from "@capacitor/cli";

const config: CapacitorConfig = {
  appId: "it.rilievo.app",
  appName: "Censisci",
  webDir: "dist",
  plugins: {
    // L'app è bianca: icone scure nelle barre del telefono. La pagina arriva fino ai bordi e si regola da sé
    // con i margini che il telefono le comunica (classi *-sicuro in src/index.css).
    SystemBars: {
      style: "LIGHT",
      insetsHandling: "css",
      initialViewportFitValueHint: "cover",
    },
  },
};

export default config;
