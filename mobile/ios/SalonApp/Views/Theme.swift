import SwiftUI
import UIKit

/// Markenfarben und Schriften der Website (Montserrat / Playfair Display).
enum Theme {
    static let black = Color(red: 0x28 / 255, green: 0x28 / 255, blue: 0x28 / 255)
    static let surface = Color.white.opacity(0.05)
    static let blue = Color(red: 0x2F / 255, green: 0x51 / 255, blue: 0x9F / 255)
    static let blueLight = Color(red: 0x3D / 255, green: 0x6B / 255, blue: 0xC7 / 255)
    static let blueGlow = Color(red: 0x5B / 255, green: 0x85 / 255, blue: 0xE0 / 255)
    static let red = Color(red: 0xC4 / 255, green: 0x1E / 255, blue: 0x3A / 255)
    static let green = Color(red: 0x3F / 255, green: 0xAE / 255, blue: 0x6A / 255)
    static let amber = Color(red: 0xE0 / 255, green: 0xA0 / 255, blue: 0x20 / 255)
    static let muted = Color.white.opacity(0.7)
    static let outline = blue.opacity(0.35)
    static let gradient = LinearGradient(colors: [blue, blueLight], startPoint: .leading, endPoint: .trailing)

    /// Dynamic Type bleibt erhalten (relativeTo), damit große Systemschrift funktioniert.
    static func body(_ size: CGFloat = 16, _ weight: Font.Weight = .regular, relativeTo style: Font.TextStyle = .body) -> Font {
        .custom("Montserrat", size: size, relativeTo: style).weight(weight)
    }
    static func title(_ size: CGFloat = 26, relativeTo style: Font.TextStyle = .title2) -> Font {
        .custom("Playfair Display", size: size, relativeTo: style).weight(.black)
    }

    static func configureAppearance() {
        let bg = UIColor(red: 0x28 / 255, green: 0x28 / 255, blue: 0x28 / 255, alpha: 1)
        let tab = UITabBarAppearance()
        tab.configureWithOpaqueBackground()
        tab.backgroundColor = UIColor(red: 0x1F / 255, green: 0x1F / 255, blue: 0x1F / 255, alpha: 1)
        UITabBar.appearance().standardAppearance = tab
        UITabBar.appearance().scrollEdgeAppearance = tab
        let nav = UINavigationBarAppearance()
        nav.configureWithOpaqueBackground()
        nav.backgroundColor = bg
        nav.shadowColor = .clear
        UINavigationBar.appearance().standardAppearance = nav
        UINavigationBar.appearance().scrollEdgeAppearance = nav
    }
}

struct PrimaryButton: View {
    let title: String
    var loading = false
    var enabled = true
    let action: () -> Void
    var body: some View {
        Button(action: action) {
            ZStack {
                if loading { ProgressView().tint(.white) } else { Text(title).font(Theme.body(15, .semibold)).multilineTextAlignment(.center) }
            }
            .frame(maxWidth: .infinity, minHeight: 52)
            .foregroundStyle(.white)
            .background(enabled && !loading ? AnyShapeStyle(Theme.gradient) : AnyShapeStyle(Color.white.opacity(0.12)))
            .clipShape(Capsule())
        }
        .disabled(!enabled || loading)
    }
}

struct SecondaryButton: View {
    let title: String
    var danger = false
    var enabled = true
    let action: () -> Void
    var body: some View {
        Button(action: action) {
            Text(title).font(Theme.body(15, .semibold)).multilineTextAlignment(.center)
                .frame(maxWidth: .infinity, minHeight: 48)
                .foregroundStyle(danger ? Theme.red : .white)
                .overlay(Capsule().stroke(danger ? Theme.red.opacity(0.6) : Theme.blue.opacity(0.6), lineWidth: 1))
        }
        .disabled(!enabled)
        .opacity(enabled ? 1 : 0.5)
    }
}

struct Card<Content: View>: View {
    @ViewBuilder let content: Content
    var body: some View {
        VStack(alignment: .leading, spacing: 6) { content }
            .padding(16)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(Theme.surface)
            .overlay(RoundedRectangle(cornerRadius: 14).stroke(Theme.outline, lineWidth: 1))
            .clipShape(RoundedRectangle(cornerRadius: 14))
    }
}

struct SectionLabel: View {
    let text: String
    var body: some View {
        Text(text.uppercased()).font(Theme.body(12, .semibold, relativeTo: .caption)).tracking(2).foregroundStyle(Theme.blueGlow)
    }
}

struct Banner: View {
    let text: String
    var color: Color = Theme.blue
    var body: some View {
        Text(text).font(Theme.body(13, relativeTo: .footnote)).frame(maxWidth: .infinity, alignment: .leading)
            .padding(12).background(color.opacity(0.18)).clipShape(RoundedRectangle(cornerRadius: 10))
    }
}

struct BrandHeader: View {
    var subtitle: String?
    var body: some View {
        VStack(spacing: 6) {
            Image("Logo").resizable().scaledToFit().frame(height: 72).accessibilityLabel("Mein Salon")
            (Text("SALON ") + Text("FRISEUR").foregroundColor(Theme.blueGlow)).font(Theme.title(24))
            if let subtitle { Text(subtitle).font(Theme.body(14)).foregroundStyle(Theme.muted).multilineTextAlignment(.center) }
        }
        .frame(maxWidth: .infinity)
    }
}

struct StatusChip: View {
    let status: String
    var body: some View {
        let (label, color): (String, Color) = {
            switch status {
            case "pending": return ("Wartet auf Bestätigung", Theme.amber)
            case "confirmed": return ("Bestätigt", Theme.green)
            case "rejected": return ("Nicht angenommen", Theme.red)
            case "rescheduled": return ("Verschoben", Theme.blueGlow)
            case "completed": return ("Erledigt", Theme.green)
            case "no_show": return ("Nicht erschienen", Theme.amber)
            case "past": return ("Vergangen", Theme.muted)
            default: return ("Abgesagt", Theme.red)
            }
        }()
        Text(label.uppercased()).font(Theme.body(11, .bold, relativeTo: .caption2)).foregroundStyle(color)
            .padding(.horizontal, 10).padding(.vertical, 4).background(color.opacity(0.18)).clipShape(Capsule())
    }
}

/// Lade-/Fehler-/Inhalt-Zustand
enum Loadable<T> {
    case loading
    case failed(String)
    case ready(T)
}

struct ErrorView: View {
    let message: String
    let retry: () -> Void
    var body: some View {
        VStack(spacing: 12) {
            Text(message).font(Theme.body(15)).foregroundStyle(Theme.red).multilineTextAlignment(.center)
            SecondaryButton(title: "Erneut versuchen", action: retry)
        }.padding(24)
    }
}

extension Error {
    var userMessage: String { (self as? APIError)?.userMessage ?? APIError.network.userMessage }
}

/// Telefonnummer zum Wählen
func telURL(_ phone: String) -> URL? { URL(string: "tel:" + phone.filter { $0.isNumber || $0 == "+" }) }
