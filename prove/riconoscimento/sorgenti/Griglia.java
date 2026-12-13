package it.rilievo.app;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import javax.imageio.ImageIO;

/** Prova il mirino su una griglia di punti di ogni foto. Uso: Griglia cartellaFoto cartellaUscita larghezzaFinta numeri,separati,da,virgola */
public class Griglia {
    public static void main(String[] a) throws Exception {
        int finta = Integer.parseInt(a[2]);
        String[] numeri = a[3].split(",");
        int cella = 544, colonne = 3, perTavola = 6;
        Tinta t = new Tinta();
        Sagoma sag = a.length > 4 ? new Sagoma() : null;
        int conSagoma = 0;
        BufferedImage tavola = null;
        Graphics2D g = null;
        int n = 0, tavole = 0;
        Color[] colori = { Color.GREEN, Color.YELLOW, Color.MAGENTA, Color.CYAN, Color.ORANGE, Color.PINK, Color.WHITE, new Color(120, 255, 200), new Color(255, 120, 120), new Color(160, 160, 255) };
        long tempo = 0; int prove = 0;
        for (String numero : numeri) {
            ProvaVera.Foto f = ProvaVera.carica(new File(a[0], numero + ".jpg"), finta);
            if (n % perTavola == 0) {
                if (g != null) { g.dispose(); ImageIO.write(tavola, "jpg", new File(a[1], String.format("griglia-%02d.jpg", tavole++))); }
                tavola = new BufferedImage(colonne * (cella + 4), (perTavola / colonne) * (cella + 4), BufferedImage.TYPE_INT_RGB);
                g = tavola.createGraphics();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g.setColor(Color.DARK_GRAY);
                g.fillRect(0, 0, tavola.getWidth(), tavola.getHeight());
            }
            float k = Math.min(cella / (float) f.w, cella / (float) f.h);
            int ox = (n % perTavola % colonne) * (cella + 4), oy = (n % perTavola / colonne) * (cella + 4);
            g.drawImage(f.img, ox, oy, Math.round(f.w * k), Math.round(f.h * k), null);
            ArrayList<float[]> forme = new ArrayList<>();
            ArrayList<float[]> riquadri = new ArrayList<>();
            ArrayList<Integer> tipi = new ArrayList<>();
            int nx = 14, ny = Math.max(6, Math.round(14f * f.h / f.w));
            int niente = 0;
            int fatt = Math.max(1, Math.round(f.w / 320f));
            int gw = f.w / fatt, gh = f.h / fatt;
            byte[] grigi = new byte[gw * gh];
            for (int gy = 0; gy < gh; gy++) for (int gx = 0; gx < gw; gx++) {
                int somma = 0;
                for (int dy = 0; dy < fatt; dy++) for (int dx = 0; dx < fatt; dx++) somma += f.y[(gy * fatt + dy) * f.w + gx * fatt + dx] & 255;
                grigi[gy * gw + gx] = (byte) (somma / (fatt * fatt));
            }
            ArrayList<float[]> rossi = new ArrayList<>();
            for (int j = 0; j < ny; j++) for (int i = 0; i < nx; i++) {
                float sx = f.w * (0.05f + 0.9f * (i + 0.5f) / nx), sy = f.h * (0.05f + 0.9f * (j + 0.5f) / ny);
                long t0 = System.nanoTime();
                boolean ok = t.cerca(f.y, f.u, f.v, f.w, f.h, sx, sy);
                tempo += (System.nanoTime() - t0) / 1000; prove++;
                int quale = -1;
                if (ok) {
                    float a0 = Float.MAX_VALUE, a1 = -a0, b0 = a0, b1 = -a0;
                    for (int v = 0; v < t.vertici; v++) { a0 = Math.min(a0, t.contorno[v * 2]); a1 = Math.max(a1, t.contorno[v * 2]); b0 = Math.min(b0, t.contorno[v * 2 + 1]); b1 = Math.max(b1, t.contorno[v * 2 + 1]); }
                    for (int q = 0; q < riquadri.size(); q++) {
                        float[] r = riquadri.get(q);
                        float iw = Math.min(a1, r[1]) - Math.max(a0, r[0]), ih = Math.min(b1, r[3]) - Math.max(b0, r[2]);
                        if (iw <= 0 || ih <= 0) continue;
                        float unione = (a1 - a0) * (b1 - b0) + (r[1] - r[0]) * (r[3] - r[2]) - iw * ih;
                        if (iw * ih / unione > 0.8f) { quale = q; break; }
                    }
                    if (quale < 0) {
                        quale = riquadri.size();
                        riquadri.add(new float[] { a0, a1, b0, b1 });
                        float[] c = new float[t.vertici * 2];
                        System.arraycopy(t.contorno, 0, c, 0, t.vertici * 2);
                        forme.add(c);
                        tipi.add(t.forma);
                    }
                } else if (sag != null && sag.cerca(grigi, gw, gh, sx / fatt, sy / fatt)) {
                    conSagoma++;
                    float[] c = new float[8];
                    for (int v = 0; v < 8; v++) c[v] = sag.angoli[v] * fatt;
                    boolean nuovo = true;
                    for (float[] r : rossi) { float d = 0; for (int v = 0; v < 8; v++) d = Math.max(d, Math.abs(r[v] - c[v])); if (d < 0.05f * f.w) { nuovo = false; break; } }
                    if (nuovo) rossi.add(c);
                    quale = -2;
                } else niente++;
                g.setColor(quale == -2 ? Color.RED : quale < 0 ? new Color(90, 90, 90) : colori[quale % colori.length]);
                int mx = Math.round(ox + sx * k), my = Math.round(oy + sy * k);
                if (quale == -1) g.fillRect(mx - 1, my - 1, 2, 2); else g.fillOval(mx - 3, my - 3, 6, 6);
            }
            for (int q = 0; q < forme.size(); q++) {
                float[] c = forme.get(q);
                Polygon pol = new Polygon();
                for (int v = 0; v < c.length / 2; v++) pol.addPoint(Math.round(ox + c[v * 2] * k), Math.round(oy + c[v * 2 + 1] * k));
                g.setColor(colori[q % colori.length]);
                g.setStroke(tipi.get(q) == Tinta.ALTRA ? new BasicStroke(2f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f, new float[] { 6f, 3f }, 0f) : new BasicStroke(2f));
                g.drawPolygon(pol);
            }
            for (float[] c : rossi) {
                Polygon pol = new Polygon();
                for (int v = 0; v < 4; v++) pol.addPoint(Math.round(ox + c[v * 2] * k), Math.round(oy + c[v * 2 + 1] * k));
                g.setColor(Color.RED);
                g.setStroke(new BasicStroke(2f));
                g.drawPolygon(pol);
            }
            g.setFont(new Font("SansSerif", Font.BOLD, 13));
            String s = numero + " " + f.w + "x" + f.h + " forme " + forme.size() + " niente " + niente + "/" + (nx * ny);
            g.setColor(Color.BLACK); g.fillRect(ox, oy, g.getFontMetrics().stringWidth(s) + 6, 17);
            g.setColor(Color.YELLOW); g.drawString(s, ox + 3, oy + 13);
            System.out.println(s);
            n++;
        }
        if (g != null) { g.dispose(); ImageIO.write(tavola, "jpg", new File(a[1], String.format("griglia-%02d.jpg", tavole++))); }
        System.out.println("con sagoma " + conSagoma);
        System.out.println("prove " + prove + ", tempo medio " + (tempo / Math.max(1, prove) / 1000f) + " ms");
    }
}
