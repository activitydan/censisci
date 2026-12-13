package it.rilievo.app;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class FiltroDistanzaTest {

    @Test
    public void unaLetturaSbagliataNonSpostaIlPunto() {
        FiltroDistanza f = new FiltroDistanza(7);
        for (int i = 0; i < 7; i++) f.passa(1.50f + (i % 2 == 0 ? 0.004f : -0.004f));
        // Un fotogramma che legge mezzo metro più in là viene ignorato
        assertEquals(1.50f, f.passa(2.0f), 0.005f);
        assertEquals(1.50f, f.passa(1.501f), 0.005f);
    }

    @Test
    public void unCambioVeroVieneSeguitoAlTerzoFotogramma() {
        FiltroDistanza f = new FiltroDistanza(7);
        for (int i = 0; i < 7; i++) f.passa(1.50f);
        assertEquals(1.50f, f.passa(0.80f), 0.001f);
        assertEquals(1.50f, f.passa(0.80f), 0.001f);
        assertEquals(0.80f, f.passa(0.80f), 0.001f);
        assertEquals(0.80f, f.passa(0.805f), 0.01f);
    }

    @Test
    public void ilTremolioSiRiduce() {
        FiltroDistanza f = new FiltroDistanza(7);
        float[] letture = { 2.00f, 2.03f, 1.98f, 2.01f, 1.97f, 2.02f, 2.00f, 2.04f, 1.99f };
        float ultimo = 0f;
        for (float l : letture) ultimo = f.passa(l);
        assertEquals(2.00f, ultimo, 0.011f);
    }

    @Test
    public void dopoAzzeraRiparteDallaPrimaLettura() {
        FiltroDistanza f = new FiltroDistanza(5);
        for (int i = 0; i < 5; i++) f.passa(1.20f);
        f.azzera();
        assertEquals(3.40f, f.passa(3.40f), 0.0001f);
    }

    @Test
    public void laTolleranzaCresceConLaDistanza() {
        assertEquals(0.015f, FiltroDistanza.tolleranza(0.3f), 1e-6f);
        assertEquals(0.09f, FiltroDistanza.tolleranza(3f), 1e-6f);
    }
}
