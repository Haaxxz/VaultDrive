import SwiftUI

struct SettingsView: View {
    @EnvironmentObject private var session: AppSession
    @Binding var dark: Bool
    @State private var confirmSignOut = false
    @State private var confirmForget = false

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 18) {
                HStack {
                    Text("Settings").font(.system(size: 32, weight: .bold))
                    Spacer()
                    IconButton(systemName: dark ? "sun.max.fill" : "moon.fill",
                               label: dark ? "Light mode" : "Dark mode") { dark.toggle() }
                }
                .padding(.top, 8)

                accountCard
                group("Appearance") {
                    toggleRow("Dark mode", dark ? "sun.max.fill" : "moon.fill", isOn: $dark)
                }
                group("Telegram") {
                    navRow("Connection", "paperplane.fill", value: session.isAuthenticated ? "Signed in" : "Signed out")
                    navRow("Saved API details", "key.fill", value: session.savedCredentials == nil ? "None" : "Keychain")
                    Button(role: .destructive) { confirmForget = true } label: {
                        actionRow("Forget saved API details", "trash")
                    }
                    .buttonStyle(.plain)
                    .disabled(session.savedCredentials == nil)
                }
                group("Vault") {
                    navRow("Index", "magnifyingglass", value: indexValue)
                    navRow("Chats", "folder.fill", value: "\(session.chats.count)")
                    navRow("Transfers", "arrow.up.arrow.down", value: "\(session.transfers.count)")
                }
                group("About") {
                    navRow("Version", "info.circle.fill", value: "0.1.0")
                    navRow("Telegram engine", "gearshape.2.fill", value: "TDLib pending")
                }
                Button(role: .destructive) { confirmSignOut = true } label: {
                    Label("Sign out", systemImage: "rectangle.portrait.and.arrow.right")
                        .font(.headline)
                        .frame(maxWidth: .infinity, minHeight: 52)
                        .background(VD.destructive.opacity(0.12))
                        .clipShape(RoundedRectangle(cornerRadius: 17, style: .continuous))
                }
                .buttonStyle(.plain)
            }
            .padding(.horizontal, VD.screenPadding).padding(.bottom, 28)
        }
        .vdScreen()
        .navigationBarHidden(true)
        .confirmationDialog("Sign out of VaultDrive?", isPresented: $confirmSignOut, titleVisibility: .visible) {
            Button("Sign out", role: .destructive) { Task { await session.logout() } }
            Button("Cancel", role: .cancel) {}
        } message: {
            Text("Your Telegram files stay untouched. Saved API details remain in Keychain unless you forget them.")
        }
        .confirmationDialog("Forget saved API details?", isPresented: $confirmForget, titleVisibility: .visible) {
            Button("Forget", role: .destructive) { session.forgetSavedCredentials() }
            Button("Cancel", role: .cancel) {}
        } message: {
            Text("The API ID, API hash and phone number will be removed from this device’s Keychain.")
        }
    }

    private var indexValue: String {
        switch session.loadState {
        case .idle: return "Not loaded"
        case .loading: return "Indexing"
        case .loaded: return "Ready"
        case .failed: return "Unavailable"
        }
    }

    private var accountCard: some View {
        HStack(spacing: 14) {
            Text(initials)
                .font(.system(size: 20, weight: .bold)).foregroundStyle(.white)
                .frame(width: 58, height: 58)
                .background(VD.heroGradient)
                .clipShape(RoundedRectangle(cornerRadius: 18, style: .continuous))
            VStack(alignment: .leading, spacing: 4) {
                Text(session.account?.displayName ?? "Telegram account")
                    .font(.system(size: 18, weight: .bold)).lineLimit(1)
                Text(accountDetail).font(.subheadline).foregroundStyle(.secondary).lineLimit(1)
                BadgePill(text: session.isAuthenticated ? "Signed in" : "Signed out",
                          icon: session.isAuthenticated ? "checkmark.circle.fill" : "lock.fill",
                          colour: session.isAuthenticated ? VD.success : VD.warning)
            }
            Spacer()
        }
        .padding(16).vdCard()
    }

    private var initials: String {
        let name = session.account?.displayName ?? "T"
        return String(name.split(separator: " ").prefix(2).compactMap(\.first)).uppercased()
    }
    private var accountDetail: String {
        if let username = session.account?.username { return "@\(username)" }
        if let phone = session.account?.phoneNumber { return phone }
        return "Telegram"
    }

    private func group<Content: View>(_ title: String, @ViewBuilder content: () -> Content) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            Text(title).font(.system(size: 13, weight: .bold))
                .foregroundStyle(.secondary).textCase(.uppercase)
            VStack(spacing: 4) { content() }
                .padding(12).vdCard()
        }
    }

    private func toggleRow(_ title: String, _ icon: String, isOn: Binding<Bool>) -> some View {
        HStack(spacing: 12) {
            Image(systemName: icon).foregroundStyle(VD.accent).frame(width: 24)
            Text(title)
            Spacer()
            Toggle("", isOn: isOn).labelsHidden().tint(VD.accent)
        }
        .padding(.vertical, 6)
    }

    private func navRow(_ title: String, _ icon: String, value: String) -> some View {
        HStack(spacing: 12) {
            Image(systemName: icon).foregroundStyle(VD.accent).frame(width: 24)
            Text(title)
            Spacer()
            Text(value).foregroundStyle(.secondary)
        }
        .padding(.vertical, 6)
    }

    private func actionRow(_ title: String, _ icon: String) -> some View {
        HStack(spacing: 12) {
            Image(systemName: icon).foregroundStyle(VD.destructive).frame(width: 24)
            Text(title).foregroundStyle(VD.destructive)
            Spacer()
        }
        .padding(.vertical, 6)
        .contentShape(Rectangle())
    }
}
