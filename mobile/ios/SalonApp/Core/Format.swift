import Foundation

/// Datums-/Zeitformatierung (deutsch, Zeitzone des Salons).
enum Fmt {
    static let locale = Locale(identifier: "de_DE")
    static let zone = TimeZone(identifier: "Europe/Berlin")!

    private static func formatter(_ pattern: String) -> DateFormatter {
        let f = DateFormatter()
        f.locale = locale
        f.timeZone = zone
        f.dateFormat = pattern
        return f
    }
    private static let iso = formatter("yyyy-MM-dd")
    private static let long = formatter("EEEE, d. MMMM yyyy")
    private static let short = formatter("EEE, dd.MM.yyyy")
    private static let weekdayF = formatter("EEE")
    private static let dayMonthF = formatter("dd.MM.")
    private static let timeF = formatter("HH:mm")
    private static let dateTimeF = formatter("dd.MM.yy, HH:mm")

    static func longDate(_ s: String) -> String { iso.date(from: s).map { long.string(from: $0) } ?? s }
    static func shortDate(_ s: String) -> String { iso.date(from: s).map { short.string(from: $0) } ?? s }
    static func weekday(_ s: String) -> String { iso.date(from: s).map { weekdayF.string(from: $0).replacingOccurrences(of: ".", with: "") } ?? "" }
    static func dayMonth(_ s: String) -> String { iso.date(from: s).map { dayMonthF.string(from: $0) } ?? s }

    /// Zeitstempel einer Nachricht: heute nur Uhrzeit, sonst Datum + Uhrzeit.
    static func messageTime(_ isoDateTime: String) -> String {
        let p = ISO8601DateFormatter()
        p.formatOptions = [.withInternetDateTime]
        guard let d = p.date(from: isoDateTime) ?? ISO8601DateFormatter.withFraction.date(from: isoDateTime) else { return "" }
        var cal = Calendar(identifier: .gregorian)
        cal.timeZone = zone
        return cal.isDate(d, inSameDayAs: Date()) ? timeF.string(from: d) : dateTimeF.string(from: d)
    }

    static func nowISO() -> String {
        let f = ISO8601DateFormatter()
        f.timeZone = zone
        return f.string(from: Date())
    }
}

extension ISO8601DateFormatter {
    static let withFraction: ISO8601DateFormatter = {
        let f = ISO8601DateFormatter()
        f.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
        return f
    }()
}
