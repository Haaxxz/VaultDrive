import SwiftUI

struct GalleryView: View {
    @EnvironmentObject private var session: AppSession
    @Binding var dark: Bool

    private let columns = [GridItem(.flexible(), spacing: 3),
                           GridItem(.flexible(), spacing: 3),
                           GridItem(.flexible(), spacing: 3)]

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 18) {
                HStack {
                    Text("Gallery").font(.system(size: 32, weight: .bold))
                    Spacer()
                    IconButton(systemName: dark ? "sun.max.fill" : "moon.fill",
                               label: dark ? "Light mode" : "Dark mode") { dark.toggle() }
                }
                .padding(.top, 8)
                content
            }
            .padding(.horizontal, VD.screenPadding)
            .padding(.bottom, 28)
        }
        .vdScreen()
        .navigationBarHidden(true)
        .refreshable { await session.reload() }
    }

    @ViewBuilder private var content: some View {
        switch session.loadState {
        case .loading:
            StatePanel(kind: .loading, title: "Loading", message: "")
        case let .failed(message):
            StatePanel(kind: .error, title: "Gallery unavailable", message: message) {
                Task { await session.reload() }
            }
        case .idle, .loaded:
            if session.gallerySections.isEmpty {
                StatePanel(kind: .empty, title: "No media indexed",
                           message: "Photos and videos from your Telegram chats will appear here after indexing.")
            } else {
                ForEach(session.gallerySections) { section in
                    VStack(alignment: .leading, spacing: 10) {
                        SectionHeader(title: section.title, actionIcon: nil)
                        LazyVGrid(columns: columns, spacing: 3) {
                            ForEach(section.items) { item in
                                NavigationLink { PreviewView(item: item) } label: { mediaTile(item) }
                                    .buttonStyle(.plain)
                            }
                        }
                        .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
                    }
                }
            }
        }
    }

    private func mediaTile(_ item: VaultItem) -> some View {
        ZStack(alignment: .bottomLeading) {
            LinearGradient(colors: [item.kind.tint.opacity(0.85), item.kind.tint.opacity(0.35)],
                           startPoint: .topLeading, endPoint: .bottomTrailing)
            Image(systemName: item.kind.icon)
                .font(.system(size: 24, weight: .semibold))
                .foregroundStyle(.white.opacity(0.92))
                .frame(maxWidth: .infinity, maxHeight: .infinity)
            HStack(spacing: 5) {
                if let duration = item.duration {
                    Label(duration, systemImage: "play.fill")
                        .font(.system(size: 10, weight: .bold))
                }
                if item.mode == .vault {
                    Image(systemName: "checkmark.seal.fill").font(.system(size: 11, weight: .bold))
                } else if item.mode == .reference {
                    Image(systemName: "link").font(.system(size: 11, weight: .bold))
                }
            }
            .foregroundStyle(.white)
            .padding(7)
        }
        .aspectRatio(1, contentMode: .fit)
        .accessibilityLabel(item.name)
    }
}
