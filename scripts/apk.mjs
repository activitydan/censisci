// Costruisce l'APK firmato e lo copia nella cartella del progetto come Censisci.apk.
import { spawnSync } from "node:child_process";
import { copyFileSync, existsSync } from "node:fs";
import { homedir } from "node:os";
import { join } from "node:path";

const radice = join(import.meta.dirname, "..");
const java = process.env.JAVA_HOME ?? join(homedir(), ".jdks", "temurin-21");
const sdk = process.env.ANDROID_HOME ?? join(process.env.LOCALAPPDATA ?? "", "Android", "Sdk");

for (const [nome, percorso] of [["Java", java], ["Android SDK", sdk]]) {
  if (!existsSync(percorso)) {
    console.error(`${nome} non trovato in ${percorso}`);
    process.exit(1);
  }
}

// Percorso intero e tra virgolette: la cartella del progetto ha uno spazio nel nome
const gradle = `"${join(radice, "android", "gradlew.bat")}"`;
const esito = spawnSync(gradle, ["assembleRelease", "--console=plain"], {
  cwd: join(radice, "android"),
  stdio: "inherit",
  shell: true,
  env: { ...process.env, JAVA_HOME: java, ANDROID_HOME: sdk, ANDROID_SDK_ROOT: sdk },
});
if (esito.status !== 0) process.exit(esito.status ?? 1);

const fatto = join(radice, "android", "app", "build", "outputs", "apk", "release", "app-release.apk");
copyFileSync(fatto, join(radice, "Censisci.apk"));
console.log("\nAPK pronto: Censisci.apk");
