package it.rilievo.app;

import java.util.Random;

public class ProvaPiano {
    public static void main(String[] a) {
        Random caso = new Random(7);
        int niente = 0; int[] casi = new int[4], rotti = new int[4], oltre6 = new int[4], oltre10 = new int[4], oltre20 = new int[4]; float[] peggio = new float[4], somma = new float[4];
        float TREMA = a.length > 0 ? Float.parseFloat(a[0]) : 0.01f;
        for (int prova = 0; prova < 2000; prova++) {
            // Un cartello largo L e alto H, in piedi, girato di un angolo, a una distanza d, visto da un occhio in (0, 1.5, 0)
            float largo = 0.3f + caso.nextFloat() * 1.5f, altoC = 0.3f + caso.nextFloat() * 1.2f;
            float d = 1.5f + caso.nextFloat() * 8f;
            double giro = Math.toRadians(-50 + caso.nextFloat() * 100);
            float[] occhio = { 0f, 1.5f, 0f };
            float[] c = { (caso.nextFloat() - 0.5f) * 2f, 1.5f + caso.nextFloat() * 2f, -d };
            float[] r = { (float) Math.cos(giro), 0f, (float) Math.sin(giro) };
            float[] u = { 0f, 1f, 0f };
            float[] n = { r[1] * u[2] - r[2] * u[1], r[2] * u[0] - r[0] * u[2], r[0] * u[1] - r[1] * u[0] };
            int quanti = 60;
            float[] punti = new float[quanti * 3];
            for (int i = 0; i < quanti; i++) {
                float s = (caso.nextFloat() - 0.5f) * largo, t = (caso.nextFloat() - 0.5f) * altoC;
                // La profondità trema dell'1% della distanza; un punto su sei è uno sbaglio grosso (lo sfondo)
                float rumore = (float) (caso.nextGaussian() * TREMA * d);
                if (i % 6 == 0) rumore = 1f + caso.nextFloat() * 3f;
                for (int k = 0; k < 3; k++) {
                    float verso = c[k] + s * r[k] + t * u[k] - occhio[k];
                    punti[i * 3 + k] = c[k] + s * r[k] + t * u[k];
                }
                // il rumore va lungo la linea di mira
                float vx = punti[i * 3] - occhio[0], vy = punti[i * 3 + 1] - occhio[1], vz = punti[i * 3 + 2] - occhio[2];
                float l = (float) Math.sqrt(vx * vx + vy * vy + vz * vz);
                punti[i * 3] += vx / l * rumore;
                punti[i * 3 + 1] += vy / l * rumore;
                punti[i * 3 + 2] += vz / l * rumore;
            }
            float[] centro = new float[3], normale = new float[3];
            int buoni = Piano.adatta(punti, quanti, occhio, centro, normale, new float[quanti * 3]);
            // Gli angoli veri visti dall'occhio, riportati sul piano trovato
            float[] raggi = new float[12];
            float[][] segni = { { -0.5f, -0.5f }, { 0.5f, -0.5f }, { 0.5f, 0.5f }, { -0.5f, 0.5f } };
            for (int i = 0; i < 4; i++) {
                float x = c[0] + segni[i][0] * largo * r[0] + segni[i][1] * altoC * u[0] - occhio[0];
                float y = c[1] + segni[i][0] * largo * r[1] + segni[i][1] * altoC * u[1] - occhio[1];
                float z = c[2] + segni[i][0] * largo * r[2] + segni[i][1] * altoC * u[2] - occhio[2];
                float l = (float) Math.sqrt(x * x + y * y + z * z);
                raggi[i * 3] = x / l; raggi[i * 3 + 1] = y / l; raggi[i * 3 + 2] = z / l;
            }
            float cosVero = Math.abs(normale[0] * n[0] + normale[1] * n[1] + normale[2] * n[2]);
            if (buoni == 0) { niente++; continue; }
            float[] mondo = new float[12];
            boolean ok = true;
            for (int i = 0; i < 4; i++) ok &= Piano.incontra(raggi, i, occhio, centro, normale, mondo, i * 3);
            float[] riq = new float[12];
            ok &= Piano.riquadro(mondo, 4, normale, new float[] { 1f, 0f, 0f }, new float[] { 0f, 1f, 0f }, riq);
            float l1 = dist(riq, 0, 1), h1 = dist(riq, 0, 3);
            float el = Math.abs(l1 - largo) / largo, eh = Math.abs(h1 - altoC) / altoC;
            float e = Math.max(el, eh);
            casi[buoni]++;
            if (!ok) rotti[buoni]++;
            if (e > 0.06f) oltre6[buoni]++;
            if (e > 0.10f) oltre10[buoni]++;
            if (e > 0.20f) oltre20[buoni]++;
            peggio[buoni] = Math.max(peggio[buoni], e);
            somma[buoni] += e;
        }
        String[] nomi = { "niente", "distanza", "in piedi", "pieno" };
        System.out.println("niente " + niente);
        for (int k = 1; k <= 3; k++) System.out.println(nomi[k] + ": casi " + casi[k] + ", rotti " + rotti[k] + ", oltre 6% " + oltre6[k] + ", oltre 10% " + oltre10[k] + ", oltre 20% " + oltre20[k] + ", medio " + (casi[k] > 0 ? somma[k] / casi[k] : 0) + ", peggiore " + peggio[k]);
        // Il piano in piedi di fronte: un tondo di 60 cm a 10 m, guardato 20 gradi in su
        float[] occhio = { 0f, 1.5f, 0f };
        double su = Math.toRadians(20);
        float[] mira = { 0f, (float) Math.sin(su), (float) -Math.cos(su) };
        float[] normale = new float[3];
        Piano.inPiedi(mira, normale);
        float[] centro = { mira[0] * 10f, 1.5f + mira[1] * 10f, mira[2] * 10f };
        int lati = 24;
        float[] raggi = new float[lati * 3], mondo = new float[lati * 3];
        boolean ok = true;
        for (int i = 0; i < lati; i++) {
            double ang = 2 * Math.PI * i / lati;
            float x = centro[0] + 0.3f * (float) Math.cos(ang) - occhio[0], y = centro[1] + 0.3f * (float) Math.sin(ang) - occhio[1], z = centro[2] - occhio[2];
            float l = (float) Math.sqrt(x * x + y * y + z * z);
            raggi[i * 3] = x / l; raggi[i * 3 + 1] = y / l; raggi[i * 3 + 2] = z / l;
            ok &= Piano.incontra(raggi, i, occhio, centro, normale, mondo, i * 3);
        }
        float[] riq = new float[12];
        ok &= Piano.riquadro(mondo, lati, normale, new float[] { 1f, 0f, 0f }, new float[] { 0f, 1f, 0f }, riq);
        System.out.println("tondo da 60 cm: " + ok + " largo " + dist(riq, 0, 1) + " alto " + dist(riq, 0, 3) + " normale " + normale[0] + " " + normale[1] + " " + normale[2]);
        float[] quadrato = { 0, 0, 10, 0, 10, 10, 0, 10 };
        System.out.println("dentro: " + Piano.dentro(quadrato, 4, 5, 5) + " " + Piano.dentro(quadrato, 4, 11, 5) + " " + Piano.dentro(quadrato, 4, -1, 5));
    }

    static float dist(float[] p, int a, int b) {
        float x = p[a * 3] - p[b * 3], y = p[a * 3 + 1] - p[b * 3 + 1], z = p[a * 3 + 2] - p[b * 3 + 2];
        return (float) Math.sqrt(x * x + y * y + z * z);
    }
}
