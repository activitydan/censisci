import UIKit
import ARKit
import SceneKit
import AVFoundation

/// Un punto fissato nello spazio (metri) e, se si sa, com'è girata la superficie su cui poggia.
final class PuntoFisso {
    var p: [Float]
    var n: [Float]?
    /// Ricorda com'è l'immagine attorno al punto, per riportarlo sulla superficie quando il telefono si sposta.
    var aggancio: Aggancio?

    init(_ p: [Float], _ n: [Float]?) {
        self.p = p
        self.n = n
    }
}

/// Una misura tra due punti. Il valore resta quello preso: cambia solo se si sposta uno dei due punti.
final class MisuraAR {
    let a: PuntoFisso
    let b: PuntoFisso
    var cm: Float
    var circa = false

    init(_ a: PuntoFisso, _ b: PuntoFisso) {
        self.a = a
        self.b = b
        cm = MisuraAR.tra(a.p, b.p) * 100
    }

    func rifai() {
        cm = MisuraAR.tra(a.p, b.p) * 100
    }

    static func tra(_ a: [Float], _ b: [Float]) -> Float {
        let x = a[0] - b[0], y = a[1] - b[1], z = a[2] - b[2]
        return (x * x + y * y + z * z).squareRoot()
    }
}

/// Come si scrive una misura: sotto il metro in centimetri con un decimale, sopra in metri con due.
func scriviMisura(_ cm: Float) -> String {
    let testo = cm < 100 ? String(format: "%.1f cm", Double(cm)) : String(format: "%.2f m", Double(cm) / 100)
    return testo.replacingOccurrences(of: ".", with: ",")
}

/// Una misura solo indicativa: senza decimali, con il segno di circa.
func scriviCirca(_ cm: Float) -> String {
    let testo = cm < 100 ? String(format: "≈ %.0f cm", Double(cm)) : String(format: "≈ %.1f m", Double(cm) / 100)
    return testo.replacingOccurrences(of: ".", with: ",")
}

/// Lo strato trasparente sopra la fotocamera: cornice del formato, griglia, mirino, forma riconosciuta,
/// linee delle misure con il valore, lente durante il ritocco.
final class StratoQuote: UIView {
    struct Linea {
        let a: CGPoint
        let b: CGPoint
        let testo: String
        let viva: Bool
    }

    var linee: [Linea] = []
    var mirino: CGPoint?
    var mirinoValido = false
    /// La forma riconosciuta: quattro angoli sullo schermo, il contorno vero se non è un rettangolo, e le due misure.
    var sagoma: [CGPoint] = []
    var contorno: [CGPoint] = []
    var sagomaLargo = ""
    var sagomaAlto = ""
    /// Il riquadro che finirà nella foto.
    var cornice = CGRect.zero
    var griglia = false
    /// Durante il ritocco: il punto che si sta spostando, l'immagine ferma da ingrandire e di quanto è già ingrandita.
    var lente: CGPoint?
    var fermoImmagine: UIImage?
    var zoom: CGFloat = 1

    override init(frame: CGRect) {
        super.init(frame: frame)
        isOpaque = false
        backgroundColor = .clear
        contentMode = .redraw
    }

    required init?(coder: NSCoder) { fatalError("non usato") }

    override func draw(_ rect: CGRect) {
        guard let ctx = UIGraphicsGetCurrentContext() else { return }
        let giallo = UIColor(red: 1, green: 0.84, blue: 0.2, alpha: 1)
        let scuro = UIColor.black.withAlphaComponent(0.55)

        // Fuori dal riquadro della foto l'immagine si scurisce
        if cornice.width > 0, cornice != bounds {
            ctx.setFillColor(UIColor.black.withAlphaComponent(0.55).cgColor)
            ctx.fill(CGRect(x: 0, y: 0, width: bounds.width, height: cornice.minY))
            ctx.fill(CGRect(x: 0, y: cornice.maxY, width: bounds.width, height: bounds.maxY - cornice.maxY))
            ctx.fill(CGRect(x: 0, y: cornice.minY, width: cornice.minX, height: cornice.height))
            ctx.fill(CGRect(x: cornice.maxX, y: cornice.minY, width: bounds.maxX - cornice.maxX, height: cornice.height))
        }
        if griglia, cornice.width > 0 {
            ctx.setStrokeColor(UIColor.white.withAlphaComponent(0.45).cgColor)
            ctx.setLineWidth(1)
            for i in 1...2 {
                let x = cornice.minX + cornice.width * CGFloat(i) / 3
                let y = cornice.minY + cornice.height * CGFloat(i) / 3
                ctx.move(to: CGPoint(x: x, y: cornice.minY))
                ctx.addLine(to: CGPoint(x: x, y: cornice.maxY))
                ctx.move(to: CGPoint(x: cornice.minX, y: y))
                ctx.addLine(to: CGPoint(x: cornice.maxX, y: y))
            }
            ctx.strokePath()
        }

        if sagoma.count == 4, lente == nil {
            let giro = contorno.count >= 3 ? contorno : sagoma
            for (largo, colore) in [(CGFloat(5), scuro), (CGFloat(2.5), giallo)] {
                ctx.setLineJoin(.round)
                ctx.setLineWidth(largo)
                ctx.setStrokeColor(colore.cgColor)
                ctx.move(to: giro[0])
                for p in giro.dropFirst() { ctx.addLine(to: p) }
                ctx.closePath()
                ctx.strokePath()
            }
            if contorno.count >= 3 {
                // Attorno a un tondo o a un triangolo, il riquadro che dà larghezza e altezza
                ctx.setLineWidth(1.5)
                ctx.setStrokeColor(giallo.withAlphaComponent(0.8).cgColor)
                ctx.setLineDash(phase: 0, lengths: [6, 5])
                ctx.move(to: sagoma[0])
                for p in sagoma.dropFirst() { ctx.addLine(to: p) }
                ctx.closePath()
                ctx.strokePath()
                ctx.setLineDash(phase: 0, lengths: [])
            }
            etichetta(sagomaLargo, CGPoint(x: (sagoma[0].x + sagoma[1].x) / 2, y: (sagoma[0].y + sagoma[1].y) / 2), ctx)
            etichetta(sagomaAlto, CGPoint(x: (sagoma[0].x + sagoma[3].x) / 2, y: (sagoma[0].y + sagoma[3].y) / 2), ctx)
        }

        for l in linee {
            // Filo scuro sotto e chiaro sopra: si legge su qualsiasi sfondo
            ctx.setLineCap(.round)
            ctx.setStrokeColor(scuro.cgColor)
            ctx.setLineWidth(5)
            ctx.move(to: l.a)
            ctx.addLine(to: l.b)
            ctx.strokePath()
            ctx.setStrokeColor((l.viva ? giallo : UIColor.white).cgColor)
            ctx.setLineWidth(2.5)
            if l.viva { ctx.setLineDash(phase: 0, lengths: [8, 6]) }
            ctx.move(to: l.a)
            ctx.addLine(to: l.b)
            ctx.strokePath()
            ctx.setLineDash(phase: 0, lengths: [])
            for p in [l.a, l.b] {
                ctx.setFillColor(scuro.cgColor)
                ctx.fillEllipse(in: CGRect(x: p.x - 8, y: p.y - 8, width: 16, height: 16))
                ctx.setFillColor((l.viva ? giallo : UIColor.white).cgColor)
                ctx.fillEllipse(in: CGRect(x: p.x - 5.5, y: p.y - 5.5, width: 11, height: 11))
            }
            etichetta(l.testo, CGPoint(x: (l.a.x + l.b.x) / 2, y: (l.a.y + l.b.y) / 2), ctx)
        }

        if let m = mirino, lente == nil {
            let colore = mirinoValido ? UIColor.white : UIColor.white.withAlphaComponent(0.45)
            ctx.setStrokeColor(UIColor.black.withAlphaComponent(0.5).cgColor)
            ctx.setLineWidth(4)
            ctx.strokeEllipse(in: CGRect(x: m.x - 18, y: m.y - 18, width: 36, height: 36))
            ctx.setStrokeColor(colore.cgColor)
            ctx.setLineWidth(2)
            ctx.strokeEllipse(in: CGRect(x: m.x - 18, y: m.y - 18, width: 36, height: 36))
            ctx.setFillColor(colore.cgColor)
            ctx.fillEllipse(in: CGRect(x: m.x - 2.5, y: m.y - 2.5, width: 5, height: 5))
        }

        if let p = lente, let immagine = fermoImmagine {
            // La lente sta in alto; se il punto è lì sotto, passa in basso
            let raggio: CGFloat = 64
            let ingrandisce: CGFloat = 2.5 * zoom
            let alto = p.y > raggio * 2 + safeAreaInsets.top + 90
            let c = CGPoint(x: bounds.midX, y: alto ? safeAreaInsets.top + 80 + raggio : bounds.maxY - safeAreaInsets.bottom - 150 - raggio)
            let cerchio = CGRect(x: c.x - raggio, y: c.y - raggio, width: raggio * 2, height: raggio * 2)
            // L'immagine ferma è quella senza zoom: il punto, in lei, sta più vicino al centro
            let q = CGPoint(x: bounds.midX + (p.x - bounds.midX) / zoom, y: bounds.midY + (p.y - bounds.midY) / zoom)
            ctx.saveGState()
            ctx.addEllipse(in: cerchio)
            ctx.clip()
            ctx.setFillColor(UIColor.black.cgColor)
            ctx.fill(cerchio)
            immagine.draw(in: CGRect(x: c.x - q.x * ingrandisce, y: c.y - q.y * ingrandisce, width: bounds.width * ingrandisce, height: bounds.height * ingrandisce))
            ctx.restoreGState()
            ctx.setStrokeColor(UIColor.white.cgColor)
            ctx.setLineWidth(3)
            ctx.strokeEllipse(in: cerchio)
            ctx.setLineWidth(1.5)
            ctx.setStrokeColor(giallo.cgColor)
            ctx.move(to: CGPoint(x: c.x - 12, y: c.y))
            ctx.addLine(to: CGPoint(x: c.x + 12, y: c.y))
            ctx.move(to: CGPoint(x: c.x, y: c.y - 12))
            ctx.addLine(to: CGPoint(x: c.x, y: c.y + 12))
            ctx.strokePath()
        }
    }

    private func etichetta(_ testo: String, _ centro: CGPoint, _ ctx: CGContext) {
        guard !testo.isEmpty else { return }
        let scritta = NSAttributedString(string: testo, attributes: [
            .font: UIFont.systemFont(ofSize: 15, weight: .semibold),
            .foregroundColor: UIColor.white
        ])
        let misura = scritta.size()
        let fondo = CGRect(x: centro.x - misura.width / 2 - 8, y: centro.y - misura.height / 2 - 4, width: misura.width + 16, height: misura.height + 8)
        ctx.setFillColor(UIColor(red: 0.043, green: 0.071, blue: 0.149, alpha: 0.85).cgColor)
        ctx.addPath(UIBezierPath(roundedRect: fondo, cornerRadius: fondo.height / 2).cgPath)
        ctx.fillPath()
        scritta.draw(at: CGPoint(x: fondo.minX + 8, y: fondo.minY + 4))
    }
}

/// Un'etichetta con un po' di margine attorno al testo.
private final class Riga: UILabel {
    override func drawText(in rect: CGRect) {
        super.drawText(in: rect.inset(by: UIEdgeInsets(top: 8, left: 14, bottom: 8, right: 14)))
    }

    override var intrinsicContentSize: CGSize {
        let s = super.intrinsicContentSize
        return CGSize(width: s.width + 28, height: s.height + 16)
    }
}

/// Come il telefono guarda la scena in un fotogramma, nei numeri che usano i conti presi da Android:
/// matrici 4×4 per colonne, lo schermo senza zoom in punti.
private struct Sguardo {
    var vista = [Float](repeating: 0, count: 16)
    var proiezione = [Float](repeating: 0, count: 16)
    var vp = [Float](repeating: 0, count: 16)
    var occhio = [Float](repeating: 0, count: 3)
    var largo: Float = 0
    var alto: Float = 0
    /// Dove cadono sullo schermo senza zoom, in coordinate da -1 a 1, tre angoli dell'immagine della fotocamera.
    var carta = [Float](repeating: 0, count: 6)
}

private func stendi(_ m: simd_float4x4) -> [Float] {
    var numeri = [Float](repeating: 0, count: 16)
    for colonna in 0..<4 {
        for riga in 0..<4 { numeri[colonna * 4 + riga] = m[colonna][riga] }
    }
    return numeri
}

private func finiti(_ v: [Float]) -> Bool {
    for x in v where !x.isFinite { return false }
    return true
}

/// Quello che la mira ha trovato sotto un punto dello schermo.
private struct Colpo {
    var p: [Float]
    var n: [Float]?
    var distanza: Float
    /// Vero su una superficie che il telefono ha già riconosciuto per intero.
    var suPiano: Bool
}

/// Quello che serve alla ricerca della forma, copiato dal fotogramma: gira su un altro filo.
private struct Ricerca {
    var lumi: [UInt8] = []
    var coloreU: [UInt8] = []
    var coloreV: [UInt8] = []
    var largo = 0
    var alto = 0
    var semeX: Float = 0
    var semeY: Float = 0
    var fondo: [Float] = []
    var fondoLargo = 0
    var fondoAlto = 0
    var sguardo = Sguardo()
    var mira = [Float](repeating: 0, count: 3)
    var avanti = [Float](repeating: 0, count: 3)
    var distanza: Float = 0
    var suPiano = false
    var puntoPiano = [Float](repeating: 0, count: 3)
    var normalePiano = [Float](repeating: 0, count: 3)
}

/// La forma trovata da una ricerca: il riquadro nello spazio, com'è girata, e il contorno vero se non è un rettangolo.
private struct Forma {
    var trovata = false
    var senzaDistanza = false
    var mondo = [Float](repeating: 0, count: 12)
    var normale = [Float](repeating: 0, count: 3)
    var suPiano = false
    var circa = false
    var vertici = 0
    var contorno = [Float](repeating: 0, count: Tinta.MAX_VERTICI * 3)
}

/// Il misuratore in realtà aumentata: si mira col cerchio al centro, il + fissa un punto, due punti fanno una misura.
/// Riconosce da solo la forma dell'oggetto sotto il mirino e ne propone larghezza e altezza.
/// Allo scatto consegna la foto con le misure, dove cadono sulla foto e dove stanno nello spazio.
final class MisuraARViewController: UIViewController, ARSessionDelegate {
    /// Chiamata una volta sola: con l'esito dello scatto (nullo se si esce senza scattare) e il formato scelto.
    var allaFine: (([String: Any]?, String) -> Void)?
    /// Il formato da cui partire, con i nomi che usa la pagina.
    var formatoIniziale: String?
    /// Dice se il telefono si sta spostando in fretta (in auto): lo sa chi legge la posizione.
    var inMovimento: (() -> Bool)?

    private static let FORMA_REGGE: Int64 = 1200

    private let scena = ARSCNView()
    private let fermoVista = UIImageView()
    private let quote = StratoQuote()
    private let stato = Riga()
    private let piu = UIButton(type: .system)
    private let scatto = UIButton(type: .system)
    private let annulla = UIButton(type: .system)
    private let chiudi = UIButton(type: .system)
    private let torcia = UIButton(type: .system)
    private let tastoZoom = UIButton(type: .system)
    private let tastoGriglia = UIButton(type: .system)
    private let tastoFormato = UIButton(type: .system)
    private let prendi = UIButton(type: .system)
    /// Compare solo quando il sensore di profondità sta davvero dando le sue letture.
    private let sensore = Riga()

    private var misure: [MisuraAR] = []
    private var aperto: PuntoFisso?
    private var mira: Colpo?
    /// Il fotogramma tenuto fermo mentre si trascina un punto.
    private var fermo: ARFrame?
    private var sguardoFermo = Sguardo()
    private var trascinato: (misura: Int, secondo: Bool)?
    private var scarto = CGPoint.zero
    private var finito = false
    private var torciaAccesa = false
    private var segue = false
    private var motivo = "Avvio della fotocamera…"
    private var zoom: CGFloat = 1
    private var zoomAlPizzico: CGFloat = 1
    private var formato = Formato.INTERO
    private var altaRisoluzione = false

    // L'immagine rimpicciolita del fotogramma in corso, per l'aggancio dei punti e per la ricerca della forma
    private let fotoOra = Aggancio.Foto()
    private var fotoDelTempo: TimeInterval = -1
    private var fotoBuona = false

    // La forma riconosciuta
    private let cercatore = DispatchQueue(label: "it.rilievo.app.forma", qos: .userInitiated)
    private let tinta = Tinta()
    private let sagoma = Sagoma()
    private var cercaInCorso = false
    private var ultimaCerca: Int64 = 0
    private var fineCerca: Int64 = 0
    private var formaNuova: Forma?
    private var formaMondo = [Float](repeating: 0, count: 12)
    private var formaNormale = [Float](repeating: 0, count: 3)
    private var formaContorno = [Float](repeating: 0, count: Tinta.MAX_VERTICI * 3)
    private var formaVertici = 0
    private var formaConferme = 0
    private var formaVista: Int64 = 0
    private var formaCirca = false
    private var formaSuPiano = false
    private var vistaSenzaDistanza: Int64 = 0
    private var presaForma: [Aggancio] = []
    private var presaAvviata = false
    private var presaInizio = [Float](repeating: 0, count: 12)
    private var presaOcchio = [Float](repeating: 0, count: 3)
    private var fattoreForma: Float = 1
    private var fattoreCerto = false
    // Quello che della forma si vede adesso sullo schermo
    private var sagomaPronta = false
    private var sagomaCirca = false
    private var sagomaLargo: Float = 0
    private var sagomaAlto: Float = 0
    private var sagomaAffinata = false
    private var sagomaDaAffinare = false
    private var senzaDistanza = false

    override var supportedInterfaceOrientations: UIInterfaceOrientationMask { .portrait }
    override var prefersStatusBarHidden: Bool { true }
    override var prefersHomeIndicatorAutoHidden: Bool { true }

    private func adesso() -> Int64 { Int64(CACurrentMediaTime() * 1000) }

    // MARK: - Schermata

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = .black
        view.clipsToBounds = true
        formato = Formato.daNome(formatoIniziale)

        for v in [scena, fermoVista, quote] as [UIView] {
            v.translatesAutoresizingMaskIntoConstraints = false
            view.addSubview(v)
            NSLayoutConstraint.activate([
                v.topAnchor.constraint(equalTo: view.topAnchor),
                v.bottomAnchor.constraint(equalTo: view.bottomAnchor),
                v.leadingAnchor.constraint(equalTo: view.leadingAnchor),
                v.trailingAnchor.constraint(equalTo: view.trailingAnchor)
            ])
        }
        scena.session.delegate = self
        scena.automaticallyUpdatesLighting = false
        scena.rendersContinuously = true
        fermoVista.contentMode = .scaleAspectFill
        fermoVista.isHidden = true

        stato.numberOfLines = 0
        stato.textAlignment = .center
        stato.font = .systemFont(ofSize: 15, weight: .medium)
        stato.textColor = .white
        stato.backgroundColor = UIColor(red: 0.043, green: 0.071, blue: 0.149, alpha: 0.75)
        stato.layer.cornerRadius = 14
        stato.layer.masksToBounds = true
        stato.translatesAutoresizingMaskIntoConstraints = false
        view.addSubview(stato)

        tondo(chiudi, "xmark", 44, "Esci dal misuratore")
        tondo(torcia, "flashlight.off.fill", 44, "Torcia")
        tondo(tastoZoom, nil, 44, "Zoom")
        tondo(tastoGriglia, "grid", 44, "Griglia")
        tondo(tastoFormato, nil, 44, "Formato della foto")
        tondo(annulla, "arrow.uturn.backward", 48, "Annulla l'ultimo punto")
        tondo(piu, "plus", 72, "Fissa il punto")
        tondo(scatto, "camera.fill", 56, "Scatta la foto con le misure")
        piu.backgroundColor = .white
        piu.tintColor = UIColor(red: 0.043, green: 0.071, blue: 0.149, alpha: 1)
        for b in [tastoZoom, tastoFormato] {
            b.titleLabel?.font = .systemFont(ofSize: 13, weight: .semibold)
            b.setTitleColor(.white, for: .normal)
        }
        tastoZoom.setTitle("1×", for: .normal)
        tastoFormato.setTitle(Formato.ETICHETTE[formato], for: .normal)

        prendi.setTitle("Prendi questa forma", for: .normal)
        prendi.setTitleColor(UIColor(red: 0.043, green: 0.071, blue: 0.149, alpha: 1), for: .normal)
        prendi.titleLabel?.font = .systemFont(ofSize: 15, weight: .semibold)
        prendi.backgroundColor = UIColor(red: 1, green: 0.84, blue: 0.2, alpha: 1)
        prendi.layer.cornerRadius = 24
        prendi.contentEdgeInsets = UIEdgeInsets(top: 0, left: 20, bottom: 0, right: 20)
        prendi.translatesAutoresizingMaskIntoConstraints = false
        prendi.isHidden = true
        view.addSubview(prendi)

        sensore.text = "Sensore di profondità attivo"
        sensore.font = .systemFont(ofSize: 12, weight: .medium)
        sensore.textColor = .white
        sensore.backgroundColor = UIColor(red: 0.043, green: 0.071, blue: 0.149, alpha: 0.75)
        sensore.layer.cornerRadius = 14
        sensore.layer.masksToBounds = true
        sensore.translatesAutoresizingMaskIntoConstraints = false
        sensore.isHidden = true
        view.addSubview(sensore)

        let guida = view.safeAreaLayoutGuide
        NSLayoutConstraint.activate([
            chiudi.topAnchor.constraint(equalTo: guida.topAnchor, constant: 12),
            chiudi.leadingAnchor.constraint(equalTo: guida.leadingAnchor, constant: 12),
            torcia.topAnchor.constraint(equalTo: guida.topAnchor, constant: 12),
            torcia.trailingAnchor.constraint(equalTo: guida.trailingAnchor, constant: -12),
            tastoFormato.topAnchor.constraint(equalTo: torcia.bottomAnchor, constant: 8),
            tastoFormato.trailingAnchor.constraint(equalTo: torcia.trailingAnchor),
            tastoZoom.topAnchor.constraint(equalTo: tastoFormato.bottomAnchor, constant: 8),
            tastoZoom.trailingAnchor.constraint(equalTo: torcia.trailingAnchor),
            tastoGriglia.topAnchor.constraint(equalTo: tastoZoom.bottomAnchor, constant: 8),
            tastoGriglia.trailingAnchor.constraint(equalTo: torcia.trailingAnchor),
            stato.topAnchor.constraint(equalTo: guida.topAnchor, constant: 12),
            stato.leadingAnchor.constraint(greaterThanOrEqualTo: chiudi.trailingAnchor, constant: 8),
            stato.trailingAnchor.constraint(lessThanOrEqualTo: torcia.leadingAnchor, constant: -8),
            stato.centerXAnchor.constraint(equalTo: guida.centerXAnchor),
            piu.centerXAnchor.constraint(equalTo: guida.centerXAnchor),
            piu.bottomAnchor.constraint(equalTo: guida.bottomAnchor, constant: -24),
            annulla.centerYAnchor.constraint(equalTo: piu.centerYAnchor),
            annulla.leadingAnchor.constraint(equalTo: guida.leadingAnchor, constant: 24),
            scatto.centerYAnchor.constraint(equalTo: piu.centerYAnchor),
            scatto.trailingAnchor.constraint(equalTo: guida.trailingAnchor, constant: -24),
            prendi.centerXAnchor.constraint(equalTo: guida.centerXAnchor),
            prendi.bottomAnchor.constraint(equalTo: piu.topAnchor, constant: -16),
            prendi.heightAnchor.constraint(equalToConstant: 48),
            sensore.topAnchor.constraint(equalTo: chiudi.bottomAnchor, constant: 8),
            sensore.leadingAnchor.constraint(equalTo: chiudi.leadingAnchor)
        ])

        chiudi.addTarget(self, action: #selector(toccaChiudi), for: .touchUpInside)
        torcia.addTarget(self, action: #selector(toccaTorcia), for: .touchUpInside)
        tastoZoom.addTarget(self, action: #selector(toccaZoom), for: .touchUpInside)
        tastoGriglia.addTarget(self, action: #selector(toccaGriglia), for: .touchUpInside)
        tastoFormato.addTarget(self, action: #selector(toccaFormato), for: .touchUpInside)
        annulla.addTarget(self, action: #selector(toccaAnnulla), for: .touchUpInside)
        piu.addTarget(self, action: #selector(toccaPiu), for: .touchUpInside)
        scatto.addTarget(self, action: #selector(toccaScatto), for: .touchUpInside)
        prendi.addTarget(self, action: #selector(toccaPrendi), for: .touchUpInside)

        let dito = UIPanGestureRecognizer(target: self, action: #selector(trascina(_:)))
        dito.maximumNumberOfTouches = 1
        quote.addGestureRecognizer(dito)
        quote.addGestureRecognizer(UIPinchGestureRecognizer(target: self, action: #selector(pizzica(_:))))

        if AVCaptureDevice.default(for: .video)?.hasTorch != true { torcia.isHidden = true }
        aggiornaComandi()
    }

    private func tondo(_ b: UIButton, _ simbolo: String?, _ lato: CGFloat, _ voce: String) {
        if let simbolo = simbolo {
            b.setImage(UIImage(systemName: simbolo, withConfiguration: UIImage.SymbolConfiguration(pointSize: lato * 0.4, weight: .semibold)), for: .normal)
        }
        b.tintColor = .white
        b.backgroundColor = UIColor(red: 0.043, green: 0.071, blue: 0.149, alpha: 0.7)
        b.layer.cornerRadius = lato / 2
        b.layer.borderWidth = 1
        b.layer.borderColor = UIColor.white.withAlphaComponent(0.7).cgColor
        b.accessibilityLabel = voce
        b.translatesAutoresizingMaskIntoConstraints = false
        view.addSubview(b)
        NSLayoutConstraint.activate([b.widthAnchor.constraint(equalToConstant: lato), b.heightAnchor.constraint(equalToConstant: lato)])
    }

    override func viewDidLayoutSubviews() {
        super.viewDidLayoutSubviews()
        aggiornaCornice()
    }

    override func viewWillAppear(_ animated: Bool) {
        super.viewWillAppear(animated)
        let c = ARWorldTrackingConfiguration()
        c.planeDetection = [.horizontal, .vertical]
        c.isAutoFocusEnabled = true
        // Con il sensore di profondità (iPhone Pro) le superfici si leggono anche senza girare attorno
        if ARWorldTrackingConfiguration.supportsSceneReconstruction(.mesh) { c.sceneReconstruction = .mesh }
        if ARWorldTrackingConfiguration.supportsFrameSemantics(.sceneDepth) { c.frameSemantics.insert(.sceneDepth) }
        // Dove il telefono lo permette, allo scatto si chiede una foto più grande di quella che si vede scorrere
        if let grande = ARWorldTrackingConfiguration.recommendedVideoFormatForHighResolutionFrameCapturing {
            c.videoFormat = grande
            altaRisoluzione = true
        }
        scena.session.run(c)
        UIApplication.shared.isIdleTimerDisabled = true
    }

    override func viewWillDisappear(_ animated: Bool) {
        super.viewWillDisappear(animated)
        accendi(false)
        scena.session.pause()
        UIApplication.shared.isIdleTimerDisabled = false
    }

    // MARK: - Fotogrammi

    func session(_ session: ARSession, didUpdate frame: ARFrame) {
        // Durante il ritocco l'immagine è ferma: i fotogrammi nuovi non si guardano
        guard fermo == nil, !finito else { return }
        leggiStato(frame.camera)
        let conSensore = frame.sceneDepth != nil
        if sensore.isHidden == conSensore { sensore.isHidden = !conSensore }
        let sguardo = guarda(frame)
        let centro = CGPoint(x: quote.bounds.midX, y: quote.bounds.midY)
        mira = segue ? colpisci(centro, frame) : nil
        if segue {
            riaggancia(frame, sguardo)
            forma(frame, sguardo)
        } else {
            formaConferme = 0
            sagomaPronta = false
        }
        ridisegna(sguardo)
    }

    func session(_ session: ARSession, didFailWithError error: Error) {
        guard !finito else { return }
        segue = false
        motivo = "La realtà aumentata si è fermata: esci e riapri il misuratore"
        aggiornaComandi()
    }

    private func leggiStato(_ camera: ARCamera) {
        switch camera.trackingState {
        case .normal:
            segue = true
            motivo = ""
        case .notAvailable:
            segue = false
            motivo = "Avvio della fotocamera…"
        case .limited(let perche):
            segue = false
            switch perche {
            case .initializing: motivo = "Muovi piano il telefono per riconoscere lo spazio"
            case .excessiveMotion: motivo = "Più piano: il telefono non riesce a seguire"
            case .insufficientFeatures: motivo = "Poca luce o superficie senza dettagli: inquadra anche quello che c'è attorno"
            case .relocalizing: motivo = "Sto ritrovando la posizione: inquadra dove eri prima"
            @unknown default: motivo = "Muovi piano il telefono"
            }
        }
    }

    /// Come il telefono guarda la scena in questo fotogramma.
    private func guarda(_ frame: ARFrame) -> Sguardo {
        var s = Sguardo()
        let dim = quote.bounds.size
        let camera = frame.camera
        let v = camera.viewMatrix(for: .portrait)
        let p = camera.projectionMatrix(for: .portrait, viewportSize: dim, zNear: 0.05, zFar: 100)
        s.vista = stendi(v)
        s.proiezione = stendi(p)
        s.vp = stendi(p * v)
        let o = camera.transform.columns.3
        s.occhio = [o.x, o.y, o.z]
        s.largo = Float(dim.width)
        s.alto = Float(dim.height)
        // Tre angoli dell'immagine della fotocamera (in alto a sinistra, in alto a destra, in basso a sinistra) sullo schermo
        let sulloSchermo = frame.displayTransform(for: .portrait, viewportSize: dim)
        let angoli = [CGPoint(x: 0, y: 0), CGPoint(x: 1, y: 0), CGPoint(x: 0, y: 1)]
        for (i, a) in angoli.enumerated() {
            let q = a.applying(sulloSchermo)
            s.carta[i * 2] = Float(q.x) * 2 - 1
            s.carta[i * 2 + 1] = 1 - Float(q.y) * 2
        }
        return s
    }

    /// Toglie lo zoom a un punto dello schermo: dove starebbe con l'immagine a grandezza normale.
    private func senzaZoom(_ p: CGPoint) -> CGPoint {
        let c = CGPoint(x: quote.bounds.midX, y: quote.bounds.midY)
        return CGPoint(x: c.x + (p.x - c.x) / zoom, y: c.y + (p.y - c.y) / zoom)
    }

    /// Il punto dello spazio che sta sotto un punto dello schermo, guardando con il fotogramma dato.
    private func colpisci(_ schermo: CGPoint, _ frame: ARFrame) -> Colpo? {
        let dim = quote.bounds.size
        guard dim.width > 0, dim.height > 0 else { return nil }
        let vero = senzaZoom(schermo)
        // Dallo schermo all'immagine della fotocamera, che è ritagliata e girata rispetto allo schermo
        let versoImmagine = frame.displayTransform(for: .portrait, viewportSize: dim).inverted()
        let n = CGPoint(x: vero.x / dim.width, y: vero.y / dim.height).applying(versoImmagine)
        guard n.x >= 0, n.x <= 1, n.y >= 0, n.y <= 1 else { return nil }
        let occhio = simd_make_float3(frame.camera.transform.columns.3)
        // Prima le superfici già riconosciute, che sono le più sicure; poi quelle stimate sul momento
        let bersagli: [ARRaycastQuery.Target] = [.existingPlaneGeometry, .estimatedPlane]
        for (quale, bersaglio) in bersagli.enumerated() {
            let domanda = frame.raycastQuery(from: n, allowing: bersaglio, alignment: .any)
            guard let r = scena.session.raycast(domanda).first else { continue }
            let p = simd_make_float3(r.worldTransform.columns.3)
            let lontano = simd_distance(p, occhio)
            guard lontano > 0.08, lontano < 60, p.x.isFinite, p.y.isFinite, p.z.isFinite else { continue }
            var normale = simd_make_float3(r.worldTransform.columns.1)
            let lunga = simd_length(normale)
            guard lunga > 0.5 else { return Colpo(p: [p.x, p.y, p.z], n: nil, distanza: lontano, suPiano: false) }
            normale /= lunga
            // La normale guarda sempre verso il telefono
            if simd_dot(normale, occhio - p) < 0 { normale = -normale }
            return Colpo(p: [p.x, p.y, p.z], n: [normale.x, normale.y, normale.z], distanza: lontano, suPiano: quale == 0)
        }
        return nil
    }

    /// Dove cade sullo schermo, con lo zoom, un punto dello spazio. Nullo se sta dietro al telefono.
    private func proietta(_ p: [Float], _ s: Sguardo) -> CGPoint? {
        let m = s.vp
        let x = m[0] * p[0] + m[4] * p[1] + m[8] * p[2] + m[12]
        let y = m[1] * p[0] + m[5] * p[1] + m[9] * p[2] + m[13]
        let w = m[3] * p[0] + m[7] * p[1] + m[11] * p[2] + m[15]
        guard w > 0.02 else { return nil }
        let z = Float(zoom)
        let sx = (x / w * z + 1) / 2 * s.largo
        let sy = (1 - y / w * z) / 2 * s.alto
        guard sx.isFinite, sy.isFinite else { return nil }
        return CGPoint(x: CGFloat(sx), y: CGFloat(sy))
    }

    private func ridisegna(_ s: Sguardo) {
        var linee: [StratoQuote.Linea] = []
        for m in misure {
            if let a = proietta(m.a.p, s), let b = proietta(m.b.p, s) {
                linee.append(StratoQuote.Linea(a: a, b: b, testo: m.circa ? scriviCirca(m.cm) : scriviMisura(m.cm), viva: false))
            }
        }
        if let primo = aperto, let ora = mira, let a = proietta(primo.p, s), let b = proietta(ora.p, s) {
            linee.append(StratoQuote.Linea(a: a, b: b, testo: scriviMisura(MisuraAR.tra(primo.p, ora.p) * 100), viva: true))
        }
        quote.linee = linee
        quote.mirino = CGPoint(x: quote.bounds.midX, y: quote.bounds.midY)
        quote.mirinoValido = mira != nil
        quote.zoom = zoom
        if !sagomaPronta || fermo != nil {
            quote.sagoma = []
            quote.contorno = []
        }
        quote.setNeedsDisplay()
        aggiornaComandi()
    }

    private func aggiornaCornice() {
        var r = [Int](repeating: 0, count: 4)
        let w = Int(quote.bounds.width.rounded())
        let h = Int(quote.bounds.height.rounded())
        guard w > 0, h > 0 else { return }
        Formato.riquadro(formato, w, h, &r)
        quote.cornice = CGRect(x: r[0], y: r[1], width: r[2], height: r[3])
        quote.setNeedsDisplay()
    }

    private func inAttesa(_ p: PuntoFisso) -> Bool {
        guard let a = p.aggancio else { return false }
        return a.avviato() && !a.certa() && !a.finito()
    }

    private func aggiornaComandi() {
        let valori = misure.map { $0.circa ? scriviCirca($0.cm) : scriviMisura($0.cm) }.joined(separator: " · ")
        let prese = misure.count == 1 ? "Misura presa: \(valori)" : "\(misure.count) misure prese: \(valori)"
        let viaggia = inMovimento?() ?? false
        var daAgganciare = false
        for m in misure where inAttesa(m.a) || inAttesa(m.b) { daAgganciare = true }
        let testo: String
        if fermo != nil {
            testo = "Immagine ferma: porta il punto dove vuoi e alza il dito"
        } else if !segue {
            if misure.isEmpty {
                testo = viaggia ? "Sei in movimento: così le misure non reggono. Fermati per misurare" : motivo
            } else {
                testo = "\(prese). " + (viaggia ? "Sei in movimento, il telefono non segue lo spazio" : motivo)
            }
        } else if viaggia && misure.isEmpty && aperto == nil {
            testo = "Sei in movimento: così le misure non reggono. Fermati per misurare"
        } else if aperto != nil {
            testo = mira == nil ? "Inquadra la superficie dove finisce la misura" : "Porta il cerchio sul secondo punto e tocca +"
        } else if misure.isEmpty && sagomaPronta && sagomaCirca {
            testo = "Oggetto lontano: misure indicative. Scatta per salvarle, o avvicinati per misure precise"
        } else if misure.isEmpty && sagomaPronta && sagomaDaAffinare {
            testo = "Oggetto riconosciuto: sposta un poco il telefono di lato per misure più precise, poi scatta"
        } else if misure.isEmpty && sagomaPronta {
            testo = (sagomaAffinata ? "Oggetto riconosciuto, misure verificate" : "Oggetto riconosciuto") + ": scatta per salvarne le misure, o tocca «Prendi questa forma» per ritoccarle"
        } else if misure.isEmpty && senzaDistanza {
            testo = "Vedo l'oggetto ma non quanto è lontano: avvicinati, o muovi piano il telefono di lato"
        } else if misure.isEmpty {
            testo = mira == nil ? "Inquadra l'oggetto: cerco la superficie" : "Porta il cerchio sul primo punto e tocca +"
        } else if daAgganciare {
            testo = "\(prese). Sposta un poco il telefono di lato: la attacco alla superficie"
        } else {
            testo = "\(prese). Scatta, oppure aggiungine un'altra con +"
        }
        if stato.text != testo { stato.text = testo }
        let puoSegnare = fermo == nil && segue && mira != nil
        piu.isEnabled = puoSegnare
        piu.alpha = puoSegnare ? 1 : 0.45
        let puoAnnullare = fermo == nil && (aperto != nil || !misure.isEmpty)
        annulla.isEnabled = puoAnnullare
        annulla.alpha = puoAnnullare ? 1 : 0.45
        let puoScattare = fermo == nil && aperto == nil && scena.session.currentFrame != nil
        scatto.isEnabled = puoScattare
        scatto.alpha = puoScattare ? 1 : 0.45
        // Una forma solo indicativa non si prende per ritoccarla: i suoi punti starebbero su un piano supposto
        prendi.isHidden = !(sagomaPronta && !sagomaCirca && fermo == nil && segue && aperto == nil)
    }

    // MARK: - Immagine del fotogramma

    /// L'immagine del fotogramma rimpicciolita a circa 640 punti sul lato lungo, in luce, con quello che serve a
    /// sapere dove cade in lei un punto dello spazio. Si prepara una volta sola per fotogramma.
    private func fotoDi(_ frame: ARFrame, _ s: Sguardo) -> Aggancio.Foto? {
        if fotoDelTempo == frame.timestamp { return fotoBuona ? fotoOra : nil }
        fotoDelTempo = frame.timestamp
        fotoBuona = false
        fotoOra.pronta = false
        let pixel = frame.capturedImage
        guard CVPixelBufferGetPlaneCount(pixel) >= 2 else { return nil }
        CVPixelBufferLockBaseAddress(pixel, .readOnly)
        defer { CVPixelBufferUnlockBaseAddress(pixel, .readOnly) }
        guard let base = CVPixelBufferGetBaseAddressOfPlane(pixel, 0) else { return nil }
        let grande = CVPixelBufferGetWidthOfPlane(pixel, 0)
        let grandeAlto = CVPixelBufferGetHeightOfPlane(pixel, 0)
        let riga = CVPixelBufferGetBytesPerRowOfPlane(pixel, 0)
        let f = max(1, Int((Float(max(grande, grandeAlto)) / 640).rounded()))
        let w = grande / f
        let h = grandeAlto / f
        guard w >= 64, h >= 64 else { return nil }
        if fotoOra.lumi.count < w * h { fotoOra.lumi = [UInt8](repeating: 0, count: w * h) }
        let da = base.assumingMemoryBound(to: UInt8.self)
        let quadratino = f * f
        fotoOra.lumi.withUnsafeMutableBufferPointer { fuori in
            for j in 0..<h {
                for i in 0..<w {
                    var somma = 0
                    for b in 0..<f {
                        let r = da + (j * f + b) * riga + i * f
                        for a in 0..<f { somma += Int(r[a]) }
                    }
                    fuori[j * w + i] = UInt8(somma / quadratino)
                }
            }
        }
        fotoOra.largo = w
        fotoOra.alto = h
        fotoOra.carta = s.carta
        fotoOra.vista = s.vista
        fotoOra.proiezione = s.proiezione
        fotoOra.occhio = s.occhio
        fotoBuona = fotoOra.prepara()
        return fotoBuona ? fotoOra : nil
    }

    // MARK: - Punti attaccati alla superficie

    /// Fa ricordare a un punto appena fissato, o appena spostato, com'è l'immagine attorno a lui.
    private func attacca(_ punto: PuntoFisso, _ frame: ARFrame, _ s: Sguardo) {
        let a = Aggancio()
        if let foto = fotoDi(frame, s), a.avvia(foto, punto.p) {
            punto.aggancio = a
        } else {
            punto.aggancio = nil
        }
    }

    /// A ogni fotogramma nuovo: ogni punto fissato controlla, da come lo si vede adesso, quanto è lontano davvero.
    /// Se la distanza presa quando lo si è fissato era sbagliata, il punto scorre lungo la sua linea di mira fin
    /// sulla superficie, e la misura si rifà.
    private func riaggancia(_ frame: ARFrame, _ s: Sguardo) {
        var punti: [PuntoFisso] = []
        if let p = aperto { punti.append(p) }
        for m in misure {
            punti.append(m.a)
            punti.append(m.b)
        }
        var serve = false
        for p in punti {
            if let a = p.aggancio, !a.finito() { serve = true }
        }
        guard serve, let foto = fotoDi(frame, s) else { return }
        var nuovo = [Float](repeating: 0, count: 3)
        for p in punti {
            guard let a = p.aggancio, !a.finito() else { continue }
            guard a.guarda(foto), a.certa() else { continue }
            a.punto(&nuovo)
            guard finiti(nuovo), MisuraAR.tra(nuovo, p.p) >= 0.0015 else { continue }
            p.p = nuovo
            // Si rifanno solo le misure che poggiano sul punto che si è mosso
            for m in misure where m.a === p || m.b === p { m.rifai() }
        }
    }

    // MARK: - Forma dell'oggetto

    /// A ogni fotogramma: accoglie l'esito dell'ultima ricerca, ne fa partire un'altra se è il momento,
    /// e mette sullo schermo la forma se è stata vista almeno due volte.
    private func forma(_ frame: ARFrame, _ s: Sguardo) {
        let ora = adesso()
        // Con una misura in corso o già presa la forma non si propone: c'è chi sta misurando a mano
        let cercabile = misure.isEmpty && aperto == nil
        if let trovata = formaNuova {
            formaNuova = nil
            if cercabile { accogli(trovata, ora, s) }
        }
        sagomaPronta = false
        senzaDistanza = false
        guard cercabile else {
            formaConferme = 0
            return
        }
        cercaForma(frame, s, ora)
        if formaConferme >= 2 && ora - formaVista < MisuraARViewController.FORMA_REGGE {
            seguiForma(frame, s)
            mostraForma(s)
        }
        if !sagomaPronta && mira == nil && ora - vistaSenzaDistanza < MisuraARViewController.FORMA_REGGE { senzaDistanza = true }
    }

    /// Fa partire, se è il momento, la ricerca dell'oggetto attorno al mirino: copia l'immagine rimpicciolita, i suoi
    /// colori, la profondità se il telefono la dà, e quello che serve per riportare nello spazio i punti trovati.
    private func cercaForma(_ frame: ARFrame, _ s: Sguardo, _ ora: Int64) {
        if cercaInCorso || ora - ultimaCerca < 220 || ora - fineCerca < 120 { return }
        guard let foto = fotoDi(frame, s) else { return }
        var r = Ricerca()
        guard Mira.direzione(s.vista, s.proiezione, s.largo / 2, s.alto / 2, s.largo, s.alto, &r.mira) else { return }
        let w = foto.largo
        let h = foto.alto
        r.lumi = foto.lumi
        r.largo = w
        r.alto = h

        // I due colori, a metà della luce
        let pixel = frame.capturedImage
        CVPixelBufferLockBaseAddress(pixel, .readOnly)
        let mezzoLargo = (w + 1) / 2
        let mezzoAlto = (h + 1) / 2
        var colori = false
        if let base = CVPixelBufferGetBaseAddressOfPlane(pixel, 1) {
            let largoColore = CVPixelBufferGetWidthOfPlane(pixel, 1)
            let altoColore = CVPixelBufferGetHeightOfPlane(pixel, 1)
            let riga = CVPixelBufferGetBytesPerRowOfPlane(pixel, 1)
            let f = max(1, CVPixelBufferGetWidthOfPlane(pixel, 0) / max(1, w))
            if largoColore > 0, altoColore > 0 {
                let da = base.assumingMemoryBound(to: UInt8.self)
                r.coloreU = [UInt8](repeating: 128, count: mezzoLargo * mezzoAlto)
                r.coloreV = [UInt8](repeating: 128, count: mezzoLargo * mezzoAlto)
                for j in 0..<mezzoAlto {
                    let riga0 = da + min(altoColore - 1, j * f) * riga
                    for i in 0..<mezzoLargo {
                        let q = min(largoColore - 1, i * f) * 2
                        r.coloreU[j * mezzoLargo + i] = riga0[q]
                        r.coloreV[j * mezzoLargo + i] = riga0[q + 1]
                    }
                }
                colori = true
            }
        }
        CVPixelBufferUnlockBaseAddress(pixel, .readOnly)
        guard colori else { return }

        // Dove cade il mirino nell'immagine: il centro dello schermo, che lo zoom non sposta
        let dim = quote.bounds.size
        let versoImmagine = frame.displayTransform(for: .portrait, viewportSize: dim).inverted()
        let seme = CGPoint(x: 0.5, y: 0.5).applying(versoImmagine)
        r.semeX = Float(seme.x) * Float(w)
        r.semeY = Float(seme.y) * Float(h)
        guard r.semeX >= 0, r.semeX < Float(w), r.semeY >= 0, r.semeY < Float(h) else { return }

        // La profondità di tutto il fotogramma, dove c'è il sensore: dice come sta nello spazio l'oggetto intero
        if let fondo = frame.sceneDepth?.depthMap, CVPixelBufferGetPixelFormatType(fondo) == kCVPixelFormatType_DepthFloat32 {
            CVPixelBufferLockBaseAddress(fondo, .readOnly)
            let fw = CVPixelBufferGetWidth(fondo)
            let fh = CVPixelBufferGetHeight(fondo)
            let riga = CVPixelBufferGetBytesPerRow(fondo)
            if fw >= 8, fh >= 8, let base = CVPixelBufferGetBaseAddress(fondo) {
                r.fondo = [Float](repeating: 0, count: fw * fh)
                for j in 0..<fh {
                    let da = (base + j * riga).assumingMemoryBound(to: Float32.self)
                    for i in 0..<fw { r.fondo[j * fw + i] = da[i] }
                }
                r.fondoLargo = fw
                r.fondoAlto = fh
            }
            CVPixelBufferUnlockBaseAddress(fondo, .readOnly)
        }

        r.sguardo = s
        r.avanti = [-s.vista[2], -s.vista[6], -s.vista[10]]
        if let m = mira {
            r.distanza = m.distanza
            if m.suPiano, let n = m.n {
                r.suPiano = true
                r.puntoPiano = m.p
                r.normalePiano = n
            }
        }
        cercaInCorso = true
        ultimaCerca = ora
        cercatore.async { [weak self] in
            guard let io = self else { return }
            var esito = Forma()
            io.cercaNelloSpazio(r, &esito)
            DispatchQueue.main.async {
                io.formaNuova = esito
                io.fineCerca = io.adesso()
                io.cercaInCorso = false
            }
        }
    }

    /// Nel filo della ricerca: la linea di mira di un punto dell'immagine rimpicciolita.
    private func raggio(_ r: Ricerca, _ x: Float, _ y: Float, _ fuori: inout [Float]) -> Bool {
        let u = x / Float(r.largo)
        let v = y / Float(r.alto)
        let c = r.sguardo.carta
        let nx = c[0] + u * (c[2] - c[0]) + v * (c[4] - c[0])
        let ny = c[1] + u * (c[3] - c[1]) + v * (c[5] - c[1])
        let s = r.sguardo
        return Mira.direzione(s.vista, s.proiezione, (nx + 1) / 2 * s.largo, (1 - ny) / 2 * s.alto, s.largo, s.alto, &fuori)
    }

    private func lungo(_ punti: [Float], _ a: Int, _ b: Int) -> Float {
        let x = punti[a * 3] - punti[b * 3]
        let y = punti[a * 3 + 1] - punti[b * 3 + 1]
        let z = punti[a * 3 + 2] - punti[b * 3 + 2]
        return (x * x + y * y + z * z).squareRoot()
    }

    /// Nel filo della ricerca: trova l'oggetto nell'immagine e ne ricava la forma e le misure nello spazio.
    private func cercaNelloSpazio(_ r: Ricerca, _ esito: inout Forma) {
        let largo = r.largo
        let alto = r.alto
        let occhio = r.sguardo.occhio

        // 1. La sagoma nell'immagine. Prima dal colore, che riconosce anche tondi e triangoli e gli oggetti piccoli perché
        // lontani; poi dai bordi dritti, che servono per i tabelloni pieni di scritte, dove il colore non è uno solo
        var poligono: [Float]
        var n: Int
        var quattro: Bool
        var daBordi = false
        tinta.limite = 700
        if tinta.cerca(r.lumi, r.coloreU, r.coloreV, largo, alto, r.semeX - 0.5, r.semeY - 0.5) {
            quattro = tinta.forma == Tinta.QUADRILATERO
            n = quattro ? 4 : tinta.vertici
            if n < 3 || n > Tinta.MAX_VERTICI { return }
            poligono = [Float](repeating: 0, count: n * 2)
            for i in 0..<(n * 2) { poligono[i] = (quattro ? tinta.angoli[i] : tinta.contorno[i]) + 0.5 }
        } else {
            // Per i bordi dritti bastano 320 punti sul lato lungo: ogni punto è la media di un quadratino
            let f = max(1, Int((Float(max(largo, alto)) / 320).rounded()))
            let w = largo / f
            let h = alto / f
            guard w >= 16, h >= 16 else { return }
            var grigi = [UInt8](repeating: 0, count: w * h)
            for j in 0..<h {
                for i in 0..<w {
                    var somma = 0
                    for b in 0..<f {
                        let k = (j * f + b) * largo + i * f
                        for a in 0..<f { somma += Int(r.lumi[k + a]) }
                    }
                    grigi[j * w + i] = UInt8(somma / (f * f))
                }
            }
            guard sagoma.cerca(grigi, w, h, r.semeX / Float(f) - 0.5, r.semeY / Float(f) - 0.5) else { return }
            quattro = true
            daBordi = true
            n = 4
            poligono = [Float](repeating: 0, count: 8)
            for i in 0..<8 { poligono[i] = (sagoma.angoli[i] + 0.5) * Float(f) }
        }
        var minX = Float.greatestFiniteMagnitude, maxX = -Float.greatestFiniteMagnitude
        var minY = Float.greatestFiniteMagnitude, maxY = -Float.greatestFiniteMagnitude
        var gx: Float = 0, gy: Float = 0
        for i in 0..<n {
            let x = poligono[i * 2]
            let y = poligono[i * 2 + 1]
            minX = min(minX, x)
            maxX = max(maxX, x)
            minY = min(minY, y)
            maxY = max(maxY, y)
            gx += x / Float(n)
            gy += y / Float(n)
        }
        let cortoPunti = min(maxX - minX, maxY - minY)
        if !(cortoPunti >= 8) { return }
        var raggi = [Float](repeating: 0, count: n * 3)
        var uno = [Float](repeating: 0, count: 3)
        for i in 0..<n {
            if !raggio(r, poligono[i * 2], poligono[i * 2 + 1], &uno) { return }
            for k in 0..<3 { raggi[i * 3 + k] = uno[k] }
        }

        // 2. Il piano su cui sta
        var centro = [Float](repeating: 0, count: 3)
        var normale = [Float](repeating: 0, count: 3)
        // I punti del contorno nello spazio, contati dall'occhio
        var contati = [Float](repeating: 0, count: n * 3)
        var trovato = false
        // Si conosce davvero il piano, e non solo la distanza
        var sicuro = false
        var daProspettiva = false
        if r.suPiano {
            // Un piano che il telefono ha già riconosciuto sotto il mirino
            centro = r.puntoPiano
            normale = r.normalePiano
            trovato = true
            sicuro = true
        }
        if !trovato && r.fondoLargo > 0 {
            // La profondità letta su tutto l'oggetto: quella del sensore è una misura vera, ci si fida
            let come = dalFondo(r, poligono, n, minX, minY, maxX, maxY, gx, gy, &centro, &normale)
            if come != Piano.NIENTE {
                trovato = true
                sicuro = come != Piano.DISTANZA
            }
        }
        if !trovato && r.distanza > 0 && quattro {
            // Quattro angoli e la distanza del mirino: se la forma è grande nell'inquadratura, com'è girata lo dice la prospettiva
            var corto = Float.greatestFiniteMagnitude
            for i in 0..<4 {
                let j = (i + 1) % 4
                let dx = poligono[j * 2] - poligono[i * 2]
                let dy = poligono[j * 2 + 1] - poligono[i * 2 + 1]
                corto = min(corto, (dx * dx + dy * dy).squareRoot())
            }
            if corto >= 0.14 * Float(max(largo, alto)) && Sagoma.parallelogramma(raggi, &contati) && Sagoma.scala(&contati, r.mira, r.distanza, &normale) && Sagoma.storta(contati) <= 4 {
                trovato = true
                sicuro = true
                daProspettiva = true
            }
        }
        if !trovato && r.distanza > 0 {
            // Si conosce solo la distanza: l'oggetto si prende in piedi, di fronte, com'è quasi sempre
            for k in 0..<3 { centro[k] = occhio[k] + r.mira[k] * r.distanza }
            Piano.inPiedi(r.mira, &normale)
            trovato = true
        }
        if !trovato {
            // Si vede, ma non si sa quanto è lontano. I bordi dritti da soli non bastano a dirlo un oggetto
            esito.senzaDistanza = !daBordi
            return
        }
        // I bordi dritti si trovano anche su siepi, muri e finestre: valgono solo dove il piano è conosciuto davvero
        if daBordi && !sicuro { return }
        if !daProspettiva {
            for i in 0..<n {
                if !Piano.incontra(raggi, i, occhio, centro, normale, &contati, i * 3) { return }
            }
        }

        // 3. Le misure
        let v = r.sguardo.vista
        let destra: [Float] = [v[0], v[4], v[8]]
        let su: [Float] = [v[1], v[5], v[9]]
        var angoli = [Float](repeating: 0, count: 12)
        var rettangolo = false
        if quattro {
            let l1 = lungo(contati, 0, 1)
            let l2 = lungo(contati, 0, 3)
            let l3 = lungo(contati, 2, 3)
            let l4 = lungo(contati, 1, 2)
            // Un oggetto a quattro lati ha gli angoli retti e i lati opposti uguali
            rettangolo = Sagoma.storta(contati) <= 8 && abs(l1 - l3) <= 0.12 * l1 && abs(l2 - l4) <= 0.12 * l2
        }
        // Se nello spazio i bordi dritti non fanno un rettangolo, sono di altro
        if daBordi && !rettangolo { return }
        if rettangolo {
            Sagoma.ordina(contati, destra, su, &angoli)
        } else if !Piano.riquadro(contati, n, normale, destra, su, &angoli) {
            // Tondi, triangoli, forme viste di sbieco: larghezza e altezza sono quelle del riquadro che li contiene
            return
        }
        let larga = lungo(angoli, 0, 1)
        let alta = lungo(angoli, 0, 3)
        if !(larga >= 0.05 && alta >= 0.05 && larga <= 12 && alta <= 12) { return }
        var mx: Float = 0, my: Float = 0, mz: Float = 0
        for i in 0..<4 {
            mx += angoli[i * 3] / 4
            my += angoli[i * 3 + 1] / 4
            mz += angoli[i * 3 + 2] / 4
        }
        let lontano = (mx * mx + my * my + mz * mz).squareRoot()
        for i in 0..<12 { esito.mondo[i] = angoli[i] + occhio[i % 3] }
        if !rettangolo {
            esito.vertici = n
            for i in 0..<(n * 3) { esito.contorno[i] = contati[i] + occhio[i % 3] }
        }
        esito.normale = normale
        esito.suPiano = r.suPiano
        // Indicative: senza conoscere il piano, da lontano, o quando nell'immagine l'oggetto è proprio piccolo
        esito.circa = !sicuro || lontano > (r.suPiano ? 8 : 5) || cortoPunti < 0.04 * Float(max(largo, alto))
        esito.trovata = finiti(esito.mondo) && finiti(esito.normale)
    }

    /// Nel filo della ricerca: legge la profondità in una griglia di punti dentro la sagoma (un poco in dentro, per non
    /// prendere lo sfondo oltre il bordo) e cerca il piano che passa in mezzo ai punti. Vedi Piano.adatta.
    private func dalFondo(_ r: Ricerca, _ poligono: [Float], _ n: Int, _ minX: Float, _ minY: Float, _ maxX: Float, _ maxY: Float, _ gx: Float, _ gy: Float, _ centro: inout [Float], _ normale: inout [Float]) -> Int {
        let lato = 14
        var stretto = [Float](repeating: 0, count: n * 2)
        for i in 0..<n {
            stretto[i * 2] = gx + 0.82 * (poligono[i * 2] - gx)
            stretto[i * 2 + 1] = gy + 0.82 * (poligono[i * 2 + 1] - gy)
        }
        var punti = [Float](repeating: 0, count: lato * lato * 3)
        var uno = [Float](repeating: 0, count: 3)
        var quanti = 0
        let occhio = r.sguardo.occhio
        for j in 0..<lato {
            for i in 0..<lato {
                let x = minX + (Float(i) + 0.5) / Float(lato) * (maxX - minX)
                let y = minY + (Float(j) + 0.5) / Float(lato) * (maxY - minY)
                if !Piano.dentro(stretto, n, x, y) { continue }
                // La profondità guarda la stessa scena dell'immagine, solo con meno punti
                let u = x / Float(r.largo)
                let v = y / Float(r.alto)
                if !(u >= 0 && u < 1 && v >= 0 && v < 1) { continue }
                // Metri dal piano della fotocamera; zero o non un numero dove il telefono non sa
                let metri = r.fondo[Int(v * Float(r.fondoAlto)) * r.fondoLargo + Int(u * Float(r.fondoLargo))]
                if !(metri >= 0.08 && metri <= 60) { continue }
                if !raggio(r, x, y, &uno) { continue }
                let coseno = uno[0] * r.avanti[0] + uno[1] * r.avanti[1] + uno[2] * r.avanti[2]
                if !(coseno > 0.2) { continue }
                let d = metri / coseno
                punti[quanti * 3] = occhio[0] + uno[0] * d
                punti[quanti * 3 + 1] = occhio[1] + uno[1] * d
                punti[quanti * 3 + 2] = occhio[2] + uno[2] * d
                quanti += 1
            }
        }
        var lavoro = [Float](repeating: 0, count: max(1, quanti))
        return Piano.adatta(punti, quanti, occhio, &centro, &normale, &lavoro)
    }

    /// Prende quello che una ricerca ha trovato: se è la forma di prima la affina, se è un'altra ricomincia a contare.
    private func accogli(_ f: Forma, _ ora: Int64, _ s: Sguardo) {
        if f.senzaDistanza { vistaSenzaDistanza = ora }
        if !f.trovata { return }
        var stessa = formaConferme > 0 && ora - formaVista < MisuraARViewController.FORMA_REGGE
        if stessa {
            // Da lontano la distanza trema, e con lei dove cadono gli angoli: la tolleranza cresce con la distanza
            let primo: [Float] = [f.mondo[0], f.mondo[1], f.mondo[2]]
            let tolleranza = 0.15 * lungo(f.mondo, 0, 2) + 0.06 * MisuraAR.tra(s.occhio, primo)
            for i in 0..<4 where stessa {
                let x = f.mondo[i * 3] - formaMondo[i * 3]
                let y = f.mondo[i * 3 + 1] - formaMondo[i * 3 + 1]
                let z = f.mondo[i * 3 + 2] - formaMondo[i * 3 + 2]
                stessa = (x * x + y * y + z * z).squareRoot() <= tolleranza
            }
        }
        if stessa {
            // La stessa forma vista più volte: la media toglie il tremolio
            for i in 0..<12 { formaMondo[i] += 0.4 * (f.mondo[i] - formaMondo[i]) }
            let nx = formaNormale[0] + 0.4 * (f.normale[0] - formaNormale[0])
            let ny = formaNormale[1] + 0.4 * (f.normale[1] - formaNormale[1])
            let nz = formaNormale[2] + 0.4 * (f.normale[2] - formaNormale[2])
            let lunga = (nx * nx + ny * ny + nz * nz).squareRoot()
            if lunga > 0.5 { formaNormale = [nx / lunga, ny / lunga, nz / lunga] }
            if formaConferme < 100 { formaConferme += 1 }
        } else {
            formaMondo = f.mondo
            formaNormale = f.normale
            formaConferme = 1
            // Una forma nuova: quello che si era imparato guardando quella di prima non vale più
            presaAvviata = false
            fattoreForma = 1
            fattoreCerto = false
        }
        formaSuPiano = f.suPiano
        formaCirca = f.circa
        formaVertici = f.vertici
        formaContorno = f.contorno
        formaVista = ora
    }

    /// Mette sullo schermo la forma riconosciuta, se è tutta davanti al telefono e il mirino ci sta dentro.
    private func mostraForma(_ s: Sguardo) {
        var sullo: [CGPoint] = []
        for i in 0..<4 {
            guard let q = proietta([formaMondo[i * 3], formaMondo[i * 3 + 1], formaMondo[i * 3 + 2]], s) else { return }
            sullo.append(q)
        }
        // Il mirino deve stare dentro la forma: dalla stessa parte di tutti e quattro i lati
        let cx = quote.bounds.midX
        let cy = quote.bounds.midY
        var verso = 0
        for i in 0..<4 {
            let j = (i + 1) % 4
            let lato = (sullo[j].x - sullo[i].x) * (cy - sullo[i].y) - (sullo[j].y - sullo[i].y) * (cx - sullo[i].x)
            let segno = lato > 0 ? 1 : -1
            if verso == 0 { verso = segno } else if segno != verso { return }
        }
        // Se la forma è stata guardata da più punti, valgono le misure corrette così
        sagomaLargo = (fattoreCerto ? lungo(presaInizio, 0, 1) * fattoreForma : lungo(formaMondo, 0, 1)) * 100
        sagomaAlto = (fattoreCerto ? lungo(presaInizio, 0, 3) * fattoreForma : lungo(formaMondo, 0, 3)) * 100
        sagomaAffinata = fattoreCerto
        sagomaDaAffinare = !fattoreCerto && presaAvviata && !formaCirca
        sagomaPronta = true
        sagomaCirca = formaCirca
        var giro: [CGPoint] = []
        if formaVertici >= 3 {
            // Il contorno vero, per gli oggetti che non sono rettangoli
            for i in 0..<formaVertici {
                guard let q = proietta([formaContorno[i * 3], formaContorno[i * 3 + 1], formaContorno[i * 3 + 2]], s) else {
                    giro = []
                    break
                }
                giro.append(q)
            }
        }
        quote.sagoma = sullo
        quote.contorno = giro
        quote.sagomaLargo = sagomaCirca ? scriviCirca(sagomaLargo) : scriviMisura(sagomaLargo)
        quote.sagomaAlto = sagomaCirca ? scriviCirca(sagomaAlto) : scriviMisura(sagomaAlto)
    }

    /// Un angolo della forma nello spazio: corretto, se la forma è stata guardata da più punti.
    private func angoloForma(_ quale: Int) -> [Float] {
        var fuori = [Float](repeating: 0, count: 3)
        for k in 0..<3 {
            fuori[k] = fattoreCerto ? presaOcchio[k] + (presaInizio[quale * 3 + k] - presaOcchio[k]) * fattoreForma : formaMondo[quale * 3 + k]
        }
        return fuori
    }

    /// A ogni fotogramma in cui la forma è sullo schermo: i suoi quattro angoli si ritrovano nell'immagine nuova e, appena
    /// il telefono si è spostato abbastanza, dicono quanto è lontana davvero. La distanza presa all'inizio è una stima,
    /// e sbaglia facilmente di due o tre parti su cento: di tanto sbaglierebbero larghezza e altezza.
    private func seguiForma(_ frame: ARFrame, _ s: Sguardo) {
        if formaCirca { return }
        guard let foto = fotoDi(frame, s) else { return }
        if !presaAvviata {
            presaInizio = formaMondo
            presaOcchio = s.occhio
            presaForma = []
            var partiti = 0
            for i in 0..<4 {
                let a = Aggancio()
                if a.avvia(foto, [presaInizio[i * 3], presaInizio[i * 3 + 1], presaInizio[i * 3 + 2]]) { partiti += 1 }
                presaForma.append(a)
            }
            presaAvviata = partiti >= 2
            return
        }
        var nuovo = false
        for a in presaForma where a.avviato() {
            if a.guarda(foto) { nuovo = true }
        }
        if !nuovo { return }
        var rapporti: [Float] = []
        for a in presaForma where a.avviato() && a.certa() { rapporti.append(a.rapporto()) }
        let n = rapporti.count
        if n < 2 { return }
        rapporti.sort()
        // Gli angoli devono essere d'accordo tra loro: se uno dice più vicino e uno più lontano, non si corregge niente
        if rapporti[n - 1] - rapporti[0] > 0.06 { return }
        let mezzo = n % 2 == 1 ? rapporti[n / 2] : (rapporti[n / 2 - 1] + rapporti[n / 2]) / 2
        if !(mezzo > 0.7 && mezzo < 1.4) { return }
        fattoreForma = mezzo
        fattoreCerto = true
    }

    /// Fissa la forma proposta: larghezza sul lato in basso, altezza su quello a sinistra, con l'angolo in comune.
    @objc private func toccaPrendi() {
        guard sagomaPronta, !sagomaCirca, fermo == nil else { return }
        UIImpactFeedbackGenerator(style: .medium).impactOccurred()
        let normale = finiti(formaNormale) ? formaNormale : nil
        let angoli = [0, 1, 3].map { PuntoFisso(angoloForma($0), normale) }
        guard angoli.allSatisfy({ finiti($0.p) }) else { return }
        let larga = MisuraAR(angoli[0], angoli[1])
        let alta = MisuraAR(angoli[0], angoli[2])
        // Valgono le misure che erano scritte sulla forma
        larga.cm = sagomaLargo
        alta.cm = sagomaAlto
        misure.append(larga)
        misure.append(alta)
        formaConferme = 0
        sagomaPronta = false
        if let frame = scena.session.currentFrame { ridisegna(guarda(frame)) }
    }

    // MARK: - Comandi

    @objc private func toccaPiu() {
        guard fermo == nil, let ora = mira, let frame = scena.session.currentFrame else { return }
        UIImpactFeedbackGenerator(style: .medium).impactOccurred()
        let s = guarda(frame)
        let punto = PuntoFisso(ora.p, ora.n)
        attacca(punto, frame, s)
        if let primo = aperto {
            guard MisuraAR.tra(primo.p, punto.p) > 0.002 else { return }
            misure.append(MisuraAR(primo, punto))
            aperto = nil
        } else {
            aperto = punto
        }
        ridisegna(s)
    }

    @objc private func toccaAnnulla() {
        if aperto != nil {
            aperto = nil
        } else if !misure.isEmpty {
            misure.removeLast()
        }
        if let frame = scena.session.currentFrame { ridisegna(guarda(frame)) }
    }

    @objc private func toccaChiudi() {
        guard !misure.isEmpty || aperto != nil else {
            esci(nil)
            return
        }
        let avviso = UIAlertController(title: "Uscire senza scattare?", message: "Le misure prese andranno perse.", preferredStyle: .alert)
        avviso.addAction(UIAlertAction(title: "Resta", style: .cancel))
        avviso.addAction(UIAlertAction(title: "Esci", style: .destructive) { _ in self.esci(nil) })
        present(avviso, animated: true)
    }

    @objc private func toccaTorcia() {
        accendi(!torciaAccesa)
    }

    private func accendi(_ si: Bool) {
        guard let camera = AVCaptureDevice.default(for: .video), camera.hasTorch else { return }
        guard si || torciaAccesa else { return }
        do {
            try camera.lockForConfiguration()
            camera.torchMode = si ? .on : .off
            camera.unlockForConfiguration()
            torciaAccesa = si
            let simbolo = si ? "flashlight.on.fill" : "flashlight.off.fill"
            torcia.setImage(UIImage(systemName: simbolo, withConfiguration: UIImage.SymbolConfiguration(pointSize: 17.6, weight: .semibold)), for: .normal)
        } catch {
            torciaAccesa = false
        }
    }

    @objc private func toccaZoom() {
        // Un tocco passa da 1× a 2× a 4× e poi torna a 1×
        metti(zoom < 1.5 ? 2 : zoom < 3 ? 4 : 1)
    }

    @objc private func pizzica(_ due: UIPinchGestureRecognizer) {
        guard fermo == nil else { return }
        if due.state == .began { zoomAlPizzico = zoom }
        if due.state == .began || due.state == .changed { metti(zoomAlPizzico * due.scale) }
    }

    /// Lo zoom ingrandisce l'immagine attorno al mirino, fino a sei volte; i punti restano dove sono nello spazio.
    private func metti(_ nuovo: CGFloat) {
        zoom = min(6, max(1, nuovo))
        scena.transform = CGAffineTransform(scaleX: zoom, y: zoom)
        fermoVista.transform = scena.transform
        let scritto = abs(zoom - zoom.rounded()) < 0.05 ? String(format: "%.0f×", Double(zoom)) : String(format: "%.1f×", Double(zoom)).replacingOccurrences(of: ".", with: ",")
        tastoZoom.setTitle(scritto, for: .normal)
        if let frame = scena.session.currentFrame, fermo == nil { ridisegna(guarda(frame)) }
    }

    @objc private func toccaGriglia() {
        quote.griglia.toggle()
        tastoGriglia.backgroundColor = quote.griglia ? UIColor(red: 0.169, green: 0.549, blue: 0.808, alpha: 1) : UIColor(red: 0.043, green: 0.071, blue: 0.149, alpha: 0.7)
        quote.setNeedsDisplay()
    }

    @objc private func toccaFormato() {
        formato = (formato + 1) % Formato.NOMI.count
        tastoFormato.setTitle(Formato.ETICHETTE[formato], for: .normal)
        aggiornaCornice()
    }

    private func esci(_ esito: [String: Any]?) {
        guard !finito else { return }
        finito = true
        let consegna = allaFine
        allaFine = nil
        let scelto = Formato.NOMI[formato]
        dismiss(animated: true) { consegna?(esito, scelto) }
    }

    // MARK: - Ritocco di un punto

    @objc private func trascina(_ dito: UIPanGestureRecognizer) {
        let dove = dito.location(in: quote)
        switch dito.state {
        case .began:
            guard let frame = scena.session.currentFrame else { return }
            let s = guarda(frame)
            // Il gesto parte un poco dopo il tocco: il punto si cerca dove il dito ha toccato all'inizio
            let mosso = dito.translation(in: quote)
            let inizio = CGPoint(x: dove.x - mosso.x, y: dove.y - mosso.y)
            var vicino: (misura: Int, secondo: Bool, schermo: CGPoint, quanto: CGFloat)?
            for (i, m) in misure.enumerated() {
                for (secondo, estremo) in [(false, m.a), (true, m.b)] {
                    guard let q = proietta(estremo.p, s) else { continue }
                    let quanto = hypot(q.x - inizio.x, q.y - inizio.y)
                    if quanto < 48, quanto < (vicino?.quanto ?? .greatestFiniteMagnitude) { vicino = (i, secondo, q, quanto) }
                }
            }
            guard let preso = vicino else { return }
            trascinato = (preso.misura, preso.secondo)
            // Il punto non salta sotto il dito: tiene la distanza che aveva al primo tocco
            scarto = CGPoint(x: preso.schermo.x - inizio.x, y: preso.schermo.y - inizio.y)
            fermo = frame
            sguardoFermo = s
            let immagine = scena.snapshot()
            fermoVista.image = immagine
            fermoVista.isHidden = false
            quote.fermoImmagine = immagine
            UIImpactFeedbackGenerator(style: .light).impactOccurred()
            sposta(dove)
        case .changed:
            sposta(dove)
        case .ended, .cancelled, .failed:
            guard let quale = trascinato else { return }
            // Il punto spostato ricorda da capo com'è l'immagine attorno a lui, vista dal fotogramma fermo
            if let frame = fermo, quale.misura < misure.count {
                let punto = quale.secondo ? misure[quale.misura].b : misure[quale.misura].a
                fotoDelTempo = -1
                attacca(punto, frame, sguardoFermo)
                fotoDelTempo = -1
            }
            trascinato = nil
            fermo = nil
            fermoVista.isHidden = true
            fermoVista.image = nil
            quote.lente = nil
            quote.fermoImmagine = nil
            if let frame = scena.session.currentFrame { ridisegna(guarda(frame)) } else { aggiornaComandi() }
        default:
            break
        }
    }

    private func sposta(_ dito: CGPoint) {
        guard let quale = trascinato, let frame = fermo, quale.misura < misure.count else { return }
        let m = misure[quale.misura]
        let punto = quale.secondo ? m.b : m.a
        let bersaglio = CGPoint(x: dito.x + scarto.x, y: dito.y + scarto.y)
        if let nuovo = colpisci(bersaglio, frame) {
            punto.p = nuovo.p
            punto.n = nuovo.n
            punto.aggancio = nil
            // Si rifanno tutte le misure che poggiano su quel punto: larghezza e altezza di una forma hanno un angolo in comune
            for altra in misure where altra.a === punto || altra.b === punto {
                altra.circa = false
                altra.rifai()
            }
        }
        quote.lente = proietta(punto.p, sguardoFermo) ?? bersaglio
        ridisegna(sguardoFermo)
    }

    // MARK: - Scatto

    @objc private func toccaScatto() {
        guard !finito, fermo == nil, let ora = scena.session.currentFrame else { return }
        UIImpactFeedbackGenerator(style: .medium).impactOccurred()
        scatto.isEnabled = false
        piu.isEnabled = false

        // Le misure da consegnare: quelle prese a mano; se non ce ne sono e sullo schermo c'è la forma riconosciuta,
        // le sue, larghezza poi altezza, come quando uno scanner prende da solo i bordi del foglio
        var daSalvare: [(cm: Double, circa: Bool, a: [Float], b: [Float], na: [Float]?, nb: [Float]?)] = []
        if misure.isEmpty && sagomaPronta {
            let normale = finiti(formaNormale) ? formaNormale : nil
            let primo = angoloForma(0)
            for (fine, valore) in [(1, sagomaLargo), (3, sagomaAlto)] {
                let cm = sagomaCirca ? Double(valore.rounded()) : Double((valore * 10).rounded()) / 10
                daSalvare.append((cm, sagomaCirca, primo, angoloForma(fine), normale, normale))
            }
        }
        for m in misure {
            let cm = m.circa ? Double(m.cm.rounded()) : Double((m.cm * 10).rounded()) / 10
            daSalvare.append((cm, m.circa, m.a.p, m.b.p, m.a.n, m.b.n))
        }
        let seguiva = segue
        let schermo = quote.bounds.size
        let cornice = quote.cornice
        let ingrandito = zoom

        let componi: (ARFrame) -> Void = { frame in
            DispatchQueue.global(qos: .userInitiated).async {
                let esito = MisuraARViewController.componi(frame, daSalvare, seguiva, schermo, cornice, ingrandito)
                DispatchQueue.main.async {
                    if let esito = esito {
                        self.esci(esito)
                    } else {
                        self.motivo = "La foto non è venuta: riprova"
                        self.aggiornaComandi()
                    }
                }
            }
        }
        if altaRisoluzione {
            // La foto grande arriva un attimo dopo, con la sua posizione del telefono: le misure si riportano su quella
            scena.session.captureHighResolutionFrame { grande, _ in
                DispatchQueue.main.async { componi(grande ?? ora) }
            }
        } else {
            componi(ora)
        }
    }

    /// La foto dritta, tagliata come la cornice sullo schermo, con le misure: dove cadono sulla foto e dove stanno nello spazio.
    private static func componi(_ frame: ARFrame, _ misure: [(cm: Double, circa: Bool, a: [Float], b: [Float], na: [Float]?, nb: [Float]?)], _ seguiva: Bool, _ schermo: CGSize, _ cornice: CGRect, _ zoom: CGFloat) -> [String: Any]? {
        let pixel = frame.capturedImage
        // Il sensore è coricato: l'immagine dritta ha larghezza e altezza scambiate
        let largo = CGFloat(CVPixelBufferGetHeight(pixel))
        let alto = CGFloat(CVPixelBufferGetWidth(pixel))
        guard largo > 0, alto > 0, schermo.width > 0, schermo.height > 0, cornice.width > 0, cornice.height > 0 else { return nil }

        // Sullo schermo l'immagine riempie tutto e ne resta fuori un pezzo ai lati; lo zoom e la cornice ne tengono il centro
        let scala = max(schermo.width / largo, schermo.height / alto)
        var tagliaLargo = min(largo, (cornice.width / scala / zoom).rounded())
        var tagliaAlto = min(alto, (cornice.height / scala / zoom).rounded())
        tagliaLargo = max(16, tagliaLargo)
        tagliaAlto = max(16, tagliaAlto)
        let riquadro = CGRect(x: ((largo - tagliaLargo) / 2).rounded(), y: ((alto - tagliaAlto) / 2).rounded(), width: tagliaLargo, height: tagliaAlto)

        var dritta = CIImage(cvPixelBuffer: pixel).oriented(.right)
        dritta = dritta.transformed(by: CGAffineTransform(translationX: -dritta.extent.minX, y: -dritta.extent.minY))
        var foto = dritta.cropped(to: riquadro).transformed(by: CGAffineTransform(translationX: -riquadro.minX, y: -riquadro.minY))
        // Una foto più grande di così non serve alla scheda e appesantisce l'app
        let lungo = max(tagliaLargo, tagliaAlto)
        var riduce: CGFloat = 1
        if lungo > 2400 {
            riduce = 2400 / lungo
            foto = foto.transformed(by: CGAffineTransform(scaleX: riduce, y: riduce))
        }
        let fotoLarga = Int((tagliaLargo * riduce).rounded(.down))
        let fotoAlta = Int((tagliaAlto * riduce).rounded(.down))
        guard fotoLarga > 0, fotoAlta > 0 else { return nil }
        foto = foto.cropped(to: CGRect(x: 0, y: 0, width: fotoLarga, height: fotoAlta))
        guard let colori = CGColorSpace(name: CGColorSpace.sRGB) else { return nil }
        let qualita = CIImageRepresentationOption(rawValue: kCGImageDestinationLossyCompressionQuality as String)
        guard let jpeg = CIContext().jpegRepresentation(of: foto, colorSpace: colori, options: [qualita: 0.9]) else { return nil }

        // La matrice, per colonne, che porta un punto dello spazio sull'immagine intera; poi si allarga di quanto si è tagliato
        let camera = frame.camera
        let dim = CGSize(width: largo, height: alto)
        let intera = stendi(camera.projectionMatrix(for: .portrait, viewportSize: dim, zNear: 0.05, zFar: 100) * camera.viewMatrix(for: .portrait))
        let kx = Float(largo / tagliaLargo)
        let ky = Float(alto / tagliaAlto)
        var vp = intera
        for i in 0..<16 { vp[i] = intera[i] * (i % 4 == 0 ? kx : i % 4 == 1 ? ky : 1) }

        func sullaFoto(_ p: [Float]) -> [String: Double]? {
            let w = vp[3] * p[0] + vp[7] * p[1] + vp[11] * p[2] + vp[15]
            guard w > 0.02 else { return nil }
            let x = ((vp[0] * p[0] + vp[4] * p[1] + vp[8] * p[2] + vp[12]) / w + 1) / 2
            let y = (1 - (vp[1] * p[0] + vp[5] * p[1] + vp[9] * p[2] + vp[13]) / w) / 2
            // Gli estremi si disegnano sulla foto solo se ci stanno dentro
            guard x >= 0, x <= 1, y >= 0, y <= 1 else { return nil }
            return ["x": Double(x), "y": Double(y)]
        }
        func terna(_ v: [Float]) -> [Double] { [Double(v[0]), Double(v[1]), Double(v[2])] }

        var elenco: [[String: Any]] = []
        for m in misure {
            var una: [String: Any] = ["cm": m.cm]
            if m.circa { una["circa"] = true }
            if seguiva, finiti(m.a), finiti(m.b), let a = sullaFoto(m.a), let b = sullaFoto(m.b) {
                una["a"] = a
                una["b"] = b
                var spazio: [String: Any] = ["a": terna(m.a), "b": terna(m.b)]
                if let n = m.na, finiti(n) { spazio["na"] = terna(n) }
                if let n = m.nb, finiti(n) { spazio["nb"] = terna(n) }
                una["spazio"] = spazio
            }
            elenco.append(una)
        }

        var esito: [String: Any] = [
            "foto": jpeg.base64EncodedString(),
            "larghezza": fotoLarga,
            "altezza": fotoAlta,
            "misure": elenco
        ]
        if seguiva, finiti(vp) { esito["vista"] = vp.map { Double($0) } }
        return esito
    }
}
