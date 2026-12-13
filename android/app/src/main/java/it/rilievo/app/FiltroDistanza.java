package it.rilievo.app;

import java.util.Arrays;

/**
 * Toglie il tremolio alla distanza letta dalla mappa di profondità.
 * Tiene gli ultimi valori e restituisce quello di mezzo: un fotogramma sbagliato non sposta il punto,
 * mentre un cambio vero (il mirino è passato su un altro oggetto) viene seguito dopo tre fotogrammi.
 * Non usa niente di Android: si prova sul computer.
 */
final class FiltroDistanza {

    private final float[] valori;
    private final float[] ordinati;
    private int quanti;
    private int prossimo;
    private int salti;

    FiltroDistanza(int capienza) {
        valori = new float[capienza];
        ordinati = new float[capienza];
    }

    void azzera() {
        quanti = 0;
        prossimo = 0;
        salti = 0;
    }

    /** Scarto oltre il quale un valore non appartiene più alla stessa superficie: 3% della distanza, almeno 1,5 cm. */
    static float tolleranza(float distanza) {
        return Math.max(0.015f, 0.03f * distanza);
    }

    /** Aggiunge la distanza appena letta, in metri, e restituisce quella da usare. */
    float passa(float distanza) {
        if (quanti == 0) {
            metti(distanza);
            return distanza;
        }
        float mezzo = mediana();
        if (Math.abs(distanza - mezzo) > tolleranza(mezzo)) {
            salti++;
            if (salti >= 3) {
                azzera();
                metti(distanza);
                return distanza;
            }
            return mezzo;
        }
        salti = 0;
        metti(distanza);
        return mediana();
    }

    private void metti(float distanza) {
        valori[prossimo] = distanza;
        prossimo = (prossimo + 1) % valori.length;
        if (quanti < valori.length) quanti++;
    }

    private float mediana() {
        System.arraycopy(valori, 0, ordinati, 0, quanti);
        Arrays.sort(ordinati, 0, quanti);
        return (quanti & 1) == 1 ? ordinati[quanti / 2] : (ordinati[quanti / 2 - 1] + ordinati[quanti / 2]) / 2f;
    }
}
