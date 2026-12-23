import SwiftUI

struct HomeView: View {
    @EnvironmentObject private var session: AppSession
    @Binding var dark: Bool
    @State private var actionItem: VaultItem?
    @State private var showSearch = false
    @State private var unavailableMessage: String?

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: VD.sectionGap) {
                header
                hero
                smartRow
                categories
                recent
            }
            .padding(.horizontal, VD.screenPadding)
            .padding(.bottom, 28)
        }
        .vdScreen()
        .navigationBarHidden(true)
        .refreshable { await session.reload() }
        .sourceActions(item: $actionItem)
        .sheet(isPresented: $showSearch) {
            NavigationStack { SearchView().environmentObject(session) }
        }
        .alert("Not available yet", isPresented: Binding(
            get: { unavailableMessage != nil },
            set: { if !$0 { unavailableMessage = nil } }
        )) {
            Button("OK", role: .cancel) { unavailableMessage = nil }
        } message: {
            Text(unavailableMessage ?? "")
        }
    }

    private var header: some View {
        HStack(spacing: 12) {
            VStack(alignment: .leading, spacing: 2) {
                Text(session.account?.displayName ?? "Telegram")
                    .font(.system(size: 15)).foregroundStyle(.secondary).lineLimit(1)
                Text("Vault").font(.system(size: 32, weight: .bold))
            }
            Spacer()
            IconButton(systemName: "magnifyingglass", label: "Search") { showSearch = true }
            IconButton(systemName: dark ? "sun.max.fill" : "moon.fill",
                       label: dark ? "Light mode" : "Dark mode") { dark.toggle() }
            IconButton(systemName: "arrow.up", label: "Upload", filled: true) {
                unavailableMessage = "Uploads unlock when the TDLib transfer engine is linked."
            }
        }
        .padding(.top, 8)
    }

    private var hero: some View {
        HStack(spacing: 16) {
            VStack(alignment: .leading, spacing: 6) {
                Text("TELEGRAM VAULT").font(.system(size: 11, weight: .bold)).opacity(0.75)
                Text(heroTitle).font(.system(size: 24, weight: .bold))
                Label(heroSubtitle, systemImage: heroIcon)
                    .font(.system(size: 13, weight: .medium)).opacity(0.92)
                    .fixedSize(horizontal: false, vertical: true)
            }
            Spacer()
            Image(systemName: "shippingbox.fill")
                .font(.system(size: 30, weight: .semibold))
                .frame(width: 72, height: 72)
                .background(.white.opacity(0.16))
                .clipShape(RoundedRectangle(cornerRadius: 22, style: .continuous))
        }
        .foregroundStyle(.white)
        .padding(18)
        .background(VD.heroGradient)
        .clipShape(RoundedRectangle(cornerRadius: 24, style: .continuous))
        .shadow(color: VD.violet.opacity(0.28), radius: 18, x: 0, y: 10)
    }

    private var heroTitle: String {
        switch session.loadState {
        case .loading: return "Indexing Telegram"
        case .loaded: return session.chats.isEmpty ? "Ready when you are" : "Vault connected"
        case .failed: return "Index unavailable"
        case .idle: return "Vault connected"
        }
    }
    private var heroSubtitle: String {
        switch session.loadState {
        case .loading: return "Reading chats and files securely"
        case .loaded: return "Real Telegram data only"
        case let .failed(message): return message
        case .idle: return "Pull to refresh your index"
        }
    }
    private var heroIcon: String {
        switch session.loadState {
        case .loading: return "arrow.triangle.2.circlepath"
        case .failed: return "exclamationmark.triangle.fill"
        default: return "lock.fill"
        }
    }

    private var smartRow: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                FilterChip(title: "Recent", icon: "clock.fill", selected: true) {}
                FilterChip(title: "Favourites", icon: "star.fill", selected: false) {}
                FilterChip(title: "Offline", icon: "arrow.down.circle.fill", selected: false) {}
                FilterChip(title: "Shared", icon: "person.2.fill", selected: false) {}
                FilterChip(title: "Large Files", icon: "externaldrive.fill", selected: false) {}
                FilterChip(title: "Trash", icon: "trash.fill", selected: false) {}
            }
            .padding(.vertical, 2)
        }
    }

    private var categories: some View {
        VStack(alignment: .leading, spacing: 12) {
            SectionHeader(title: "Collections", actionIcon: nil)
            LazyVGrid(columns: [GridItem(.flexible(), spacing: VD.gridGap),
                                GridItem(.flexible(), spacing: VD.gridGap)], spacing: VD.gridGap) {
                ForEach([FileKind.video, .photo, .document, .audio]) { kind in
                    VStack(alignment: .leading, spacing: 12) {
                        FileIconTile(kind: kind)
                        Text(kind.title).font(.system(size: 15, weight: .semibold))
                        Text(categoryDetail(kind)).font(.system(size: 12)).foregroundStyle(.secondary)
                    }
                    .padding(15)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .vdCard()
                }
            }
        }
    }

    private func categoryDetail(_ kind: FileKind) -> String {
        let count = session.recentItems.filter { $0.kind == kind }.count
        if session.loadState == .loading { return "Indexing…" }
        return count == 0 ? "Nothing indexed yet" : "\(count) recent"
    }

    private var recent: some View {
        VStack(alignment: .leading, spacing: 12) {
            SectionHeader(title: "Recent", actionIcon: nil)
            switch session.loadState {
            case .loading:
                StatePanel(kind: .loading, title: "Loading", message: "")
            case let .failed(message):
                StatePanel(kind: .error, title: "Could not load your vault", message: message) {
                    Task { await session.reload() }
                }
            case .idle, .loaded:
                if session.recentItems.isEmpty {
                    StatePanel(kind: .empty, title: "Nothing here yet",
                               message: "Copy a file from a Telegram chat into Vault and it will appear here.")
                } else {
                    ForEach(session.recentItems.prefix(6)) { item in
                        NavigationLink { PreviewView(item: item) } label: {
                            FileRow(item: item) { actionItem = item }
                        }
                        .buttonStyle(.plain)
                    }
                }
            }
        }
    }
}
