package it.rilievo.app;

/**
 * Confronto tra Tinta.java (Android) e Tinta.swift (iOS): questa metà fa girare quella in Java. Disegna immagini
 * finte, sempre le stesse (i numeri a caso li fa un contatore scritto qui, uguale a quello di main.swift), chiama
 * Tinta come fa MisuraArActivity e stampa tutto quello che ne esce, i numeri con la virgola bit per bit.
 * main.swift fa lo stesso con Tinta.swift: le due stampe devono essere uguali. Si lancia con prova.sh.
 *
 * Tutti i conti del disegno sono fatti con numeri interi, così nei due linguaggi danno per forza gli stessi byte.
 */
public final class ProvaIos {

    /** Larghezza, altezza, quanti casi. */
    static final int[][] TAVOLA = {
        { 640, 480, 110 }, { 1280, 960, 36 }, { 320, 240, 50 }, { 641, 479, 30 }, { 177, 133, 24 }, { 64, 48, 12 },
        { 48, 36, 8 }, { 1920, 1440, 6 }, { 33, 32, 6 }, { 31, 40, 2 }, { 224, 224, 8 }, { 225, 449, 8 },
    };

    static final int[] GRANA = { 0, 0, 1, 2, 3, 6 };

    // ---- Numeri a caso, uguali nei due linguaggi ----

    static long stato;

    static int prossimo() {
        stato = stato * 6364136223846793005L + 1442695040888963407L;
        return (int) (stato >>> 33);
    }

    static int fino(int n) {
        return prossimo() % n;
    }

    static int tra(int a, int b) {
        return a + fino(b - a + 1);
    }

    // ---- Immagine in costruzione ----

    static int w;
    static int h;
    static int[] ty = new int[0];
    static int[] tu = new int[0];
    static int[] tv = new int[0];
    static int[] tc = new int[0];
    static byte[] y;
    static byte[] u;
    static byte[] v;
    static float sx;
    static float sy;

    static int stringi(int a) {
        return a < 0 ? 0 : a > 255 ? 255 : a;
    }

    static void mescola(int k, int copre, int cy, int cu, int cv) {
        ty[k] = (ty[k] * (16 - copre) + cy * copre + 8) / 16;
        tu[k] = (tu[k] * (16 - copre) + cu * copre + 8) / 16;
        tv[k] = (tv[k] * (16 - copre) + cv * copre + 8) / 16;
    }

    /** Poligono convesso, vertici in ottavi di punto. */
    static void poligono(long[] vx, long[] vy, int n, int cy, int cu, int cv) {
        long minX = vx[0], maxX = vx[0], minY = vy[0], maxY = vy[0];
        for (int i = 1; i < n; i++) {
            if (vx[i] < minX) minX = vx[i];
            if (vx[i] > maxX) maxX = vx[i];
            if (vy[i] < minY) minY = vy[i];
            if (vy[i] > maxY) maxY = vy[i];
        }
        int i0 = (int) Math.max(0, minX / 8 - 1), i1 = (int) Math.min(w - 1, maxX / 8 + 1);
        int j0 = (int) Math.max(0, minY / 8 - 1), j1 = (int) Math.min(h - 1, maxY / 8 + 1);
        for (int j = j0; j <= j1; j++) {
            for (int i = i0; i <= i1; i++) {
                int copre = 0;
                for (int b = 0; b < 4; b++) {
                    long py = 8L * j + 1 + 2 * b;
                    for (int a = 0; a < 4; a++) {
                        long px = 8L * i + 1 + 2 * a;
                        boolean piu = true, meno = true;
                        for (int e = 0; e < n; e++) {
                            int f = (e + 1) % n;
                            long g = (vx[f] - vx[e]) * (py - vy[e]) - (vy[f] - vy[e]) * (px - vx[e]);
                            if (g < 0) piu = false;
                            if (g > 0) meno = false;
                        }
                        if (piu || meno) copre++;
                    }
                }
                if (copre > 0) mescola(j * w + i, copre, cy, cu, cv);
            }
        }
    }

    /** Ovale, centro e semiassi in ottavi di punto. */
    static void ovale(long cx, long cy8, long ra, long rb, int cy, int cu, int cv) {
        if (ra < 1 || rb < 1) return;
        int i0 = (int) Math.max(0, (cx - ra) / 8 - 1), i1 = (int) Math.min(w - 1, (cx + ra) / 8 + 1);
        int j0 = (int) Math.max(0, (cy8 - rb) / 8 - 1), j1 = (int) Math.min(h - 1, (cy8 + rb) / 8 + 1);
        long limite = ra * rb * ra * rb;
        for (int j = j0; j <= j1; j++) {
            for (int i = i0; i <= i1; i++) {
                int copre = 0;
                for (int b = 0; b < 4; b++) {
                    long dy = (8L * j + 1 + 2 * b - cy8) * ra;
                    for (int a = 0; a < 4; a++) {
                        long dx = (8L * i + 1 + 2 * a - cx) * rb;
                        if (dx * dx + dy * dy <= limite) copre++;
                    }
                }
                if (copre > 0) mescola(j * w + i, copre, cy, cu, cv);
            }
        }
    }

    /** I vertici avvicinati al centro: num / den della distanza. */
    static void scala(long[] vx, long[] vy, int n, long cx, long cy, long num, long den, long[] ax, long[] ay) {
        for (int i = 0; i < n; i++) {
            ax[i] = cx + (vx[i] - cx) * num / den;
            ay[i] = cy + (vy[i] - cy) * num / den;
        }
    }

    /** Disegna il caso `idx` in un'immagine larga `larga` e alta `alta`, e sceglie il punto del mirino. */
    static void genera(int idx, int larga, int alta) {
        w = larga;
        h = alta;
        int n = w * h;
        if (ty.length < n) {
            ty = new int[n];
            tu = new int[n];
            tv = new int[n];
            tc = new int[n];
        }
        stato = idx * 0x9E3779B97F4A7C15L + 12345L;
        int tipo = idx % 13;
        int m = Math.min(w, h);

        // Sfondo
        int fy = tra(30, 220);
        int fu = tra(96, 160);
        int fv = tra(96, 160);
        int modo = fino(5);
        for (int k = 0; k < n; k++) {
            ty[k] = fy;
            tu[k] = fu;
            tv[k] = fv;
        }
        if (modo == 1) {
            int g1 = tra(-40, 40);
            int g2 = tra(-30, 30);
            for (int j = 0; j < h; j++) for (int i = 0; i < w; i++) ty[j * w + i] = stringi(fy + i * g1 / w + j * g2 / h);
        } else if (modo == 2) {
            int blocchi = tra(3, 9);
            for (int b = 0; b < blocchi; b++) {
                int bx = fino(w);
                int by = fino(h);
                int bw = tra(4, w / 2);
                int bh = tra(4, h / 2);
                int cy = tra(20, 235);
                int cu = tra(90, 170);
                int cv = tra(90, 170);
                for (int j = by; j < Math.min(h, by + bh); j++) {
                    for (int i = bx; i < Math.min(w, bx + bw); i++) {
                        ty[j * w + i] = cy;
                        tu[j * w + i] = cu;
                        tv[j * w + i] = cv;
                    }
                }
            }
        } else if (modo == 3) {
            int periodo = tra(8, 40);
            int salto = tra(5, 40);
            for (int j = 0; j < h; j++) for (int i = 0; i < w; i++) ty[j * w + i] = stringi(fy + ((i / periodo) & 1) * salto);
        } else if (modo == 4) {
            // Scacchiera di tinte a caso: tantissime zone piccole
            int cella = tra(5, 8);
            for (int j = 0; j < h; j += cella) {
                for (int i = 0; i < w; i += cella) {
                    int cy = tra(20, 235);
                    int cu = tra(90, 170);
                    int cv = tra(90, 170);
                    for (int b = j; b < Math.min(h, j + cella); b++) {
                        for (int a = i; a < Math.min(w, i + cella); a++) {
                            ty[b * w + a] = cy;
                            tu[b * w + a] = cu;
                            tv[b * w + a] = cv;
                        }
                    }
                }
            }
        }

        // Forme
        long primoX = w * 4L, primoY = h * 4L;
        int primoR = Math.max(2, m / 8);
        int quante = tipo == 11 ? 0 : tipo == 10 ? 3 : 1 + (fino(4) == 0 ? 1 : 0);
        long[] vx = new long[8], vy = new long[8], ax = new long[8], ay = new long[8];
        for (int q = 0; q < quante; q++) {
            int genere = q == 0 ? tipo : fino(10);
            int r;
            if (genere == 3) r = tra(4, 12);
            else if (genere == 4) r = tra(m / 4, m * 9 / 20);
            else if (genere == 12) r = m >= 240 ? tra(76, 88) : m / 3;
            else r = tra(Math.max(3, m / 16), Math.max(4, m / 4));
            // 0 quadrilatero, 1 tondo, 2 triangolo, 3 ottagono
            int specie;
            if (genere == 5) specie = 1;
            else if (genere == 6) specie = 2;
            else if (genere == 8) specie = fino(2) == 0 ? 1 : 3;
            else if (genere == 7 || genere == 10) specie = fino(4);
            else specie = 0;
            int cx, cy;
            if (genere == 7) {
                int dal = tra(-r / 2, 6);
                cx = fino(2) == 0 ? r + dal : w - 1 - r - dal;
                int dal2 = tra(-r / 2, 6);
                cy = fino(3) == 0 ? tra(0, h - 1) : fino(2) == 0 ? r + dal2 : h - 1 - r - dal2;
            } else {
                cx = w - 2 * r - 8 > 0 ? tra(r + 3, w - r - 4) : w / 2;
                cy = h - 2 * r - 8 > 0 ? tra(r + 3, h - r - 4) : h / 2;
            }
            long cx8 = cx * 8L + fino(8);
            long cy8 = cy * 8L + fino(8);
            long r8 = r * 8L;
            int oy = 0, ou = 0, ov = 0;
            for (int t = 0; t < 20; t++) {
                oy = tra(20, 235);
                ou = tra(70, 190);
                ov = tra(70, 190);
                if (Math.abs(oy - fy) + Math.abs(ou - fu) + Math.abs(ov - fv) >= 50) break;
            }
            int spesso = 0;
            int ky = 0, ku = 0, kv = 0;
            if (fino(3) == 0 || genere == 9) {
                spesso = Math.max(1, r / tra(4, 10));
                ky = tra(20, 235);
                ku = tra(70, 190);
                kv = tra(70, 190);
            }
            boolean segno = genere == 9 || genere == 12 || fino(4) == 0;
            int sy0 = tra(20, 235);
            int su0 = tra(70, 190);
            int sv0 = tra(70, 190);
            int lati = 0;
            long ra = r8, rb = r8;
            if (specie == 0) {
                lati = 4;
                int variante = fino(3);
                if (genere == 12) variante = 0;
                if (variante == 0) {
                    long mezza = r8 * tra(5, 10) / 10;
                    int scosta = (int) (r8 * tra(0, 25) / 100);
                    if (genere == 12) {
                        mezza = r8 * tra(7, 10) / 10;
                        scosta = 0;
                    }
                    vx[0] = cx8 - r8 + tra(-scosta, scosta);
                    vy[0] = cy8 - mezza + tra(-scosta, scosta);
                    vx[1] = cx8 + r8 + tra(-scosta, scosta);
                    vy[1] = cy8 - mezza + tra(-scosta, scosta);
                    vx[2] = cx8 + r8 + tra(-scosta, scosta);
                    vy[2] = cy8 + mezza + tra(-scosta, scosta);
                    vx[3] = cx8 - r8 + tra(-scosta, scosta);
                    vy[3] = cy8 + mezza + tra(-scosta, scosta);
                } else if (variante == 1) {
                    long ux = r8 * tra(6, 10) / 10;
                    long uy = r8 * tra(-6, 6) / 10;
                    long kk = tra(5, 10);
                    long qx = -uy * kk / 10;
                    long qy = ux * kk / 10;
                    vx[0] = cx8 - ux - qx;
                    vy[0] = cy8 - uy - qy;
                    vx[1] = cx8 + ux - qx;
                    vy[1] = cy8 + uy - qy;
                    vx[2] = cx8 + ux + qx;
                    vy[2] = cy8 + uy + qy;
                    vx[3] = cx8 - ux + qx;
                    vy[3] = cy8 - uy + qy;
                } else {
                    long sopra = r8 * tra(5, 9) / 10;
                    long altezza = r8 * tra(6, 10) / 10;
                    long storta = r8 * tra(-3, 3) / 10;
                    vx[0] = cx8 - sopra + storta;
                    vy[0] = cy8 - altezza;
                    vx[1] = cx8 + sopra + storta;
                    vy[1] = cy8 - altezza;
                    vx[2] = cx8 + r8;
                    vy[2] = cy8 + altezza;
                    vx[3] = cx8 - r8;
                    vy[3] = cy8 + altezza;
                }
            } else if (specie == 2) {
                lati = 3;
                long verso = fino(2) == 0 ? 1 : -1;
                long punta = r8 * tra(-3, 3) / 10;
                long base1 = r8 * tra(7, 10) / 10;
                long base2 = r8 * tra(7, 10) / 10;
                long giu = r8 * tra(6, 9) / 10;
                vx[0] = cx8 + punta;
                vy[0] = cy8 - verso * r8;
                vx[1] = cx8 + base1;
                vy[1] = cy8 + verso * giu;
                vx[2] = cx8 - base2;
                vy[2] = cy8 + verso * giu;
            } else if (specie == 3) {
                lati = 8;
                long c = r8 * 41 / 100;
                vx[0] = cx8 - c; vy[0] = cy8 - r8;
                vx[1] = cx8 + c; vy[1] = cy8 - r8;
                vx[2] = cx8 + r8; vy[2] = cy8 - c;
                vx[3] = cx8 + r8; vy[3] = cy8 + c;
                vx[4] = cx8 + c; vy[4] = cy8 + r8;
                vx[5] = cx8 - c; vy[5] = cy8 + r8;
                vx[6] = cx8 - r8; vy[6] = cy8 + c;
                vx[7] = cx8 - r8; vy[7] = cy8 - c;
            } else {
                rb = r8 * tra(6, 10) / 10;
            }
            if (lati > 0) {
                if (spesso > 0) {
                    poligono(vx, vy, lati, ky, ku, kv);
                    scala(vx, vy, lati, cx8, cy8, r - spesso, r, ax, ay);
                    poligono(ax, ay, lati, oy, ou, ov);
                } else {
                    poligono(vx, vy, lati, oy, ou, ov);
                }
            } else {
                if (spesso > 0) {
                    ovale(cx8, cy8, ra, rb, ky, ku, kv);
                    ovale(cx8, cy8, ra - spesso * 8L, rb - spesso * 8L, oy, ou, ov);
                } else {
                    ovale(cx8, cy8, ra, rb, oy, ou, ov);
                }
            }
            if (segno) {
                long mx = r8 / 3, my = r8 / 8 + 4;
                long ox = 0;
                if (genere == 12) {
                    // Un segno grosso e fuori centro: il mirino andrà lì sopra
                    mx = r8 / 4;
                    my = r8 / 4;
                    ox = r8 / 2;
                }
                ax[0] = cx8 + ox - mx; ay[0] = cy8 - my;
                ax[1] = cx8 + ox + mx; ay[1] = cy8 - my;
                ax[2] = cx8 + ox + mx; ay[2] = cy8 + my;
                ax[3] = cx8 + ox - mx; ay[3] = cy8 + my;
                poligono(ax, ay, 4, sy0, su0, sv0);
            }
            if (q == 0) {
                primoX = cx8;
                primoY = cy8;
                primoR = r;
                if (genere == 12) {
                    primoX = cx8 + r8 / 2;
                    primoR = r / 8;
                }
            }
        }

        // Sfocatura
        if (fino(3) == 0) {
            for (int giro = 0; giro < 3; giro++) {
                int[] t = giro == 0 ? ty : giro == 1 ? tu : tv;
                System.arraycopy(t, 0, tc, 0, n);
                for (int j = 0; j < h; j++) {
                    int su = Math.max(0, j - 1) * w, qui = j * w, giu = Math.min(h - 1, j + 1) * w;
                    for (int i = 0; i < w; i++) {
                        int a = Math.max(0, i - 1), b = Math.min(w - 1, i + 1);
                        t[qui + i] = (tc[su + a] + tc[su + i] + tc[su + b] + tc[qui + a] + tc[qui + i] + tc[qui + b] + tc[giu + a] + tc[giu + i] + tc[giu + b] + 4) / 9;
                    }
                }
            }
        }
        // Luce che cala da una parte
        if (fino(4) == 0) {
            int cala = tra(20, 90);
            for (int j = 0; j < h; j++) for (int i = 0; i < w; i++) ty[j * w + i] = ty[j * w + i] * (256 - i * cala / w) / 256;
        }
        // Grana
        int grana = GRANA[fino(6)];
        if (grana > 0) {
            for (int k = 0; k < n; k++) ty[k] = stringi(ty[k] + tra(-grana, grana));
            if (grana >= 3) {
                for (int k = 0; k < n; k++) {
                    tu[k] = stringi(tu[k] + tra(-1, 1));
                    tv[k] = stringi(tv[k] + tra(-1, 1));
                }
            }
        }

        // Le tre tabelle come le dà la fotocamera
        int cw = (w + 1) / 2, ch = (h + 1) / 2;
        y = new byte[n];
        u = new byte[cw * ch];
        v = new byte[cw * ch];
        for (int k = 0; k < n; k++) y[k] = (byte) stringi(ty[k]);
        for (int j = 0; j < ch; j++) {
            int a = Math.min(h - 1, j * 2) * w, b = Math.min(h - 1, j * 2 + 1) * w;
            for (int i = 0; i < cw; i++) {
                int c = Math.min(w - 1, i * 2), d = Math.min(w - 1, i * 2 + 1);
                u[j * cw + i] = (byte) stringi((tu[a + c] + tu[a + d] + tu[b + c] + tu[b + d] + 2) >> 2);
                v[j * cw + i] = (byte) stringi((tv[a + c] + tv[a + d] + tv[b + c] + tv[b + d] + 2) >> 2);
            }
        }

        // Mirino
        int doveSeme = fino(10);
        if (tipo == 12) doveSeme = 0;
        long sx8, sy8;
        if (doveSeme <= 6) {
            int j = primoR * 8 / 3;
            sx8 = primoX + tra(-j, j);
            sy8 = primoY + tra(-j, j);
        } else if (doveSeme == 7) {
            sx8 = tra(0, w * 8);
            sy8 = tra(0, h * 8);
        } else if (doveSeme == 8) {
            sx8 = primoX + primoR * 8 - 8;
            sy8 = primoY + tra(-8, 8);
        } else {
            int quale = fino(6);
            sx8 = quale == 0 ? 16 : quale == 1 ? (w - 2) * 8L : quale == 2 ? -40 : quale == 3 ? 20 : quale == 4 ? (w - 2) * 8L + 3 : w * 4L;
            sy8 = quale == 0 ? 16 : quale == 1 ? (h - 2) * 8L : quale == 2 ? h * 4L : quale == 3 ? 20 : quale == 4 ? (h - 2) * 8L + 3 : h * 4L;
            if (quale == 5) {
                sx = Float.NaN;
                sy = sy8 / 8f - 0.5f;
                return;
            }
        }
        sx = sx8 / 8f - 0.5f;
        sy = sy8 / 8f - 0.5f;
    }

    // ---- Stampa ----

    static long impasta(long hh, int valore) {
        return (hh ^ (valore & 0xFFFFFFFFL)) * 1099511628211L;
    }

    static String bit(float f) {
        return Integer.toHexString(Float.floatToRawIntBits(f));
    }

    static int[] zoneFuori = new int[Tinta.LATO * Tinta.LATO];
    static byte[] oggetto = new byte[Tinta.LATO * Tinta.LATO];
    static int[] misure = new int[5];

    static void caso(Tinta tinta, int idx, StringBuilder riga) {
        long hh = 0xcbf29ce484222325L;
        for (int k = 0; k < y.length; k++) hh = impasta(hh, y[k] & 0xFF);
        for (int k = 0; k < u.length; k++) hh = impasta(hh, u[k] & 0xFF);
        for (int k = 0; k < v.length; k++) hh = impasta(hh, v[k] & 0xFF);
        riga.append("caso ").append(idx).append(' ').append(w).append('x').append(h).append(" img=").append(Long.toHexString(hh));
        riga.append(" seme=").append(bit(sx)).append(',').append(bit(sy));
        tinta.limite = idx % 2 == 0 ? 0L : 100000L;
        boolean trovato = tinta.cerca(y, u, v, w, h, sx, sy);
        riga.append(" trovato=").append(trovato ? 1 : 0).append(" forma=").append(tinta.forma).append(" vertici=").append(tinta.vertici);
        riga.append(" livello=").append(tinta.livello).append(" area=").append(bit(tinta.area)).append(" contorno=");
        for (int i = 0; i < Tinta.MAX_VERTICI * 2; i++) riga.append(i > 0 ? "," : "").append(bit(tinta.contorno[i]));
        riga.append(" angoli=");
        for (int i = 0; i < 8; i++) riga.append(i > 0 ? "," : "").append(bit(tinta.angoli[i]));
        // Come in MisuraArActivity.cercaNelloSpazio
        riga.append(" poligono=");
        if (trovato) {
            boolean quattro = tinta.forma == Tinta.QUADRILATERO;
            int n = quattro ? 4 : tinta.vertici;
            if (n < 3 || n > Tinta.MAX_VERTICI) {
                riga.append("nessuno");
            } else {
                float[] da = quattro ? tinta.angoli : tinta.contorno;
                for (int i = 0; i < n * 2; i++) riga.append(i > 0 ? "," : "").append(bit(da[i] + 0.5f));
            }
        } else {
            riga.append("no");
        }
        riga.append('\n');
        for (int l = 0; l < 4; l++) {
            if ((Math.min(w, h) >> l) < 24) break;
            int esito = tinta.spia(y, u, v, w, h, sx, sy, l, zoneFuori, oggetto, misure);
            int n = misure[0] * misure[1];
            long hz = 0xcbf29ce484222325L, ho = 0xcbf29ce484222325L;
            for (int k = 0; k < n; k++) {
                hz = impasta(hz, zoneFuori[k]);
                ho = impasta(ho, oggetto[k]);
            }
            riga.append(" spia l=").append(l).append(" esito=").append(esito).append(" misure=").append(misure[0]).append(',').append(misure[1]).append(',').append(misure[2]).append(',').append(misure[3]).append(',').append(misure[4]);
            riga.append(" zone=").append(Long.toHexString(hz)).append(" oggetto=").append(Long.toHexString(ho)).append('\n');
        }
    }

    static void tempo(int larga, int alta, int quanti, int giri) {
        byte[][] ys = new byte[quanti][], us = new byte[quanti][], vs = new byte[quanti][];
        float[] xs = new float[quanti], zs = new float[quanti];
        for (int i = 0; i < quanti; i++) {
            genera(i, larga, alta);
            ys[i] = y;
            us[i] = u;
            vs[i] = v;
            xs[i] = sx;
            zs[i] = sy;
        }
        Tinta tinta = new Tinta();
        tinta.limite = 0L;
        long peggio = 0, somma = 0;
        int trovati = 0;
        // I primi giri scaldano la macchina di Java e non si contano
        for (int g = -5; g < giri; g++) {
            for (int i = 0; i < quanti; i++) {
                long t0 = System.nanoTime();
                boolean ok = tinta.cerca(ys[i], us[i], vs[i], larga, alta, xs[i], zs[i]);
                long dt = System.nanoTime() - t0;
                if (g < 0) continue;
                somma += dt;
                if (dt > peggio) peggio = dt;
                if (g == 0 && ok) trovati++;
            }
        }
        System.out.printf(java.util.Locale.ROOT, "Java  %dx%d: %.3f ms per immagine in media, %.3f la peggiore (%d immagini, %d giri, trovati %d)%n", larga, alta, somma / 1e6 / (quanti * (double) giri), peggio / 1e6, quanti, giri, trovati);
    }

    public static void main(String[] a) {
        if (a.length > 0 && a[0].equals("tempo")) {
            tempo(640, 480, 110, 10);
            tempo(1280, 960, 36, 5);
            tempo(1920, 1440, 12, 5);
            return;
        }
        Tinta tinta = new Tinta();
        StringBuilder riga = new StringBuilder();
        java.io.PrintStream esce = new java.io.PrintStream(new java.io.BufferedOutputStream(new java.io.FileOutputStream(java.io.FileDescriptor.out), 1 << 16), false);
        int idx = 0;
        for (int[] t : TAVOLA) {
            for (int k = 0; k < t[2]; k++, idx++) {
                genera(idx, t[0], t[1]);
                riga.setLength(0);
                caso(tinta, idx, riga);
                esce.print(riga);
            }
        }
        esce.println("casi " + idx);
        esce.flush();
    }
}
