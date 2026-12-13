package it.rilievo.app;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.util.*;
import javax.imageio.ImageIO;

/** Fa girare il riconoscimento su fotografie vere. Uso: ProvaVera cartellaFoto fileCasi cartellaUscita larghezzaFinta */
public class ProvaVera {
    static class Foto { BufferedImage img; byte[] y, u, v; int w, h; }

    static Foto carica(File file, int finta) throws Exception {
        BufferedImage img; byte[] y, u, v; int w, h;
                BufferedImage letta = ImageIO.read(file);
                int lw = finta > 0 ? finta : letta.getWidth();
                int lh = Math.round(letta.getHeight() * (float) lw / letta.getWidth());
                img = new BufferedImage(lw, lh, BufferedImage.TYPE_INT_RGB);
                Graphics2D gi = img.createGraphics();
                gi.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                gi.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
                // Rimpicciolire in un colpo solo salterebbe dei punti: si scende a metà per volta
                BufferedImage da = letta;
                while (da.getWidth() >= lw * 2) {
                    BufferedImage mezza = new BufferedImage(da.getWidth() / 2, da.getHeight() / 2, BufferedImage.TYPE_INT_RGB);
                    Graphics2D gm = mezza.createGraphics();
                    gm.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                    gm.drawImage(da, 0, 0, mezza.getWidth(), mezza.getHeight(), null);
                    gm.dispose();
                    da = mezza;
                }
                gi.drawImage(da, 0, 0, lw, lh, null);
                gi.dispose();
                w = lw;
                h = lh;
                int cw = (w + 1) / 2, ch = (h + 1) / 2;
                y = new byte[w * h];
                u = new byte[cw * ch];
                v = new byte[cw * ch];
                int[] su = new int[cw * ch], sv = new int[cw * ch], sn = new int[cw * ch];
                int[] rgb = img.getRGB(0, 0, w, h, null, 0, w);
                for (int j = 0; j < h; j++) for (int i = 0; i < w; i++) {
                    int c = rgb[j * w + i];
                    int r = (c >> 16) & 255, gg = (c >> 8) & 255, b = c & 255;
                    y[j * w + i] = (byte) Math.max(0, Math.min(255, Math.round(0.299f * r + 0.587f * gg + 0.114f * b)));
                    int k = (j / 2) * cw + i / 2;
                    su[k] += Math.round(128 - 0.168736f * r - 0.331264f * gg + 0.5f * b);
                    sv[k] += Math.round(128 + 0.5f * r - 0.418688f * gg - 0.081312f * b);
                    sn[k]++;
                }
                for (int k = 0; k < cw * ch; k++) {
                    u[k] = (byte) Math.max(0, Math.min(255, su[k] / Math.max(1, sn[k])));
                    v[k] = (byte) Math.max(0, Math.min(255, sv[k] / Math.max(1, sn[k])));
                }
        Foto f = new Foto();
        f.img = img; f.y = y; f.u = u; f.v = v; f.w = w; f.h = h;
        return f;
    }

    public static void main(String[] a) throws Exception {
        File foto = new File(a[0]);
        java.util.List<String> righe = Files.readAllLines(new File(a[1]).toPath());
        File fuori = new File(a[2]);
        int finta = Integer.parseInt(a[3]);
        Tinta.DIARIO = a.length > 4;
        int cella = 232, colonne = 7, perTavola = 35;
        Tinta tinta = new Tinta();
        BufferedImage tavola = null;
        Graphics2D g = null;
        int n = 0, tavole = 0, trovate = 0;
        String ultima = "";
        BufferedImage img = null;
        byte[] y = null, u = null, v = null;
        int w = 0, h = 0;
        long tempo = 0;
        for (String riga : righe) {
            riga = riga.trim();
            if (riga.isEmpty() || riga.startsWith("#")) continue;
            String[] p = riga.split("\\s+");
            String nome = p[0];
            if (!nome.equals(ultima)) {
                Foto f = carica(new File(foto, nome + ".jpg"), finta);
                img = f.img; y = f.y; u = f.u; v = f.v; w = f.w; h = f.h;
                ultima = nome;
            }
            float sx = Float.parseFloat(p[1]) / 100f * w, sy = Float.parseFloat(p[2]) / 100f * h;
            if (Tinta.DIARIO) System.out.println("== " + riga);
            long t0 = System.nanoTime();
            boolean ok = tinta.cerca(y, u, v, w, h, sx, sy);
            long ms = (System.nanoTime() - t0) / 1000000;
            tempo += ms;
            if (ok) trovate++;

            if (n % perTavola == 0) {
                if (g != null) { g.dispose(); ImageIO.write(tavola, "jpg", new File(fuori, String.format("esito-%02d.jpg", tavole++))); }
                tavola = new BufferedImage(colonne * (cella + 4), (perTavola / colonne) * (cella + 4), BufferedImage.TYPE_INT_RGB);
                g = tavola.createGraphics();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g.setColor(Color.DARK_GRAY);
                g.fillRect(0, 0, tavola.getWidth(), tavola.getHeight());
            }
            // Ritaglio: attorno al mirino e a quello che è stato trovato
            float minX = sx - 60, maxX = sx + 60, minY = sy - 60, maxY = sy + 60;
            if (ok) for (int i = 0; i < tinta.vertici; i++) {
                minX = Math.min(minX, tinta.contorno[i * 2] - 25);
                maxX = Math.max(maxX, tinta.contorno[i * 2] + 25);
                minY = Math.min(minY, tinta.contorno[i * 2 + 1] - 25);
                maxY = Math.max(maxY, tinta.contorno[i * 2 + 1] + 25);
            }
            float lato = Math.max(maxX - minX, maxY - minY);
            float cx = (minX + maxX) / 2, cy = (minY + maxY) / 2;
            float rx = cx - lato / 2, ry = cy - lato / 2;
            float k = cella / lato;
            int ox = (n % perTavola % colonne) * (cella + 4), oy = (n % perTavola / colonne) * (cella + 4);
            Shape prima = g.getClip();
            g.setClip(ox, oy, cella, cella);
            g.drawImage(img, Math.round(ox - rx * k), Math.round(oy - ry * k), Math.round(w * k), Math.round(h * k), null);
            if (ok) {
                Polygon pol = new Polygon();
                for (int i = 0; i < tinta.vertici; i++) pol.addPoint(Math.round(ox + (tinta.contorno[i * 2] - rx) * k), Math.round(oy + (tinta.contorno[i * 2 + 1] - ry) * k));
                g.setStroke(new BasicStroke(2f));
                g.setColor(tinta.forma == Tinta.QUADRILATERO ? Color.GREEN : tinta.forma == Tinta.TRIANGOLO ? Color.MAGENTA : Color.YELLOW);
                g.drawPolygon(pol);
            }
            g.setStroke(new BasicStroke(1.5f));
            g.setColor(Color.CYAN);
            int mx = Math.round(ox + (sx - rx) * k), my = Math.round(oy + (sy - ry) * k);
            g.drawLine(mx - 7, my, mx + 7, my);
            g.drawLine(mx, my - 7, mx, my + 7);
            g.setFont(new Font("SansSerif", Font.BOLD, 11));
            String forma = !ok ? "NIENTE" : tinta.forma == Tinta.QUADRILATERO ? "quadr" : tinta.forma == Tinta.TRIANGOLO ? "triang" : "altra(" + tinta.vertici + ")";
            float larga = 0, alta = 0;
            if (ok) {
                float a0 = Float.MAX_VALUE, a1 = -a0, b0 = a0, b1 = -a0;
                for (int i = 0; i < tinta.vertici; i++) { a0 = Math.min(a0, tinta.contorno[i * 2]); a1 = Math.max(a1, tinta.contorno[i * 2]); b0 = Math.min(b0, tinta.contorno[i * 2 + 1]); b1 = Math.max(b1, tinta.contorno[i * 2 + 1]); }
                larga = a1 - a0; alta = b1 - b0;
            }
            String scritta = p[0] + (p.length > 3 ? p[3] : "") + " " + forma + (ok ? " L" + tinta.livello + " " + Math.round(larga) + "x" + Math.round(alta) : "") + " " + ms + "ms";
            g.setColor(Color.BLACK);
            g.fillRect(ox, oy, g.getFontMetrics().stringWidth(scritta) + 6, 17);
            g.setColor(Color.YELLOW);
            g.drawString(scritta, ox + 3, oy + 13);
            g.setClip(prima);
            System.out.println(scritta);
            n++;
        }
        if (g != null) { g.dispose(); ImageIO.write(tavola, "jpg", new File(fuori, String.format("esito-%02d.jpg", tavole++))); }
        System.out.println("casi " + n + ", trovate " + trovate + ", tempo medio " + (n > 0 ? tempo / n : 0) + " ms");
    }
}
