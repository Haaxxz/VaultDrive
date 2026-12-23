import SwiftUI

struct PreviewView: View {
    let item: VaultItem
    @State private var favourite: Bool
    @State private var actionItem: VaultItem?

    init(item: VaultItem) {
        self.item = item
        _favourite = State(initialValue: item.favourite)
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 18) {
                stage
                titleBlock
                actionRow
                details
                provenance
            }
            .padding(.horizontal, VD.screenPadding).padding(.bottom, 28)
        }
        .vdScreen()
        .navigationTitle(item.kind.title)
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .topBarTrailing) {
                Button { favourite.toggle() } label: {
                    Image(systemName: favourite ? "star.fill" : "star")
                        .foregroundStyle(favourite ? VD.warning : .primary)
                }
                .accessibilityLabel(favourite ? "Remove favourite" : "Add favourite")
            }
        }
        .sourceActions(item: $actionItem)
    }

    private var stage: some View {
        VStack(spacing: 14) {
            FileIconTile(kind: item.kind, size: 84)
            Text("Preview loads from Telegram").font(.headline)
            Text("Streaming and inline preview unlock when the TDLib media engine is linked. No placeholder media is shown.")
                .font(.subheadline)
                .foregroundStyle(.secondary)
                .multilineTextAlignment(.center)
            if let duration = item.duration {
                BadgePill(text: duration, icon: "clock.fill", colour: VD.accent)
            }
        }
        .frame(maxWidth: .infinity)
        .padding(28)
        .vdCard(radius: 24)
    }

    private var titleBlock: some View {
        VStack(alignment: .leading, spacing: 8) {
            Text(item.name).font(.system(size: 21, weight: .bold))
            Text("\(item.size) · \(item.detail)").font(.subheadline).foregroundStyle(.secondary)
            HStack(spacing: 6) {
                if let badge = item.mode.badge {
                    BadgePill(text: badge.0, icon: badge.1, colour: item.mode == .vault ? VD.success : VD.violet)
                }
                if item.offline { BadgePill(text: "Offline", icon: "arrow.down.circle.fill") }
                if item.encrypted { BadgePill(text: "Encrypted", icon: "lock.fill", colour: VD.violet) }
                if item.owned { BadgePill(text: "Owned", icon: "person.fill", colour: VD.warning) }
            }
        }
    }

    private var actionRow: some View {
        HStack(spacing: 10) {
            actionButton("shippingbox.fill", "Copy", filled: true)
            actionButton("link", "Shortcut")
            actionButton("arrow.down", "Download")
            actionButton("square.and.arrow.up", "Share")
            if item.owned { actionButton("arrow.right.doc.on.clipboard", "Move") }
        }
    }

    private func actionButton(_ icon: String, _ label: String, filled: Bool = false) -> some View {
        VStack(spacing: 7) {
            IconButton(systemName: icon, label: label, filled: filled) { actionItem = item }
            Text(label).font(.system(size: 10, weight: .semibold)).foregroundStyle(.secondary).lineLimit(1)
        }
        .frame(maxWidth: .infinity)
    }

    private var details: some View {
        VStack(alignment: .leading, spacing: 12) {
            SectionHeader(title: "Details", actionIcon: nil)
            detailRow("Type", item.kind.title, "doc.fill")
            detailRow("Size", item.size, "externaldrive.fill")
            detailRow("Storage", storageLabel, "shippingbox.fill")
        }
        .padding(16).vdCard()
    }

    private var storageLabel: String {
        switch item.mode {
        case .vault: return "Vault channel"
        case .reference: return "Shortcut to source"
        case .source: return "Source chat"
        }
    }

    private var provenance: some View {
        VStack(alignment: .leading, spacing: 12) {
            SectionHeader(title: "Provenance", actionIcon: nil)
            detailRow("Source chat", item.sourceChat ?? "Not recorded", "paperplane.fill")
            detailRow("Original name", item.name, "textformat")
            detailRow("Date", item.detail, "calendar")
        }
        .padding(16).vdCard()
    }

    private func detailRow(_ label: String, _ value: String, _ icon: String) -> some View {
        HStack(spacing: 12) {
            Image(systemName: icon).foregroundStyle(VD.accent).frame(width: 24)
            Text(label).foregroundStyle(.secondary)
            Spacer()
            Text(value).fontWeight(.medium).multilineTextAlignment(.trailing)
        }
        .font(.subheadline)
    }
}
