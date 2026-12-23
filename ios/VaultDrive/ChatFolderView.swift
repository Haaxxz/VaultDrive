import SwiftUI

struct ChatFolderView: View {
    let chat: ChatFolder
    @State private var filter: FileKind? = nil
    @State private var grid = false
    @State private var selecting = false
    @State private var selected: Set<UUID> = []
    @State private var actionItem: VaultItem?
    @State private var query = ""
    @State private var unavailableAction: String?

    private var visible: [VaultItem] {
        chat.items.filter { item in
            (filter == nil || item.kind == filter) &&
            (query.isEmpty || item.name.localizedCaseInsensitiveContains(query))
        }
    }
    private var groups: [(String, [VaultItem])] {
        ["Today", "Yesterday", "Earlier"].compactMap { group in
            let items = visible.filter { $0.dateGroup == group }
            return items.isEmpty ? nil : (group, items)
        }
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                header
                searchField
                filterRow
                if visible.isEmpty {
                    StatePanel(kind: .empty, title: "No files here",
                               message: "Nothing in \(chat.name) matches this filter yet.")
                } else {
                    ForEach(groups, id: \.0) { group in
                        VStack(alignment: .leading, spacing: 10) {
                            Text(group.0).font(.system(size: 13, weight: .bold))
                                .foregroundStyle(.secondary).textCase(.uppercase)
                            if grid {
                                LazyVGrid(columns: [GridItem(.flexible(), spacing: VD.gridGap),
                                                    GridItem(.flexible(), spacing: VD.gridGap)], spacing: VD.gridGap) {
                                    ForEach(group.1) { item in itemTile(item) }
                                }
                            } else {
                                ForEach(group.1) { item in itemRow(item) }
                            }
                        }
                    }
                }
                if selecting { selectionBar }
            }
            .padding(.horizontal, VD.screenPadding).padding(.bottom, 28)
        }
        .vdScreen()
        .navigationTitle(chat.name)
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .topBarTrailing) {
                Button(selecting ? "Done" : "Select") {
                    selecting.toggle()
                    if !selecting { selected.removeAll() }
                }
                .font(.subheadline.weight(.semibold))
            }
        }
        .sourceActions(item: $actionItem)
        .alert("TDLib not linked yet", isPresented: Binding(
            get: { unavailableAction != nil },
            set: { if !$0 { unavailableAction = nil } }
        )) {
            Button("OK", role: .cancel) { unavailableAction = nil }
        } message: {
            Text("\(unavailableAction ?? "This action") will unlock when the TDLib file engine is linked. Nothing was changed.")
        }
    }

    private var header: some View {
        HStack(spacing: 12) {
            Text(chat.initials).font(.system(size: 18, weight: .bold)).foregroundStyle(.white)
                .frame(width: 56, height: 56)
                .background(LinearGradient(colors: chat.gradient, startPoint: .topLeading, endPoint: .bottomTrailing))
                .clipShape(RoundedRectangle(cornerRadius: 18, style: .continuous))
            VStack(alignment: .leading, spacing: 4) {
                Text(chat.name).font(.system(size: 21, weight: .bold)).lineLimit(1)
                Text("\(chat.kindLabel) · \(chat.fileCount) · \(chat.totalSize)")
                    .font(.system(size: 12)).foregroundStyle(.secondary)
                HStack(spacing: 6) {
                    BadgePill(text: "Source", icon: "paperplane.fill", colour: VD.accent)
                    if chat.pinned { BadgePill(text: "Pinned", icon: "pin.fill", colour: VD.warning) }
                }
            }
            Spacer()
            IconButton(systemName: grid ? "list.bullet" : "square.grid.2x2.fill",
                       label: grid ? "List view" : "Grid view") { grid.toggle() }
        }
    }

    private var searchField: some View {
        HStack(spacing: 10) {
            Image(systemName: "magnifyingglass").foregroundStyle(.secondary)
            TextField("Search in \(chat.name)", text: $query)
                .textInputAutocapitalization(.never)
        }
        .padding(.horizontal, 14).frame(height: 48).vdCard(radius: 16)
    }

    private var filterRow: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                FilterChip(title: "All", icon: "square.grid.2x2.fill", selected: filter == nil) { filter = nil }
                ForEach([FileKind.video, .photo, .audio, .document, .archive, .link]) { kind in
                    FilterChip(title: kind.title, icon: kind.icon, selected: filter == kind) { filter = kind }
                }
            }
            .padding(.vertical, 2)
        }
    }

    @ViewBuilder private func itemRow(_ item: VaultItem) -> some View {
        if selecting {
            Button { toggle(item) } label: {
                FileRow(item: item, selecting: true, selected: selected.contains(item.id))
            }
            .buttonStyle(.plain)
        } else {
            NavigationLink { PreviewView(item: item) } label: {
                FileRow(item: item) { actionItem = item }
            }
            .buttonStyle(.plain)
            .contextMenu { menuButtons(item) }
        }
    }

    @ViewBuilder private func itemTile(_ item: VaultItem) -> some View {
        if selecting {
            Button { toggle(item) } label: {
                FileTile(item: item, selecting: true, selected: selected.contains(item.id))
            }
            .buttonStyle(.plain)
        } else {
            NavigationLink { PreviewView(item: item) } label: { FileTile(item: item) }
                .buttonStyle(.plain)
                .contextMenu { menuButtons(item) }
        }
    }

    @ViewBuilder private func menuButtons(_ item: VaultItem) -> some View {
        Button { actionItem = item } label: { Label("Copy to Vault", systemImage: "shippingbox.fill") }
        Button { actionItem = item } label: { Label("Add Shortcut", systemImage: "link") }
        if item.owned {
            Button(role: .destructive) { actionItem = item } label: {
                Label("Move and Delete Original", systemImage: "arrow.right.doc.on.clipboard")
            }
        }
        Button { actionItem = item } label: { Label("Download", systemImage: "arrow.down.circle.fill") }
        Button { actionItem = item } label: { Label("Share", systemImage: "square.and.arrow.up") }
    }

    private func toggle(_ item: VaultItem) {
        if selected.contains(item.id) { selected.remove(item.id) } else { selected.insert(item.id) }
    }

    private var selectionBar: some View {
        HStack(spacing: 10) {
            VStack(alignment: .leading, spacing: 2) {
                Text("\(selected.count) selected").font(.subheadline.weight(.bold))
                Text(selected.isEmpty ? "Tap files to select" : "Bulk actions queue with pause/resume")
                    .font(.caption).foregroundStyle(.secondary)
            }
            Spacer()
            IconButton(systemName: "shippingbox.fill", label: "Copy selected to Vault", filled: true) { unavailableAction = "Copy selected to Vault" }
            IconButton(systemName: "link", label: "Shortcut selected") { unavailableAction = "Shortcut selected" }
            IconButton(systemName: "arrow.down", label: "Download selected") { unavailableAction = "Download selected" }
            IconButton(systemName: "trash.fill", label: "Delete selected") { unavailableAction = "Delete selected" }
        }
        .padding(14).vdCard()
    }
}
