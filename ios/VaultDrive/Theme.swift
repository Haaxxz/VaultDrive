import SwiftUI

enum VD {
    static let screenPadding: CGFloat = 20
    static let cardPadding: CGFloat = 16
    static let gridGap: CGFloat = 12
    static let sectionGap: CGFloat = 24
    static let cardRadius: CGFloat = 20
    static let tileRadius: CGFloat = 18
    static let iconTile: CGFloat = 40
    static let touchTarget: CGFloat = 44
    static let accent = Color(red: 0.16, green: 0.67, blue: 0.93)
    static let violet = Color(red: 0.49, green: 0.36, blue: 1.0)
    static let success = Color(red: 0.07, green: 0.72, blue: 0.42)
    static let warning = Color(red: 0.96, green: 0.62, blue: 0.04)
    static let destructive = Color(red: 0.98, green: 0.36, blue: 0.31)
    static var heroGradient: LinearGradient {
        LinearGradient(colors: [Color(red: 0.05, green: 0.65, blue: 0.91),
                                Color(red: 0.39, green: 0.40, blue: 0.95),
                                Color(red: 0.66, green: 0.33, blue: 0.97)],
                       startPoint: .topLeading, endPoint: .bottomTrailing)
    }
}

extension Color {
    static func vdBackground(_ scheme: ColorScheme) -> Color {
        scheme == .dark ? Color(red: 0.03, green: 0.04, blue: 0.08)
                        : Color(red: 0.96, green: 0.97, blue: 0.98)
    }
    static func vdCard(_ scheme: ColorScheme) -> Color {
        scheme == .dark ? Color(red: 0.07, green: 0.09, blue: 0.15) : .white
    }
    static func vdLine(_ scheme: ColorScheme) -> Color {
        scheme == .dark ? Color.white.opacity(0.09) : Color.black.opacity(0.06)
    }
}

struct VDCard: ViewModifier {
    @Environment(\.colorScheme) private var scheme
    var radius: CGFloat = VD.cardRadius
    func body(content: Content) -> some View {
        content
            .background(Color.vdCard(scheme))
            .clipShape(RoundedRectangle(cornerRadius: radius, style: .continuous))
            .overlay(RoundedRectangle(cornerRadius: radius, style: .continuous)
                .stroke(Color.vdLine(scheme), lineWidth: 1))
            .shadow(color: scheme == .dark ? .clear : Color.black.opacity(0.05),
                    radius: 14, x: 0, y: 6)
    }
}

extension View {
    func vdCard(radius: CGFloat = VD.cardRadius) -> some View { modifier(VDCard(radius: radius)) }
    func vdScreen() -> some View {
        modifier(VDScreen())
    }
}

struct VDScreen: ViewModifier {
    @Environment(\.colorScheme) private var scheme
    func body(content: Content) -> some View {
        content.background(Color.vdBackground(scheme).ignoresSafeArea())
    }
}

struct IconButton: View {
    let systemName: String
    let label: String
    var filled = false
    let action: () -> Void
    @Environment(\.colorScheme) private var scheme
    var body: some View {
        Button(action: action) {
            Image(systemName: systemName)
                .font(.system(size: 17, weight: .semibold))
                .foregroundStyle(filled ? .white : .primary)
                .frame(width: VD.touchTarget, height: VD.touchTarget)
                .background(filled ? AnyShapeStyle(VD.heroGradient)
                                   : AnyShapeStyle(Color.vdCard(scheme)))
                .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
                .overlay(RoundedRectangle(cornerRadius: 14, style: .continuous)
                    .stroke(Color.vdLine(scheme), lineWidth: filled ? 0 : 1))
        }
        .buttonStyle(.plain)
        .accessibilityLabel(label)
    }
}

struct FilterChip: View {
    let title: String
    let icon: String?
    let selected: Bool
    let action: () -> Void
    @Environment(\.colorScheme) private var scheme
    var body: some View {
        Button(action: action) {
            HStack(spacing: 6) {
                if let icon { Image(systemName: icon).font(.system(size: 12, weight: .semibold)) }
                Text(title).font(.subheadline.weight(.semibold))
            }
            .padding(.horizontal, 13).padding(.vertical, 9)
            .foregroundStyle(selected ? Color.vdBackground(scheme) : .primary)
            .background(selected ? Color.primary : Color.vdCard(scheme))
            .clipShape(Capsule())
            .overlay(Capsule().stroke(Color.vdLine(scheme), lineWidth: selected ? 0 : 1))
        }
        .buttonStyle(.plain)
    }
}

struct BadgePill: View {
    let text: String
    let icon: String
    var colour: Color = VD.accent
    var body: some View {
        HStack(spacing: 4) {
            Image(systemName: icon).font(.system(size: 9, weight: .bold))
            Text(text).font(.system(size: 10, weight: .bold))
        }
        .foregroundStyle(colour)
        .padding(.horizontal, 7).padding(.vertical, 3)
        .background(colour.opacity(0.13))
        .clipShape(Capsule())
    }
}

struct SectionHeader: View {
    let title: String
    var actionIcon: String? = "chevron.right"
    var action: (() -> Void)? = nil
    var body: some View {
        HStack(alignment: .firstTextBaseline) {
            Text(title).font(.system(size: 17, weight: .semibold))
            Spacer()
            if let actionIcon, let action {
                Button(action: action) {
                    Image(systemName: actionIcon).font(.system(size: 13, weight: .semibold))
                        .foregroundStyle(VD.accent)
                        .frame(width: 32, height: 32)
                }
                .buttonStyle(.plain)
                .accessibilityLabel("See all \(title)")
            }
        }
    }
}

struct SkeletonRow: View {
    @State private var pulse = false
    var body: some View {
        HStack(spacing: 12) {
            RoundedRectangle(cornerRadius: 13, style: .continuous)
                .fill(Color.secondary.opacity(0.16)).frame(width: 40, height: 40)
            VStack(alignment: .leading, spacing: 8) {
                RoundedRectangle(cornerRadius: 5).fill(Color.secondary.opacity(0.18)).frame(width: 168, height: 12)
                RoundedRectangle(cornerRadius: 5).fill(Color.secondary.opacity(0.12)).frame(width: 104, height: 10)
            }
            Spacer()
        }
        .padding(12)
        .opacity(pulse ? 0.55 : 1)
        .animation(.easeInOut(duration: 0.9).repeatForever(autoreverses: true), value: pulse)
        .onAppear { pulse = true }
        .accessibilityHidden(true)
    }
}

struct StatePanel: View {
    enum Kind { case empty, loading, error, offline }
    let kind: Kind
    var title: String
    var message: String
    var retry: (() -> Void)? = nil
    var icon: String {
        switch kind {
        case .empty: return "tray"
        case .loading: return "arrow.triangle.2.circlepath"
        case .error: return "exclamationmark.triangle.fill"
        case .offline: return "wifi.slash"
        }
    }
    var tint: Color {
        switch kind {
        case .empty: return VD.accent
        case .loading: return VD.violet
        case .error: return VD.warning
        case .offline: return .secondary
        }
    }
    var body: some View {
        VStack(spacing: 12) {
            if kind == .loading {
                VStack(spacing: 10) { SkeletonRow(); SkeletonRow(); SkeletonRow() }
            } else {
                Image(systemName: icon)
                    .font(.system(size: 26, weight: .semibold))
                    .foregroundStyle(tint)
                    .frame(width: 64, height: 64)
                    .background(tint.opacity(0.12))
                    .clipShape(RoundedRectangle(cornerRadius: 20, style: .continuous))
                Text(title).font(.headline)
                Text(message).font(.subheadline).foregroundStyle(.secondary)
                    .multilineTextAlignment(.center)
                if let retry {
                    Button(action: retry) {
                        Label("Try again", systemImage: "arrow.clockwise")
                            .font(.subheadline.weight(.semibold))
                            .padding(.horizontal, 16).padding(.vertical, 10)
                            .background(VD.heroGradient).foregroundStyle(.white)
                            .clipShape(Capsule())
                    }
                    .buttonStyle(.plain)
                }
            }
        }
        .frame(maxWidth: .infinity)
        .padding(24)
        .vdCard()
    }
}
