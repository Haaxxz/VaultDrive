import SwiftUI

struct FileIconTile: View {
    let kind: FileKind
    var size: CGFloat = VD.iconTile
    var body: some View {
        Image(systemName: kind.icon)
            .font(.system(size: size * 0.52, weight: .semibold))
            .foregroundStyle(kind.tint)
            .frame(width: size, height: size)
            .background(kind.tint.opacity(0.13))
            .clipShape(RoundedRectangle(cornerRadius: size * 0.32, style: .continuous))
            .accessibilityHidden(true)
    }
}

struct FileRow: View {
    let item: VaultItem
    var selecting = false
    var selected = false
    var onAction: (() -> Void)? = nil
    var body: some View {
        HStack(spacing: 12) {
            if selecting {
                Image(systemName: selected ? "checkmark.circle.fill" : "circle")
                    .font(.system(size: 22))
                    .foregroundStyle(selected ? VD.accent : .secondary)
            }
            FileIconTile(kind: item.kind)
            VStack(alignment: .leading, spacing: 4) {
                Text(item.name)
                    .font(.system(size: 15, weight: .medium))
                    .lineLimit(1)
                Text("\(item.size) · \(item.detail)")
                    .font(.system(size: 12))
                    .foregroundStyle(.secondary)
                    .lineLimit(1)
                HStack(spacing: 6) {
                    if let badge = item.mode.badge {
                        BadgePill(text: badge.0, icon: badge.1,
                                  colour: item.mode == .vault ? VD.success : VD.violet)
                    }
                    if item.offline { BadgePill(text: "Offline", icon: "arrow.down.circle.fill", colour: VD.accent) }
                    if item.encrypted { BadgePill(text: "Encrypted", icon: "lock.fill", colour: VD.violet) }
                    if item.favourite { BadgePill(text: "Favourite", icon: "star.fill", colour: VD.warning) }
                }
            }
            Spacer(minLength: 4)
            if let onAction, !selecting {
                Button(action: onAction) {
                    Image(systemName: "ellipsis")
                        .font(.system(size: 15, weight: .semibold))
                        .frame(width: VD.touchTarget, height: VD.touchTarget)
                }
                .buttonStyle(.plain)
                .accessibilityLabel("Actions for \(item.name)")
            }
        }
        .padding(12)
        .vdCard(radius: VD.tileRadius)
        .overlay(
            RoundedRectangle(cornerRadius: VD.tileRadius, style: .continuous)
                .stroke(selected ? VD.accent : .clear, lineWidth: 2)
        )
    }
}

struct FileTile: View {
    let item: VaultItem
    var selecting = false
    var selected = false
    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack {
                FileIconTile(kind: item.kind)
                Spacer()
                if selecting {
                    Image(systemName: selected ? "checkmark.circle.fill" : "circle")
                        .foregroundStyle(selected ? VD.accent : .secondary)
                } else if item.mode == .vault {
                    Image(systemName: "checkmark.seal.fill").foregroundStyle(VD.success)
                        .accessibilityLabel("In Vault")
                } else if item.mode == .reference {
                    Image(systemName: "link").foregroundStyle(VD.violet)
                        .accessibilityLabel("Shortcut")
                }
            }
            Text(item.name).font(.system(size: 14, weight: .medium)).lineLimit(2)
                .frame(maxWidth: .infinity, alignment: .leading)
            Text("\(item.size) · \(item.detail)").font(.system(size: 11))
                .foregroundStyle(.secondary).lineLimit(1)
        }
        .padding(14)
        .frame(maxWidth: .infinity, alignment: .leading)
        .vdCard(radius: VD.tileRadius)
        .overlay(RoundedRectangle(cornerRadius: VD.tileRadius, style: .continuous)
            .stroke(selected ? VD.accent : .clear, lineWidth: 2))
    }
}

struct ChatRow: View {
    let chat: ChatFolder
    var body: some View {
        HStack(spacing: 12) {
            Text(chat.initials)
                .font(.system(size: 16, weight: .bold))
                .foregroundStyle(.white)
                .frame(width: 50, height: 50)
                .background(LinearGradient(colors: chat.gradient, startPoint: .topLeading, endPoint: .bottomTrailing))
                .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
            VStack(alignment: .leading, spacing: 4) {
                HStack(spacing: 6) {
                    Text(chat.name).font(.system(size: 15, weight: .semibold)).lineLimit(1)
                    if chat.pinned {
                        Image(systemName: "pin.fill").font(.system(size: 10)).foregroundStyle(.secondary)
                            .accessibilityLabel("Pinned")
                    }
                    if chat.archived { BadgePill(text: "Archived", icon: "archivebox.fill", colour: .secondary) }
                }
                Text("\(chat.kindLabel) · \(chat.fileCount) · \(chat.totalSize)")
                    .font(.system(size: 12)).foregroundStyle(.secondary).lineLimit(1)
            }
            Spacer()
            VStack(alignment: .trailing, spacing: 6) {
                Text(chat.lastActivity).font(.system(size: 11)).foregroundStyle(.secondary)
                if chat.unread > 0 {
                    Text("\(chat.unread)")
                        .font(.system(size: 11, weight: .bold)).foregroundStyle(.white)
                        .padding(.horizontal, 7).frame(minWidth: 22, minHeight: 22)
                        .background(VD.accent).clipShape(Capsule())
                } else {
                    Image(systemName: "chevron.right").font(.system(size: 12, weight: .semibold))
                        .foregroundStyle(.secondary)
                }
            }
        }
        .padding(12)
        .vdCard(radius: VD.tileRadius)
    }
}

struct CollectionTile: View {
    let folder: VaultFolder
    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            Image(systemName: folder.icon)
                .font(.system(size: 20, weight: .semibold))
                .foregroundStyle(folder.tint)
                .frame(width: VD.iconTile, height: VD.iconTile)
                .background(folder.tint.opacity(0.13))
                .clipShape(RoundedRectangle(cornerRadius: 13, style: .continuous))
            VStack(alignment: .leading, spacing: 3) {
                Text(folder.name).font(.system(size: 15, weight: .semibold)).lineLimit(1)
                Text("\(folder.count) · \(folder.size)").font(.system(size: 12))
                    .foregroundStyle(.secondary).lineLimit(1)
            }
        }
        .padding(15)
        .frame(maxWidth: .infinity, alignment: .leading)
        .vdCard()
    }
}

/// Source actions are intentionally honest until TDLib file operations are
/// linked: choosing one explains the pending engine instead of faking success.
struct SourceActions: ViewModifier {
    @Binding var item: VaultItem?
    @State private var unavailableAction: String?

    func body(content: Content) -> some View {
        content
            .confirmationDialog(
                item?.name ?? "File",
                isPresented: Binding(get: { item != nil }, set: { if !$0 { item = nil } }),
                titleVisibility: .visible
            ) {
                Button { choose("Copy to Vault") } label: { Label("Copy to Vault", systemImage: "shippingbox.fill") }
                Button { choose("Add Shortcut") } label: { Label("Add Shortcut", systemImage: "link") }
                if item?.owned == true {
                    Button(role: .destructive) { choose("Move to Vault") } label: {
                        Label("Move to Vault and Delete Original", systemImage: "arrow.right.doc.on.clipboard")
                    }
                }
                Button { choose("Download") } label: { Label("Download", systemImage: "arrow.down.circle.fill") }
                Button { choose("Share") } label: { Label("Share", systemImage: "square.and.arrow.up") }
                Button("Cancel", role: .cancel) { item = nil }
            } message: {
                Text("Copy is server-side into your vault. Shortcut stays in the source chat.")
            }
            .alert("TDLib not linked yet", isPresented: Binding(
                get: { unavailableAction != nil },
                set: { if !$0 { unavailableAction = nil } }
            )) {
                Button("OK", role: .cancel) { unavailableAction = nil }
            } message: {
                Text("\(unavailableAction ?? "This action") will unlock when the TDLib file engine is linked. Nothing was changed.")
            }
    }

    private func choose(_ action: String) {
        item = nil
        unavailableAction = action
    }
}

extension View {
    func sourceActions(item: Binding<VaultItem?>) -> some View { modifier(SourceActions(item: item)) }
}
