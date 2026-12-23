import SwiftUI

struct FilesView: View {
    @EnvironmentObject private var session: AppSession
    @Binding var dark: Bool
    @State private var segment = 0
    @State private var query = ""
    @State private var actionItem: VaultItem?

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                header
                Picker("Source", selection: $segment) {
                    Label("Vault", systemImage: "shippingbox.fill").tag(0)
                    Label("Telegram", systemImage: "paperplane.fill").tag(1)
                }
                .pickerStyle(.segmented)
                searchField
                if segment == 0 { vaultContent } else { telegramContent }
            }
            .padding(.horizontal, VD.screenPadding)
            .padding(.bottom, 28)
        }
        .vdScreen()
        .navigationBarHidden(true)
        .refreshable { await session.reload() }
        .sourceActions(item: $actionItem)
    }

    private var header: some View {
        HStack {
            Text("Files").font(.system(size: 32, weight: .bold))
            Spacer()
            IconButton(systemName: dark ? "sun.max.fill" : "moon.fill",
                       label: dark ? "Light mode" : "Dark mode") { dark.toggle() }
        }
        .padding(.top, 8)
    }

    private var searchField: some View {
        HStack(spacing: 10) {
            Image(systemName: "magnifyingglass").foregroundStyle(.secondary)
            TextField(segment == 0 ? "Search Vault" : "Search chats", text: $query)
                .textInputAutocapitalization(.never)
                .autocorrectionDisabled()
            if !query.isEmpty {
                Button { query = "" } label: { Image(systemName: "xmark.circle.fill") }
                    .buttonStyle(.plain).foregroundStyle(.secondary)
                    .accessibilityLabel("Clear search")
            }
        }
        .padding(.horizontal, 14).frame(height: 50).vdCard(radius: 16)
    }

    @ViewBuilder private var vaultContent: some View {
        switch session.loadState {
        case .loading:
            StatePanel(kind: .loading, title: "Loading", message: "")
        case let .failed(message):
            StatePanel(kind: .error, title: "Vault unavailable", message: message) {
                Task { await session.reload() }
            }
        case .idle, .loaded:
            let folders = session.vaultFolders.filter {
                query.isEmpty || $0.name.localizedCaseInsensitiveContains(query)
            }
            if folders.isEmpty {
                StatePanel(kind: .empty, title: "Your Vault is empty",
                           message: "Create folders after TDLib indexing is linked, or copy files here from Telegram chats.")
            } else {
                LazyVGrid(columns: [GridItem(.flexible(), spacing: VD.gridGap),
                                    GridItem(.flexible(), spacing: VD.gridGap)], spacing: VD.gridGap) {
                    ForEach(folders) { folder in
                        NavigationLink { FolderView(folder: folder) } label: {
                            CollectionTile(folder: folder)
                        }
                        .buttonStyle(.plain)
                    }
                }
            }
        }
    }

    @ViewBuilder private var telegramContent: some View {
        switch session.loadState {
        case .loading:
            StatePanel(kind: .loading, title: "Loading", message: "")
        case let .failed(message):
            StatePanel(kind: .error, title: "Chats unavailable", message: message) {
                Task { await session.reload() }
            }
        case .idle, .loaded:
            let chats = session.chats.filter {
                query.isEmpty || $0.name.localizedCaseInsensitiveContains(query)
            }
            if chats.isEmpty {
                StatePanel(kind: .empty, title: "No chats indexed",
                           message: "After TDLib sign-in, every conversation will appear here as a folder.")
            } else {
                VStack(spacing: 10) {
                    ForEach(chats) { chat in
                        NavigationLink { ChatFolderView(chat: chat) } label: { ChatRow(chat: chat) }
                            .buttonStyle(.plain)
                    }
                }
            }
        }
    }
}

struct FolderView: View {
    let folder: VaultFolder
    @State private var actionItem: VaultItem?
    @State private var grid = true

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                HStack {
                    VStack(alignment: .leading, spacing: 3) {
                        Text(folder.name).font(.system(size: 26, weight: .bold))
                        Text("\(folder.count) · \(folder.size)").font(.subheadline).foregroundStyle(.secondary)
                    }
                    Spacer()
                    IconButton(systemName: grid ? "list.bullet" : "square.grid.2x2.fill",
                               label: grid ? "List view" : "Grid view") { grid.toggle() }
                }
                if folder.items.isEmpty {
                    StatePanel(kind: .empty, title: "Folder is empty",
                               message: "Files copied into this Vault folder will appear here.")
                } else if grid {
                    LazyVGrid(columns: [GridItem(.flexible(), spacing: VD.gridGap),
                                        GridItem(.flexible(), spacing: VD.gridGap)], spacing: VD.gridGap) {
                        ForEach(folder.items) { item in
                            NavigationLink { PreviewView(item: item) } label: { FileTile(item: item) }
                                .buttonStyle(.plain)
                                .contextMenu {
                                    Button { actionItem = item } label: {
                                        Label("Actions", systemImage: "ellipsis.circle")
                                    }
                                }
                        }
                    }
                } else {
                    ForEach(folder.items) { item in
                        NavigationLink { PreviewView(item: item) } label: {
                            FileRow(item: item) { actionItem = item }
                        }
                        .buttonStyle(.plain)
                    }
                }
            }
            .padding(.horizontal, VD.screenPadding).padding(.bottom, 28)
        }
        .vdScreen()
        .navigationTitle(folder.name)
        .navigationBarTitleDisplayMode(.inline)
        .sourceActions(item: $actionItem)
    }
}
