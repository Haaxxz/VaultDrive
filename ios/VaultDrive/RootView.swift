import SwiftUI

struct RootView: View {
    @StateObject private var session = AppSession()
    @AppStorage("vaultDriveDarkMode") private var dark = false
    @State private var tab = 0

    var body: some View {
        Group {
            if session.isAuthenticated {
                authenticatedTabs
            } else {
                LoginView(dark: $dark)
            }
        }
        .environmentObject(session)
        .tint(VD.accent)
        .preferredColorScheme(dark ? .dark : .light)
        .task { await session.restore() }
    }

    private var authenticatedTabs: some View {
        TabView(selection: $tab) {
            NavigationStack { HomeView(dark: $dark) }
                .tabItem { Label("Home", systemImage: "house.fill") }
                .tag(0)
            NavigationStack { FilesView(dark: $dark) }
                .tabItem { Label("Files", systemImage: "folder.fill") }
                .tag(1)
            NavigationStack { GalleryView(dark: $dark) }
                .tabItem { Label("Gallery", systemImage: "photo.on.rectangle.angled") }
                .tag(2)
            NavigationStack { TransfersView(dark: $dark) }
                .tabItem { Label("Transfers", systemImage: "arrow.up.arrow.down") }
                .tag(3)
            NavigationStack { SettingsView(dark: $dark) }
                .tabItem { Label("Settings", systemImage: "gearshape.fill") }
                .tag(4)
        }
    }
}

#Preview {
    RootView()
}
