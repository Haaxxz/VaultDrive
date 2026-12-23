import SwiftUI

struct TransfersView: View {
    @EnvironmentObject private var session: AppSession
    @Binding var dark: Bool

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                HStack {
                    VStack(alignment: .leading, spacing: 2) {
                        Text("Transfers").font(.system(size: 32, weight: .bold))
                        Text("Downloads, uploads and Vault copies")
                            .font(.subheadline).foregroundStyle(.secondary)
                    }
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
            StatePanel(kind: .error, title: "Transfers unavailable", message: message) {
                Task { await session.reload() }
            }
        case .idle, .loaded:
            if session.transfers.isEmpty {
                StatePanel(kind: .empty, title: "No transfers",
                           message: "Downloads, uploads, relay copies and Vault copies will queue here with pause and resume.")
            } else {
                ForEach(session.transfers) { transfer in
                    TransferRow(transfer: transfer)
                }
            }
        }
    }
}

struct TransferRow: View {
    let transfer: Transfer

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack(spacing: 12) {
                Image(systemName: transfer.directionIcon)
                    .font(.system(size: 17, weight: .semibold))
                    .foregroundStyle(stateColour)
                    .frame(width: VD.iconTile, height: VD.iconTile)
                    .background(stateColour.opacity(0.13))
                    .clipShape(RoundedRectangle(cornerRadius: 13, style: .continuous))
                VStack(alignment: .leading, spacing: 3) {
                    Text(transfer.name).font(.system(size: 15, weight: .medium)).lineLimit(1)
                    Text("\(transfer.directionLabel) · \(transfer.size) · \(transfer.state.label)")
                        .font(.system(size: 12)).foregroundStyle(.secondary).lineLimit(1)
                }
                Spacer()
                Image(systemName: actionIcon)
                    .font(.system(size: 22, weight: .semibold))
                    .foregroundStyle(stateColour)
                    .frame(width: VD.touchTarget, height: VD.touchTarget)
                    .accessibilityLabel(actionLabel)
            }
            ProgressView(value: min(max(transfer.progress, 0), 1)).tint(stateColour)
            HStack {
                Text(transfer.speed).font(.caption.weight(.semibold))
                Spacer()
                Text(transfer.eta).font(.caption).foregroundStyle(.secondary)
            }
            if let note = transfer.note {
                Label(note, systemImage: "info.circle.fill")
                    .font(.caption).foregroundStyle(.secondary)
            }
        }
        .padding(14)
        .vdCard(radius: VD.tileRadius)
    }

    private var stateColour: Color {
        switch transfer.state {
        case .running: return VD.accent
        case .paused: return VD.warning
        case .queued: return .secondary
        case .failed: return VD.destructive
        case .done: return VD.success
        }
    }
    private var actionIcon: String {
        switch transfer.state {
        case .running: return "pause.circle.fill"
        case .paused, .failed: return "play.circle.fill"
        case .queued: return "clock.fill"
        case .done: return "checkmark.circle.fill"
        }
    }
    private var actionLabel: String {
        switch transfer.state {
        case .running: return "Pause transfer"
        case .paused: return "Resume transfer"
        case .failed: return "Retry transfer"
        case .queued: return "Queued"
        case .done: return "Completed"
        }
    }
}
