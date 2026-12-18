// Prüft die plattformunabhängige Kernlogik (Modelle, API-Client, Formatierung)
// unter Linux-Swift gegen die echte app-api.php (PHP-Testserver, Testmodus).
// Aufruf: mobile/ios/Tests/run-core-tests.sh
import Foundation
#if canImport(FoundationNetworking)
import FoundationNetworking
#endif

var failures = 0
func check(_ name: String, _ cond: Bool) { print(cond ? "  ok   \(name)" : "  FAIL \(name)"); if !cond { failures += 1 } }

let base = URL(string: CommandLine.arguments[1])!

/// Testmodus des Servers liefert den SMS-Code direkt zurück
func requestDebugCode(_ phone: String) async throws -> String {
    var req = URLRequest(url: URL(string: base.absoluteString + "?r=auth/request_code")!)
    req.httpMethod = "POST"
    req.setValue("application/json", forHTTPHeaderField: "Content-Type")
    req.httpBody = try JSONSerialization.data(withJSONObject: ["phone": phone])
    let (data, _) = try await URLSession.shared.data(for: req)
    return ((try JSONSerialization.jsonObject(with: data)) as? [String: Any])?["debug_code"] as? String ?? ""
}

let sema = DispatchSemaphore(value: 0)
Task {
    let store = MemoryTokenStore()
    let api = APIClient(baseURL: base, store: store)
    var unauthorizedCalled = false
    api.onUnauthorized = { unauthorizedCalled = true }
    do {
        let cfg = try await api.config()
        check("config dekodiert", cfg.selfCancelMinHours == 3 && !cfg.businessHours.isEmpty)
        let services = try await api.services()
        check("services dekodiert (Kind ohne Preis)", services.contains { $0.key == "kind" && $0.price == nil })
        let days = try await api.days()
        check("days dekodiert (8 Tage)", days.count == 8)
        let slots = try await api.slots(date: days[2].date, type: "mann", service: "haare")
        check("slots dekodiert", !slots.slots.isEmpty)

        do { _ = try await api.appointments(); check("ohne Anmeldung abgelehnt", false) }
        catch let e as APIError { check("ohne Anmeldung -> 401 unauthorized", e.status == 401 && e.code == "unauthorized") }

        let code = try await requestDebugCode("0151 77777777")
        let customer = try await api.verify(phone: "0151 77777777", code: code, device: "Linux-Test")
        check("Anmeldung, Token gespeichert", store.token?.hasPrefix("sal_") == true && customer.phone == "+4915177777777")
        _ = try await api.updateProfile(vorname: "Ios", nachname: "Test")
        let (appt, msg) = try await api.book(type: "mann", service: "haare", date: days[2].date, time: slots.slots[0].time,
                                             vorname: "Ios", nachname: "Test", requestId: UUID().uuidString)
        check("Buchung dekodiert (pending)", appt.status == "pending" && !msg.isEmpty)
        let list = try await api.appointments()
        check("Termin in Liste", list.upcoming.contains { $0.id == appt.id })

        do { _ = try await api.book(type: "mann", service: "haare", date: days[2].date, time: slots.slots[0].time,
                                    vorname: "Ander", nachname: "Person", requestId: UUID().uuidString); check("Doppelbuchung abgelehnt", false) }
        catch let e as APIError { check("Doppelbuchung -> 409 mit Servertext", e.status == 409 && !e.userMessage.isEmpty) }

        let conv = try await api.openConversation(appointmentId: appt.id)
        let clientId = UUID().uuidString
        let m1 = try await api.send(conversationId: conv.id, text: "Hallo aus iOS", clientMsgId: clientId)
        let m2 = try await api.send(conversationId: conv.id, text: "Hallo aus iOS", clientMsgId: clientId)
        check("Nachricht idempotent (gleiche client_msg_id)", m1.id == m2.id)
        let page = try await api.messages(conversationId: conv.id)
        check("Nachrichtenseite dekodiert", page.messages.count == 1 && page.conversation.appointment?.date == days[2].date)

        let cancelled = try await api.cancel(id: appt.id)
        check("Stornierung dekodiert", cancelled.status == "cancelled")

        await api.logout(pushToken: nil)
        check("Abmelden löscht Token", store.token == nil)

        store.token = "sal_" + String(repeating: "x", count: 43)
        _ = try? await api.unread()
        check("401 löscht Token und meldet Ablauf", store.token == nil && unauthorizedCalled)

        check("Format: langes Datum", Fmt.longDate("2026-10-23") == "Freitag, 23. Oktober 2026")
        check("Format: Wochentag ohne Punkt", Fmt.weekday("2026-10-24") == "Sa")
        check("Format: Nachrichtenzeit", !Fmt.messageTime("2026-01-05T10:15:00+01:00").isEmpty)
    } catch {
        print("Unerwarteter Fehler: \(error)")
        failures += 1
    }
    sema.signal()
}
sema.wait()
print(failures == 0 ? "\nAlle iOS-Kerntests bestanden" : "\n\(failures) iOS-Kerntest(s) fehlgeschlagen")
exit(failures == 0 ? 0 : 1)
