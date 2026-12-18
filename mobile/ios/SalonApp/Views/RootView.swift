import SwiftUI

struct RootView: View {
    @EnvironmentObject var state: AppState

    var body: some View {
        ZStack {
            Theme.black.ignoresSafeArea()
            if state.loggedIn {
                MainTabs()
            } else {
                AuthView()
            }
        }
        .alert("Ihre Sitzung ist abgelaufen. Bitte melden Sie sich erneut an.", isPresented: $state.sessionExpired) {
            Button("OK", role: .cancel) {}
        }
    }
}

struct MainTabs: View {
    @EnvironmentObject var state: AppState

    var body: some View {
        TabView(selection: $state.selectedTab) {
            NavigationStack { HomeView() }
                .tabItem { Label("Start", systemImage: "house") }.tag(AppTab.home)
            NavigationStack { BookingView(changeOf: nil) }
                .tabItem { Label("Buchen", systemImage: "calendar.badge.plus") }.tag(AppTab.book)
            NavigationStack { AppointmentsView() }
                .tabItem { Label("Termine", systemImage: "list.bullet.rectangle") }.tag(AppTab.appointments)
            NavigationStack { InboxView() }
                .tabItem { Label("Nachrichten", systemImage: "bubble.left.and.bubble.right") }.tag(AppTab.messages)
                .badge(state.unread)
            NavigationStack { ProfileView() }
                .tabItem { Label("Profil", systemImage: "person.crop.circle") }.tag(AppTab.profile)
        }
        .task {
            // Ungelesen-Zähler: beim Start und jede Minute, solange die App sichtbar ist
            while !Task.isCancelled {
                await state.refreshUnread()
                try? await Task.sleep(nanoseconds: 60_000_000_000)
            }
        }
    }
}
