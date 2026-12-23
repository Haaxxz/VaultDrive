import SwiftUI

struct SearchView: View {
    @EnvironmentObject private var session: AppSession
    @State private var query = ""
    @State private var filter: FileKind?
    @State private var actionItem: VaultItem?
    @State private var results: [VaultItem] = []
    @State private var isSearching = false
    @State private var errorMessage: String?
    @State private var hasSearched = false

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                Text("Search").font(.system(size: 32, weight: .bold)).padding(.top, 8)
                searchField
                filterRow
                content
            }
            .padding(.horizontal, VD.screenPadding).padding(.bottom, 28)
        }
        .vdScreen()
        .navigationBarHidden(true)
        .sourceActions(item: $actionItem)
    }

    @ViewBuilder private var content: some View {
        if isSearching {
            StatePanel(kind: .loading, title: "Searching", message: "")
        } else if let errorMessage {
            StatePanel(kind: .error, title: "Search unavailable", message: errorMessage) {
                Task { await runSearch() }
            }
        } else if !hasSearched {
            StatePanel(kind: .empty, title: "Search your Telegram vault",
                       message: "Find files by name, chat, tag or type after indexing.")
        } else if results.isEmpty {
            StatePanel(kind: .empty, title: "No matches",
                       message: "Try another name, chat, tag or file type.")
        } else {
            Text("\(results.count) results").font(.subheadline).foregroundStyle(.secondary)
            VStack(spacing: 10) {
                ForEach(results) { item in
                    NavigationLink { PreviewView(item: item) } label: {
                        FileRow(item: item) { actionItem = item }
                    }
                    .buttonStyle(.plain)
                }
            }
        }
    }

    private var searchField: some View {
        HStack(spacing: 10) {
            Image(systemName: "magnifyingglass").foregroundStyle(.secondary)
            TextField("Files, chats, tags, people", text: $query)
                .textInputAutocapitalization(.never)
                .autocorrectionDisabled()
                .submitLabel(.search)
                .onSubmit { Task { await runSearch() } }
            if !query.isEmpty {
                Button { query = ""; results = []; hasSearched = false } label: {
                    Image(systemName: "xmark.circle.fill")
                }
                .buttonStyle(.plain).foregroundStyle(.secondary)
                .accessibilityLabel("Clear search")
            }
        }
        .padding(.horizontal, 14).frame(height: 50).vdCard(radius: 16)
    }

    private var filterRow: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                FilterChip(title: "All", icon: "square.grid.2x2.fill", selected: filter == nil) {
                    filter = nil
                    if hasSearched { Task { await runSearch() } }
                }
                ForEach([FileKind.video, .photo, .audio, .document, .archive, .app]) { kind in
                    FilterChip(title: kind.title, icon: kind.icon, selected: filter == kind) {
                        filter = kind
                        if hasSearched { Task { await runSearch() } }
                    }
                }
            }
            .padding(.vertical, 2)
        }
    }

    private func runSearch() async {
        let clean = query.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !clean.isEmpty || filter != nil else { return }
        isSearching = true
        errorMessage = nil
        defer { isSearching = false }
        do {
            results = try await session.search(query: clean, kind: filter)
            hasSearched = true
        } catch {
            results = []
            hasSearched = true
            errorMessage = error.localizedDescription
        }
    }
}
