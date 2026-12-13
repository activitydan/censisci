import Foundation
import UIKit
import Capacitor
import CoreLocation
import ARKit
import AVFoundation
import QuickLook

/// Il ponte tra le pagine dell'app e l'iPhone: stessi nomi e stesse risposte della versione Android.
@objc(RilievoPlugin)
public class RilievoPlugin: CAPPlugin, CAPBridgedPlugin, CLLocationManagerDelegate, QLPreviewControllerDataSource {
    public let identifier = "RilievoPlugin"
    public let jsName = "Rilievo"
    public let pluginMethods: [CAPPluginMethod] = [
        CAPPluginMethod(name: "dispositivo", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "chiediPermessi", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "avviaPosizione", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "fermaPosizione", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "posizione", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "leggiPosizione", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "arDisponibile", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "misuraAr", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "salvaPdf", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "apriPdf", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "condividiPdf", returnType: CAPPluginReturnPromise)
    ]

    private var gestore: CLLocationManager?
    private var ultimo: CLLocation?
    private var bussola: CLHeading?
    private var inAttesaPermesso: CAPPluginCall?
    private var daMostrare: URL?
    /// Da quanti secondi di fila il telefono va più forte di un passo svelto: in auto la realtà aumentata non regge.
    private var secondiInViaggio = 0.0
    private var ultimaVelocita: Date?

    // MARK: - Telefono e permessi

    @objc func dispositivo(_ call: CAPPluginCall) {
        var sistema = utsname()
        uname(&sistema)
        let sigla = withUnsafePointer(to: &sistema.machine) { $0.withMemoryRebound(to: CChar.self, capacity: 1) { String(cString: $0) } }
        let versione = Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? ""
        DispatchQueue.main.async {
            call.resolve(["marca": "Apple", "modello": sigla, "android": UIDevice.current.systemVersion, "sistema": "iOS", "versione": versione])
        }
    }

    private func crea() -> CLLocationManager {
        if let g = gestore { return g }
        let g = CLLocationManager()
        g.delegate = self
        g.desiredAccuracy = kCLLocationAccuracyBest
        g.distanceFilter = kCLDistanceFilterNone
        gestore = g
        return g
    }

    private func permessi() -> [String: Any] {
        let stato = crea().authorizationStatus
        let concessa = stato == .authorizedWhenInUse || stato == .authorizedAlways
        return [
            "fotocamera": AVCaptureDevice.authorizationStatus(for: .video) == .authorized,
            "posizione": concessa,
            "precisa": concessa && crea().accuracyAuthorization == .fullAccuracy
        ]
    }

    @objc func chiediPermessi(_ call: CAPPluginCall) {
        AVCaptureDevice.requestAccess(for: .video) { _ in
            DispatchQueue.main.async {
                let g = self.crea()
                if g.authorizationStatus == .notDetermined {
                    self.inAttesaPermesso = call
                    g.requestWhenInUseAuthorization()
                } else {
                    call.resolve(self.permessi())
                }
            }
        }
    }

    public func locationManagerDidChangeAuthorization(_ manager: CLLocationManager) {
        guard manager.authorizationStatus != .notDetermined, let call = inAttesaPermesso else { return }
        inAttesaPermesso = nil
        call.resolve(permessi())
    }

    // MARK: - Posizione

    private func concessa() -> Bool {
        let stato = crea().authorizationStatus
        return stato == .authorizedWhenInUse || stato == .authorizedAlways
    }

    @objc func avviaPosizione(_ call: CAPPluginCall) {
        DispatchQueue.main.async {
            let attivo = self.concessa()
            if attivo {
                self.crea().startUpdatingLocation()
                if CLLocationManager.headingAvailable() { self.crea().startUpdatingHeading() }
            }
            call.resolve(["attivo": attivo])
        }
    }

    @objc func fermaPosizione(_ call: CAPPluginCall) {
        DispatchQueue.main.async {
            self.gestore?.stopUpdatingLocation()
            self.gestore?.stopUpdatingHeading()
            call.resolve()
        }
    }

    public func locationManager(_ manager: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
        guard let nuovo = locations.last, nuovo.horizontalAccuracy >= 0 else { return }
        // La velocità vale solo con un buon segnale: al chiuso il telefono ogni tanto ne inventa una
        let veloce = nuovo.speed >= 3 && nuovo.horizontalAccuracy <= 20 && nuovo.speedAccuracy >= 0 && nuovo.speedAccuracy <= 1.5
        if veloce, let prima = ultimaVelocita {
            secondiInViaggio += min(2, max(0, nuovo.timestamp.timeIntervalSince(prima)))
        } else if !veloce {
            secondiInViaggio = 0
        }
        ultimaVelocita = nuovo.timestamp
        // Tra due letture vicine nel tempo si tiene la più precisa
        if let prima = ultimo, nuovo.timestamp.timeIntervalSince(prima.timestamp) < 5, prima.horizontalAccuracy < nuovo.horizontalAccuracy { return }
        ultimo = nuovo
    }

    public func locationManager(_ manager: CLLocationManager, didUpdateHeading newHeading: CLHeading) {
        bussola = newHeading
    }

    public func locationManager(_ manager: CLLocationManager, didFailWithError error: Error) {}

    private func punto() -> [String: Any]? {
        guard let l = ultimo, Date().timeIntervalSince(l.timestamp) < 120 else { return nil }
        var p: [String: Any] = ["lat": l.coordinate.latitude, "lon": l.coordinate.longitude, "precisione": l.horizontalAccuracy]
        if l.verticalAccuracy >= 0 { p["altitudine"] = l.altitude }
        return p
    }

    private func direzione() -> Double? {
        guard let b = bussola, b.headingAccuracy >= 0 else { return nil }
        return b.trueHeading >= 0 ? b.trueHeading : b.magneticHeading
    }

    @objc func posizione(_ call: CAPPluginCall) {
        DispatchQueue.main.async {
            var r: [String: Any] = [:]
            if let p = self.punto() { r["punto"] = p }
            call.resolve(r)
        }
    }

    @objc func leggiPosizione(_ call: CAPPluginCall) {
        let attesa = max(0.5, (call.getDouble("attesa") ?? 8000) / 1000)
        DispatchQueue.main.async {
            guard self.concessa() else {
                call.resolve(["negata": true])
                return
            }
            self.crea().startUpdatingLocation()
            let inizio = Date()
            // Si aspetta che il punto diventi preciso, al massimo per il tempo dato
            func controlla() {
                let passato = Date().timeIntervalSince(inizio)
                if let l = self.ultimo, l.timestamp >= inizio.addingTimeInterval(-2), l.horizontalAccuracy <= 8 || passato >= attesa {
                    call.resolve(["punto": self.punto() ?? [:]])
                } else if passato >= attesa {
                    var r: [String: Any] = [:]
                    if let p = self.punto() { r["punto"] = p }
                    call.resolve(r)
                } else {
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.3) { controlla() }
                }
            }
            controlla()
        }
    }

    // MARK: - Misuratore

    @objc func arDisponibile(_ call: CAPPluginCall) {
        call.resolve(["disponibile": ARWorldTrackingConfiguration.isSupported])
    }

    @objc func misuraAr(_ call: CAPPluginCall) {
        guard ARWorldTrackingConfiguration.isSupported else {
            call.reject("Questo iPhone non ha la realtà aumentata")
            return
        }
        AVCaptureDevice.requestAccess(for: .video) { concesso in
            DispatchQueue.main.async {
                guard concesso else {
                    call.reject("La fotocamera non è permessa: attivala in Impostazioni, Censisci")
                    return
                }
                guard let base = self.bridge?.viewController else {
                    call.reject("Il misuratore non si è aperto")
                    return
                }
                if self.concessa() {
                    self.crea().startUpdatingLocation()
                    if CLLocationManager.headingAvailable() { self.crea().startUpdatingHeading() }
                }
                let misuratore = MisuraARViewController()
                misuratore.modalPresentationStyle = .fullScreen
                misuratore.formatoIniziale = call.getString("formato")
                misuratore.inMovimento = { [weak self] in
                    guard let io = self, let quando = io.ultimaVelocita else { return false }
                    return io.secondiInViaggio >= 3 && Date().timeIntervalSince(quando) < 5
                }
                misuratore.allaFine = { [weak self] esito, formato in
                    // Il formato può essere cambiato anche da chi poi esce senza scattare
                    guard var r = esito else {
                        call.resolve(["annullato": true, "formato": formato])
                        return
                    }
                    r["annullato"] = false
                    r["formato"] = formato
                    // Posizione e direzione sono quelle lette mentre si misurava
                    if let p = self?.punto() { r["punto"] = p }
                    if let d = self?.direzione() { r["direzione"] = d }
                    call.resolve(r)
                }
                base.present(misuratore, animated: true)
            }
        }
    }

    // MARK: - PDF

    private func scrivi(_ call: CAPPluginCall, in cartella: URL) -> URL? {
        guard let dati = Data(base64Encoded: call.getString("dati") ?? "", options: .ignoreUnknownCharacters), !dati.isEmpty else {
            call.reject("Il PDF è vuoto")
            return nil
        }
        var nome = (call.getString("nome") ?? "scheda.pdf").replacingOccurrences(of: "/", with: "-")
        if !nome.lowercased().hasSuffix(".pdf") { nome += ".pdf" }
        do {
            try FileManager.default.createDirectory(at: cartella, withIntermediateDirectories: true)
            let file = cartella.appendingPathComponent(nome)
            try dati.write(to: file, options: .atomic)
            return file
        } catch {
            call.reject("Non riesco a salvare il PDF: \(error.localizedDescription)")
            return nil
        }
    }

    /// Salva il PDF nella cartella dell'app, che si vede in File › Sul mio iPhone › Censisci.
    @objc func salvaPdf(_ call: CAPPluginCall) {
        guard let documenti = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask).first else {
            call.reject("Non trovo la cartella dei documenti")
            return
        }
        guard let file = scrivi(call, in: documenti) else { return }
        call.resolve(["uri": file.absoluteString, "nome": file.lastPathComponent, "cartella": "File › Sul mio iPhone › Censisci"])
    }

    @objc func apriPdf(_ call: CAPPluginCall) {
        guard let testo = call.getString("uri"), let file = URL(string: testo), FileManager.default.fileExists(atPath: file.path) else {
            call.reject("Il PDF non c'è più")
            return
        }
        DispatchQueue.main.async {
            self.daMostrare = file
            let anteprima = QLPreviewController()
            anteprima.dataSource = self
            self.bridge?.viewController?.present(anteprima, animated: true)
            call.resolve()
        }
    }

    public func numberOfPreviewItems(in controller: QLPreviewController) -> Int { daMostrare == nil ? 0 : 1 }

    public func previewController(_ controller: QLPreviewController, previewItemAt index: Int) -> QLPreviewItem {
        (daMostrare ?? URL(fileURLWithPath: "/")) as NSURL
    }

    @objc func condividiPdf(_ call: CAPPluginCall) {
        let provvisoria = FileManager.default.temporaryDirectory.appendingPathComponent("condivisi", isDirectory: true)
        guard let file = scrivi(call, in: provvisoria) else { return }
        DispatchQueue.main.async {
            guard let base = self.bridge?.viewController else {
                call.reject("Non riesco ad aprire la condivisione")
                return
            }
            let foglio = UIActivityViewController(activityItems: [file], applicationActivities: nil)
            // Su iPad il foglio vuole sapere da dove spunta
            foglio.popoverPresentationController?.sourceView = base.view
            foglio.popoverPresentationController?.sourceRect = CGRect(x: base.view.bounds.midX, y: base.view.bounds.maxY - 40, width: 1, height: 1)
            base.present(foglio, animated: true)
            call.resolve()
        }
    }
}
