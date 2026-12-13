package it.rilievo.app;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import javax.imageio.ImageIO;

/** Mostra come il riconoscimento divide l'immagine. Uso: Spia cartellaFoto fileCasi uscita.jpg — casi: foto x% y% livello */
public class Spia {
    public static void main(String[] a) throws Exception {
        java.util.List<String> righe = new java.util.ArrayList<>();
        for (String r : Files.readAllLines(new File(a[1]).toPath())) if (!r.trim().isEmpty() && !r.startsWith("#")) righe.add(r.trim());
        int L = Tinta.LATO, Z = 2;
        BufferedImage tavola = new BufferedImage(3 * (L * Z + 4), righe.size() * (L * Z + 4), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = tavola.createGraphics();
        Tinta t = new Tinta();
        int[] zone = new int[L * L];
        byte[] ogg = new byte[L * L];
        int[] m = new int[5];
        int riga = 0;
        for (String r : righe) {
            String[] p = r.split("\\s+");
            ProvaVera.Foto f = ProvaVera.carica(new File(a[0], p[0] + ".jpg"), 0);
            float sx = Float.parseFloat(p[1]) / 100f * f.w, sy = Float.parseFloat(p[2]) / 100f * f.h;
            int l = Integer.parseInt(p[3]);
            int esito = t.spia(f.y, f.u, f.v, f.w, f.h, sx, sy, l, zone, ogg, m);
            int fw = m[0], fh = m[1], x0 = m[2], y0 = m[3], passo = m[4];
            int[] rgb = f.img.getRGB(0, 0, f.w, f.h, null, 0, f.w);
            int[] px = new int[fw * fh];
            for (int j = 0; j < fh; j++) for (int i = 0; i < fw; i++) {
                int sr = 0, sg = 0, sb = 0;
                for (int b = 0; b < passo; b++) for (int c = 0; c < passo; c++) {
                    int v = rgb[(y0 + j * passo + b) * f.w + x0 + i * passo + c];
                    sr += (v >> 16) & 255; sg += (v >> 8) & 255; sb += v & 255;
                }
                int q = passo * passo;
                px[j * fw + i] = ((sr / q) << 16) | ((sg / q) << 8) | (sb / q);
            }
            int nz = 0;
            for (int k = 0; k < fw * fh; k++) nz = Math.max(nz, zone[k] + 1);
            long[] zr = new long[nz + 1], zg = new long[nz + 1], zb = new long[nz + 1];
            int[] zn = new int[nz + 1];
            for (int k = 0; k < fw * fh; k++) { int z = zone[k]; if (z < 0) continue; zr[z] += (px[k] >> 16) & 255; zg[z] += (px[k] >> 8) & 255; zb[z] += px[k] & 255; zn[z]++; }
            BufferedImage a1 = new BufferedImage(fw, fh, BufferedImage.TYPE_INT_RGB), a2 = new BufferedImage(fw, fh, BufferedImage.TYPE_INT_RGB), a3 = new BufferedImage(fw, fh, BufferedImage.TYPE_INT_RGB);
            for (int j = 0; j < fh; j++) for (int i = 0; i < fw; i++) {
                int k = j * fw + i;
                a1.setRGB(i, j, px[k]);
                int z = zone[k];
                int c = z < 0 ? 0xFF00FF : (int) (zr[z] / zn[z]) << 16 | (int) (zg[z] / zn[z]) << 8 | (int) (zb[z] / zn[z]);
                boolean bordo = (i < fw - 1 && zone[k + 1] != z) || (j < fh - 1 && zone[k + fw] != z);
                a2.setRGB(i, j, bordo ? 0x000000 : c);
                int v = px[k];
                if (ogg[k] == 0) v = ((v >> 2) & 0x3F3F3F);
                a3.setRGB(i, j, v);
            }
            int oy = riga * (L * Z + 4);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            int mezzo = p.length > 4 ? Integer.parseInt(p[4]) : 0;
            int semeI = Math.round((sx - x0) / passo), semeJ = Math.round((sy - y0) / passo);
            int mx, my;
            if (mezzo > 0) {
                int cx0 = Math.max(0, Math.min(fw - 2 * mezzo, semeI - mezzo)), cy0 = Math.max(0, Math.min(fh - 2 * mezzo, semeJ - mezzo));
                int lato = Math.min(2 * mezzo, Math.min(fw, fh));
                a1 = a1.getSubimage(cx0, cy0, lato, lato); a2 = a2.getSubimage(cx0, cy0, lato, lato); a3 = a3.getSubimage(cx0, cy0, lato, lato);
                g.drawImage(a1, 0, oy, L * Z, L * Z, null);
                g.drawImage(a2, L * Z + 4, oy, L * Z, L * Z, null);
                g.drawImage(a3, 2 * (L * Z + 4), oy, L * Z, L * Z, null);
                mx = Math.round((semeI - cx0 + 0.5f) * L * Z / lato); my = Math.round((semeJ - cy0 + 0.5f) * L * Z / lato);
            } else {
                g.drawImage(a1, 0, oy, fw * Z, fh * Z, null);
                g.drawImage(a2, L * Z + 4, oy, fw * Z, fh * Z, null);
                g.drawImage(a3, 2 * (L * Z + 4), oy, fw * Z, fh * Z, null);
                mx = Math.round((sx - x0) / passo * Z); my = Math.round((sy - y0) / passo * Z);
            }
            g.setColor(Color.CYAN);
            for (int c = 0; c < 3; c++) { int ox = c * (L * Z + 4); g.drawLine(ox + mx - 8, oy + my, ox + mx + 8, oy + my); g.drawLine(ox + mx, oy + my - 8, ox + mx, oy + my + 8); }
            g.setFont(new Font("SansSerif", Font.BOLD, 14));
            String s = r + " esito " + esito + " zone " + nz;
            g.setColor(Color.BLACK); g.fillRect(0, oy, g.getFontMetrics().stringWidth(s) + 6, 18);
            g.setColor(Color.YELLOW); g.drawString(s, 3, oy + 14);
            System.out.println(s);
            riga++;
        }
        g.dispose();
        ImageIO.write(tavola, "jpg", new File(a[2]));
    }
}
