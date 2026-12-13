import UIKit
import ARKit
import SceneKit
import AVFoundation

/// Un punto fissato nello spazio (metri) e, se si sa, com'è girata la superficie su cui poggia.
struct PuntoAR {
    var p: simd_float3
    var n: simd_float3?
}

struct MisuraAR {
    var a: PuntoAR
    var b: PuntoAR
    var metri: Float { simd_distance(a.p, b.p) }
}

/// Come si scrive una misura: sotto il metro in centimetri con un decimale, sopra in metri con due.
func scriviMisura(_ metri: Float) -> String {
    let cm = Double(metri) * 100
    let testo = cm < 100 ? String(format: "%.1f cm", cm) : String(format: "%.2f m", cm / 100)
    return testo.replacingOccurrences(of: ".", with: ",")
}

/// Lo strato trasparente sopra la fotocamera: mirino, linee delle misure con il valore, lente durante il ritocco.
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
    /// Durante il ritocco: il punto che si sta spostando e l'immagine ferma da ingrandire.
    var lente: CGPoint?
    var fermoImmagine: UIImage?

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

        for l in linee {
            // Filo scuro sotto e chiaro sopra: si legge su qualsiasi sfondo
            ctx.setLineCap(.round)
            ctx.setStrokeColor(UIColor.black.withAlphaComponent(0.55).cgColor)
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
                ctx.setFillColor(UIColor.black.withAlphaComponent(0.55).cgColor)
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
            let ingrandisce: CGFloat = 2.5
            let alto = p.y > raggio * 2 + safeAreaInsets.top + 90
            let c = CGPoint(x: bounds.midX, y: alto ? safeAreaInsets.top + 80 + raggio : bounds.maxY - safeAreaInsets.bottom - 150 - raggio)
            let cerchio = CGRect(x: c.x - raggio, y: c.y - raggio, width: raggio * 2, height: raggio * 2)
            ctx.saveGState()
            ctx.addEllipse(in: cerchio)
            ctx.clip()
            ctx.setFillColor(UIColor.black.cgColor)
            ctx.fill(cerchio)
            immagine.draw(in: CGRect(x: c.x - p.x * ingrandisce, y: c.y - p.y * ingrandisce, width: bounds.width * ingrandisce, height: bounds.height * ingrandisce))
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

/// Il misuratore in realtà aumentata: si mira col cerchio al centro, il + fissa un punto, due punti fanno una misura.
/// Allo scatto consegna la foto con le misure, dove cadono sulla foto e dove stanno nello spazio.
final class MisuraARViewController: UIViewController, ARSessionDelegate {
    /// Chiamata una volta sola: con l'esito dello scatto, o nulla se si esce senza scattare.
    var allaFine: (([String: Any]?) -> Void)?

    private let scena = ARSCNView()
    private let fermoVista = UIImageView()
    private let quote = StratoQuote()
    private let stato = Riga()
    private let piu = UIButton(type: .system)
    private let scatto = UIButton(type: .system)
    private let annulla = UIButton(type: .system)
    private let chiudi = UIButton(type: .system)
    private let torcia = UIButton(type: .system)

    private var misure: [MisuraAR] = []
    private var aperto: PuntoAR?
    private var mira: PuntoAR?
    /// Il fotogramma tenuto fermo mentre si trascina un punto.
    private var fermo: ARFrame?
    private var trascinato: (misura: Int, secondo: Bool)?
    private var scarto = CGPoint.zero
    private var finito = false
    private var torciaAccesa = false
    private var segue = false
    private var motivo = "Avvio della fotocamera…"

    override var supportedInterfaceOrientations: UIInterfaceOrientationMask { .portrait }
    override var prefersStatusBarHidden: Bool { true }
    override var prefersHomeIndicatorAutoHidden: Bool { true }

    // MARK: - Schermata

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = .black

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
        tondo(annulla, "arrow.uturn.backward", 48, "Annulla l'ultimo punto")
        tondo(piu, "plus", 72, "Fissa il punto")
        tondo(scatto, "camera.fill", 56, "Scatta la foto con le misure")
        piu.backgroundColor = .white
        piu.tintColor = UIColor(red: 0.043, green: 0.071, blue: 0.149, alpha: 1)

        let guida = view.safeAreaLayoutGuide
        NSLayoutConstraint.activate([
            chiudi.topAnchor.constraint(equalTo: guida.topAnchor, constant: 12),
            chiudi.leadingAnchor.constraint(equalTo: guida.leadingAnchor, constant: 12),
            torcia.topAnchor.constraint(equalTo: guida.topAnchor, constant: 12),
            torcia.trailingAnchor.constraint(equalTo: guida.trailingAnchor, constant: -12),
            stato.topAnchor.constraint(equalTo: guida.topAnchor, constant: 12),
            stato.leadingAnchor.constraint(greaterThanOrEqualTo: chiudi.trailingAnchor, constant: 8),
            stato.trailingAnchor.constraint(lessThanOrEqualTo: torcia.leadingAnchor, constant: -8),
            stato.centerXAnchor.constraint(equalTo: guida.centerXAnchor),
            piu.centerXAnchor.constraint(equalTo: guida.centerXAnchor),
            piu.bottomAnchor.constraint(equalTo: guida.bottomAnchor, constant: -24),
            annulla.centerYAnchor.constraint(equalTo: piu.centerYAnchor),
            annulla.leadingAnchor.constraint(equalTo: guida.leadingAnchor, constant: 24),
            scatto.centerYAnchor.constraint(equalTo: piu.centerYAnchor),
            scatto.trailingAnchor.constraint(equalTo: guida.trailingAnchor, constant: -24)
        ])

        chiudi.addTarget(self, action: #selector(toccaChiudi), for: .touchUpInside)
        torcia.addTarget(self, action: #selector(toccaTorcia), for: .touchUpInside)
        annulla.addTarget(self, action: #selector(toccaAnnulla), for: .touchUpInside)
        piu.addTarget(self, action: #selector(toccaPiu), for: .touchUpInside)
        scatto.addTarget(self, action: #selector(toccaScatto), for: .touchUpInside)

        let dito = UIPanGestureRecognizer(target: self, action: #selector(trascina(_:)))
        dito.maximumNumberOfTouches = 1
        quote.addGestureRecognizer(dito)

        if AVCaptureDevice.default(for: .video)?.hasTorch != true { torcia.isHidden = true }
        aggiornaComandi()
    }

    private func tondo(_ b: UIButton, _ simbolo: String, _ lato: CGFloat, _ voce: String) {
        b.setImage(UIImage(systemName: simbolo, withConfiguration: UIImage.SymbolConfiguration(pointSize: lato * 0.4, weight: .semibold)), for: .normal)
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

    override func viewWillAppear(_ animated: Bool) {
        super.viewWillAppear(animated)
        let c = ARWorldTrackingConfiguration()
        c.planeDetection = [.horizontal, .vertical]
        c.isAutoFocusEnabled = true
        // Con il sensore di profondità (iPhone Pro) le superfici si leggono anche senza girare attorno
        if ARWorldTrackingConfiguration.supportsSceneReconstruction(.mesh) { c.sceneReconstruction = .mesh }
        if ARWorldTrackingConfiguration.supportsFrameSemantics(.sceneDepth) { c.frameSemantics.insert(.sceneDepth) }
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
        mira = segue ? colpisci(CGPoint(x: quote.bounds.midX, y: quote.bounds.midY), frame) : nil
        ridisegna(frame)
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

    /// Il punto dello spazio che sta sotto un punto dello schermo, guardando con il fotogramma dato.
    private func colpisci(_ schermo: CGPoint, _ frame: ARFrame) -> PuntoAR? {
        let dim = quote.bounds.size
        guard dim.width > 0, dim.height > 0 else { return nil }
        // Dallo schermo all'immagine della fotocamera, che è ritagliata e girata rispetto allo schermo
        let versoImmagine = frame.displayTransform(for: .portrait, viewportSize: dim).inverted()
        let n = CGPoint(x: schermo.x / dim.width, y: schermo.y / dim.height).applying(versoImmagine)
        guard n.x >= 0, n.x <= 1, n.y >= 0, n.y <= 1 else { return nil }
        let occhio = simd_make_float3(frame.camera.transform.columns.3)
        // Prima le superfici già riconosciute, che sono le più sicure; poi quelle stimate sul momento
        let bersagli: [ARRaycastQuery.Target] = [.existingPlaneGeometry, .estimatedPlane]
        for bersaglio in bersagli {
            let domanda = frame.raycastQuery(from: n, allowing: bersaglio, alignment: .any)
            guard let r = scena.session.raycast(domanda).first else { continue }
            let p = simd_make_float3(r.worldTransform.columns.3)
            let lontano = simd_distance(p, occhio)
            guard lontano > 0.05, lontano < 60 else { continue }
            var normale = simd_make_float3(r.worldTransform.columns.1)
            let lunga = simd_length(normale)
            guard lunga > 0.5 else { return PuntoAR(p: p, n: nil) }
            normale /= lunga
            // La normale guarda sempre verso il telefono
            if simd_dot(normale, occhio - p) < 0 { normale = -normale }
            return PuntoAR(p: p, n: normale)
        }
        return nil
    }

    /// Dove cade sullo schermo un punto dello spazio. Nullo se sta dietro al telefono.
    private func proietta(_ p: simd_float3, _ frame: ARFrame) -> CGPoint? {
        let v = frame.camera.viewMatrix(for: .portrait) * simd_float4(p.x, p.y, p.z, 1)
        guard v.z < -0.02 else { return nil }
        let q = frame.camera.projectPoint(p, orientation: .portrait, viewportSize: quote.bounds.size)
        guard q.x.isFinite, q.y.isFinite else { return nil }
        return q
    }

    private func ridisegna(_ frame: ARFrame) {
        var linee: [StratoQuote.Linea] = []
        for m in misure {
            if let a = proietta(m.a.p, frame), let b = proietta(m.b.p, frame) {
                linee.append(StratoQuote.Linea(a: a, b: b, testo: scriviMisura(m.metri), viva: false))
            }
        }
        if let primo = aperto, let ora = mira, let a = proietta(primo.p, frame), let b = proietta(ora.p, frame) {
            linee.append(StratoQuote.Linea(a: a, b: b, testo: scriviMisura(simd_distance(primo.p, ora.p)), viva: true))
        }
        quote.linee = linee
        quote.mirino = CGPoint(x: quote.bounds.midX, y: quote.bounds.midY)
        quote.mirinoValido = mira != nil
        quote.setNeedsDisplay()
        aggiornaComandi()
    }

    private func aggiornaComandi() {
        let valori = misure.map { scriviMisura($0.metri) }.joined(separator: " · ")
        let prese = misure.count == 1 ? "Misura presa: \(valori)" : "\(misure.count) misure prese: \(valori)"
        let testo: String
        if fermo != nil {
            testo = "Immagine ferma: porta il punto dove vuoi e alza il dito"
        } else if !segue {
            testo = misure.isEmpty ? motivo : "\(prese). \(motivo)"
        } else if aperto != nil {
            testo = mira == nil ? "Inquadra la superficie dove finisce la misura" : "Porta il cerchio sul secondo punto e tocca +"
        } else if misure.isEmpty {
            testo = mira == nil ? "Inquadra l'oggetto: cerco la superficie" : "Porta il cerchio sul primo punto e tocca +"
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
    }

    // MARK: - Comandi

    @objc private func toccaPiu() {
        guard fermo == nil, let ora = mira else { return }
        UIImpactFeedbackGenerator(style: .medium).impactOccurred()
        if let primo = aperto {
            guard simd_distance(primo.p, ora.p) > 0.002 else { return }
            misure.append(MisuraAR(a: primo, b: ora))
            aperto = nil
        } else {
            aperto = ora
        }
        if let frame = scena.session.currentFrame { ridisegna(frame) }
    }

    @objc private func toccaAnnulla() {
        if aperto != nil {
            aperto = nil
        } else if !misure.isEmpty {
            misure.removeLast()
        }
        if let frame = scena.session.currentFrame { ridisegna(frame) }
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

    private func esci(_ esito: [String: Any]?) {
        guard !finito else { return }
        finito = true
        let consegna = allaFine
        allaFine = nil
        dismiss(animated: true) { consegna?(esito) }
    }

    // MARK: - Ritocco di un punto

    @objc private func trascina(_ dito: UIPanGestureRecognizer) {
        let dove = dito.location(in: quote)
        switch dito.state {
        case .began:
            guard let frame = scena.session.currentFrame else { return }
            // Il gesto parte un poco dopo il tocco: il punto si cerca dove il dito ha toccato all'inizio
            let mosso = dito.translation(in: quote)
            let inizio = CGPoint(x: dove.x - mosso.x, y: dove.y - mosso.y)
            var vicino: (misura: Int, secondo: Bool, schermo: CGPoint, quanto: CGFloat)?
            for (i, m) in misure.enumerated() {
                for (secondo, estremo) in [(false, m.a), (true, m.b)] {
                    guard let s = proietta(estremo.p, frame) else { continue }
                    let quanto = hypot(s.x - inizio.x, s.y - inizio.y)
                    if quanto < 48, quanto < (vicino?.quanto ?? .greatestFiniteMagnitude) { vicino = (i, secondo, s, quanto) }
                }
            }
            guard let preso = vicino else { return }
            trascinato = (preso.misura, preso.secondo)
            // Il punto non salta sotto il dito: tiene la distanza che aveva al primo tocco
            scarto = CGPoint(x: preso.schermo.x - inizio.x, y: preso.schermo.y - inizio.y)
            fermo = frame
            let immagine = scena.snapshot()
            fermoVista.image = immagine
            fermoVista.isHidden = false
            quote.fermoImmagine = immagine
            UIImpactFeedbackGenerator(style: .light).impactOccurred()
            sposta(dove)
        case .changed:
            sposta(dove)
        case .ended, .cancelled, .failed:
            guard trascinato != nil else { return }
            trascinato = nil
            fermo = nil
            fermoVista.isHidden = true
            fermoVista.image = nil
            quote.lente = nil
            quote.fermoImmagine = nil
            if let frame = scena.session.currentFrame { ridisegna(frame) } else { aggiornaComandi() }
        default:
            break
        }
    }

    private func sposta(_ dito: CGPoint) {
        guard let quale = trascinato, let frame = fermo, quale.misura < misure.count else { return }
        let bersaglio = CGPoint(x: dito.x + scarto.x, y: dito.y + scarto.y)
        if let nuovo = colpisci(bersaglio, frame) {
            if quale.secondo { misure[quale.misura].b = nuovo } else { misure[quale.misura].a = nuovo }
        }
        let estremo = quale.secondo ? misure[quale.misura].b : misure[quale.misura].a
        quote.lente = proietta(estremo.p, frame) ?? bersaglio
        ridisegna(frame)
    }

    // MARK: - Scatto

    @objc private func toccaScatto() {
        guard !finito, fermo == nil, let frame = scena.session.currentFrame else { return }
        UIImpactFeedbackGenerator(style: .medium).impactOccurred()
        scatto.isEnabled = false
        piu.isEnabled = false
        let prese = misure
        let seguiva = segue
        DispatchQueue.global(qos: .userInitiated).async {
            let esito = MisuraARViewController.componi(frame, prese, seguiva)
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

    /// La foto (tutta l'immagine della fotocamera, dritta) con le misure: dove cadono sulla foto e dove stanno nello spazio.
    private static func componi(_ frame: ARFrame, _ misure: [MisuraAR], _ seguiva: Bool) -> [String: Any]? {
        let pixel = frame.capturedImage
        // Il sensore è coricato: la foto dritta ha larghezza e altezza scambiate
        let largo = CGFloat(CVPixelBufferGetHeight(pixel))
        let alto = CGFloat(CVPixelBufferGetWidth(pixel))
        guard largo > 0, alto > 0 else { return nil }
        let dritta = CIImage(cvPixelBuffer: pixel).oriented(.right)
        guard let colori = CGColorSpace(name: CGColorSpace.sRGB) else { return nil }
        let qualita = CIImageRepresentationOption(rawValue: kCGImageDestinationLossyCompressionQuality as String)
        guard let jpeg = CIContext().jpegRepresentation(of: dritta, colorSpace: colori, options: [qualita: 0.9]) else { return nil }

        let dim = CGSize(width: largo, height: alto)
        let camera = frame.camera
        func sullaFoto(_ p: simd_float3) -> [String: Double] {
            let q = camera.projectPoint(p, orientation: .portrait, viewportSize: dim)
            return ["x": Double(q.x / largo), "y": Double(q.y / alto)]
        }
        func terna(_ v: simd_float3) -> [Double] { [Double(v.x), Double(v.y), Double(v.z)] }

        var elenco: [[String: Any]] = []
        for m in misure {
            var una: [String: Any] = ["cm": Double(m.metri) * 100]
            if seguiva {
                una["a"] = sullaFoto(m.a.p)
                una["b"] = sullaFoto(m.b.p)
                var spazio: [String: Any] = ["a": terna(m.a.p), "b": terna(m.b.p)]
                if let n = m.a.n { spazio["na"] = terna(n) }
                if let n = m.b.n { spazio["nb"] = terna(n) }
                una["spazio"] = spazio
            }
            elenco.append(una)
        }

        var esito: [String: Any] = [
            "foto": jpeg.base64EncodedString(),
            "larghezza": Int(largo),
            "altezza": Int(alto),
            "misure": elenco
        ]
        if seguiva {
            // La matrice, per colonne, che porta un punto dello spazio sulla foto
            let vp = camera.projectionMatrix(for: .portrait, viewportSize: dim, zNear: 0.05, zFar: 100) * camera.viewMatrix(for: .portrait)
            var numeri: [Double] = []
            for colonna in 0..<4 {
                for riga in 0..<4 { numeri.append(Double(vp[colonna][riga])) }
            }
            if numeri.allSatisfy({ $0.isFinite }) { esito["vista"] = numeri }
        }
        return esito
    }
}
