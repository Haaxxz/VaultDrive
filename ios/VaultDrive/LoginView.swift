import SwiftUI

struct LoginView: View {
    @EnvironmentObject private var session: AppSession
    @Binding var dark: Bool

    @State private var apiID = ""
    @State private var apiHash = ""
    @State private var phoneNumber = ""
    @State private var code = ""
    @State private var password = ""
    @State private var showHash = false
    @State private var showPassword = false
    @FocusState private var focusedField: Field?

    private enum Field { case apiID, apiHash, phone, code, password }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 22) {
                topBar
                hero
                stepIndicator
                if let error = session.errorMessage {
                    errorBanner(error)
                }
                switch session.authState {
                case .signedOut:
                    credentialsForm
                case let .waitingForCode(phone):
                    codeForm(phone: phone)
                case let .waitingForPassword(hint):
                    passwordForm(hint: hint)
                case .authenticated:
                    EmptyView()
                }
                privacyNote
            }
            .padding(.horizontal, VD.screenPadding)
            .padding(.top, 10)
            .padding(.bottom, 32)
            .frame(maxWidth: 560)
            .frame(maxWidth: .infinity)
        }
        .vdScreen()
        .onAppear { prefillSavedCredentials() }
        .onChange(of: session.savedCredentials) { _, _ in prefillSavedCredentials() }
    }

    private var topBar: some View {
        HStack {
            HStack(spacing: 10) {
                Image(systemName: "paperplane.fill")
                    .font(.system(size: 17, weight: .bold))
                    .foregroundStyle(.white)
                    .frame(width: 42, height: 42)
                    .background(VD.heroGradient)
                    .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
                Text("VaultDrive").font(.system(size: 17, weight: .bold))
            }
            Spacer()
            IconButton(systemName: dark ? "sun.max.fill" : "moon.fill",
                       label: dark ? "Light mode" : "Dark mode") { dark.toggle() }
        }
    }

    private var hero: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text("Your Telegram,\nbeautifully organised.")
                .font(.system(size: 34, weight: .bold))
                .tracking(-0.7)
                .fixedSize(horizontal: false, vertical: true)
            Text("Sign in to open your vault. Nothing is shown before Telegram confirms it is you.")
                .font(.system(size: 16))
                .foregroundStyle(.secondary)
                .fixedSize(horizontal: false, vertical: true)
            HStack(spacing: 8) {
                BadgePill(text: "Chats as folders", icon: "folder.fill", colour: VD.accent)
                BadgePill(text: "Pause / resume", icon: "pause.circle.fill", colour: VD.violet)
                BadgePill(text: "Keychain", icon: "key.fill", colour: VD.success)
            }
        }
        .padding(.top, 8)
    }

    private var stepIndicator: some View {
        HStack(spacing: 8) {
            step(icon: "key.fill", title: "API", active: isCredentialsStep, done: !isCredentialsStep)
            connector
            step(icon: "iphone", title: "Phone", active: isCredentialsStep, done: !isCredentialsStep)
            connector
            step(icon: "message.fill", title: "Code", active: isCodeStep, done: isPasswordStep)
            connector
            step(icon: "lock.fill", title: "2FA", active: isPasswordStep, done: false)
        }
        .accessibilityElement(children: .combine)
        .accessibilityLabel("Sign-in progress")
    }

    private var isCredentialsStep: Bool {
        if case .signedOut = session.authState { return true }
        return false
    }
    private var isCodeStep: Bool {
        if case .waitingForCode = session.authState { return true }
        return false
    }
    private var isPasswordStep: Bool {
        if case .waitingForPassword = session.authState { return true }
        return false
    }

    private func step(icon: String, title: String, active: Bool, done: Bool) -> some View {
        VStack(spacing: 6) {
            Image(systemName: done ? "checkmark" : icon)
                .font(.system(size: 14, weight: .bold))
                .foregroundStyle(active || done ? .white : .secondary)
                .frame(width: 38, height: 38)
                .background(active || done ? AnyShapeStyle(VD.heroGradient) : AnyShapeStyle(Color.secondary.opacity(0.12)))
                .clipShape(Circle())
            Text(title).font(.system(size: 11, weight: .semibold))
                .foregroundStyle(active ? .primary : .secondary)
        }
        .frame(width: 52)
    }

    private var connector: some View {
        Rectangle().fill(Color.secondary.opacity(0.18)).frame(height: 2).offset(y: -10)
    }

    private var credentialsForm: some View {
        VStack(alignment: .leading, spacing: 14) {
            fieldTitle("Telegram API", icon: "key.fill")
            loginField(icon: "number", placeholder: "API ID") {
                TextField("API ID", text: $apiID)
                    .keyboardType(.numberPad)
                    .textContentType(.username)
                    .focused($focusedField, equals: .apiID)
            }
            loginField(icon: "key.fill", placeholder: "API hash") {
                HStack(spacing: 8) {
                    Group {
                        if showHash {
                            TextField("API hash", text: $apiHash)
                        } else {
                            SecureField("API hash", text: $apiHash)
                        }
                    }
                    .textInputAutocapitalization(.never)
                    .autocorrectionDisabled()
                    .textContentType(.password)
                    .focused($focusedField, equals: .apiHash)
                    Button { showHash.toggle() } label: {
                        Image(systemName: showHash ? "eye.slash.fill" : "eye.fill")
                            .foregroundStyle(.secondary)
                            .frame(width: 36, height: 36)
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel(showHash ? "Hide API hash" : "Show API hash")
                }
            }
            fieldTitle("Phone number", icon: "iphone")
            loginField(icon: "phone.fill", placeholder: "+971 …") {
                TextField("+971 …", text: $phoneNumber)
                    .keyboardType(.phonePad)
                    .textContentType(.telephoneNumber)
                    .focused($focusedField, equals: .phone)
            }
            Text("Use the API ID and hash you created at my.telegram.org. They stay in this device’s Keychain.")
                .font(.footnote)
                .foregroundStyle(.secondary)
            primaryButton(title: "Continue", icon: "arrow.right", disabled: !credentialsValid) {
                Task { await session.beginLogin(apiIDText: apiID, apiHash: apiHash, phoneNumber: phoneNumber) }
            }
            if session.savedCredentials != nil {
                Button(role: .destructive) {
                    session.forgetSavedCredentials()
                    apiID = ""; apiHash = ""; phoneNumber = ""
                } label: {
                    Label("Forget saved API details", systemImage: "trash")
                        .font(.subheadline.weight(.semibold))
                }
                .frame(maxWidth: .infinity)
            }
        }
        .padding(18)
        .vdCard(radius: 24)
    }

    private func codeForm(phone: String) -> some View {
        VStack(alignment: .leading, spacing: 14) {
            fieldTitle("Verification code", icon: "message.fill")
            Text("Telegram sent a code to \(phone).")
                .font(.subheadline).foregroundStyle(.secondary)
            loginField(icon: "number.square.fill", placeholder: "Code") {
                TextField("Code", text: $code)
                    .keyboardType(.numberPad)
                    .textContentType(.oneTimeCode)
                    .focused($focusedField, equals: .code)
                    .onChange(of: code) { _, value in code = String(value.filter(\.isNumber).prefix(6)) }
            }
            primaryButton(title: "Verify", icon: "checkmark", disabled: code.count < 5) {
                Task { await session.submitCode(code) }
            }
            HStack {
                Button("Change number") { session.cancelLogin(); code = "" }
                Spacer()
                Button("Resend code") { Task { await session.resendCode() } }
            }
            .font(.subheadline.weight(.semibold))
            .disabled(session.isWorking)
        }
        .padding(18)
        .vdCard(radius: 24)
        .onAppear { focusedField = .code }
    }

    private func passwordForm(hint: String?) -> some View {
        VStack(alignment: .leading, spacing: 14) {
            fieldTitle("Two-step verification", icon: "lock.fill")
            Text(hint.map { "Hint: \($0)" } ?? "Enter your Telegram cloud password.")
                .font(.subheadline).foregroundStyle(.secondary)
            loginField(icon: "lock.fill", placeholder: "Password") {
                HStack(spacing: 8) {
                    Group {
                        if showPassword {
                            TextField("Password", text: $password)
                        } else {
                            SecureField("Password", text: $password)
                        }
                    }
                    .textInputAutocapitalization(.never)
                    .autocorrectionDisabled()
                    .textContentType(.password)
                    .focused($focusedField, equals: .password)
                    Button { showPassword.toggle() } label: {
                        Image(systemName: showPassword ? "eye.slash.fill" : "eye.fill")
                            .foregroundStyle(.secondary)
                            .frame(width: 36, height: 36)
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel(showPassword ? "Hide password" : "Show password")
                }
            }
            primaryButton(title: "Unlock Vault", icon: "lock.open.fill", disabled: password.isEmpty) {
                Task { await session.submitPassword(password); password = "" }
            }
            Button("Start again") { session.cancelLogin(); password = "" }
                .font(.subheadline.weight(.semibold))
                .disabled(session.isWorking)
        }
        .padding(18)
        .vdCard(radius: 24)
        .onAppear { focusedField = .password }
    }

    private var credentialsValid: Bool {
        Int(apiID) != nil && apiHash.trimmingCharacters(in: .whitespaces).count >= 16 &&
        phoneNumber.hasPrefix("+") && phoneNumber.filter(\.isNumber).count >= 7
    }

    private func fieldTitle(_ title: String, icon: String) -> some View {
        Label(title, systemImage: icon)
            .font(.system(size: 13, weight: .bold))
            .foregroundStyle(.secondary)
            .textCase(.uppercase)
    }

    private func loginField<Content: View>(icon: String, placeholder: String,
                                           @ViewBuilder content: () -> Content) -> some View {
        HStack(spacing: 12) {
            Image(systemName: icon)
                .font(.system(size: 15, weight: .semibold))
                .foregroundStyle(VD.accent)
                .frame(width: 24)
            content()
                .font(.system(size: 16, weight: .medium))
        }
        .padding(.horizontal, 14)
        .frame(minHeight: 54)
        .background(Color.secondary.opacity(0.08))
        .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
        .overlay(RoundedRectangle(cornerRadius: 16, style: .continuous)
            .stroke(Color.secondary.opacity(0.10), lineWidth: 1))
        .accessibilityElement(children: .contain)
        .accessibilityLabel(placeholder)
    }

    private func primaryButton(title: String, icon: String, disabled: Bool,
                               action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 10) {
                if session.isWorking {
                    ProgressView().tint(.white)
                } else {
                    Image(systemName: icon).font(.system(size: 15, weight: .bold))
                }
                Text(session.isWorking ? "Connecting…" : title)
                    .font(.system(size: 16, weight: .bold))
            }
            .foregroundStyle(.white)
            .frame(maxWidth: .infinity, minHeight: 54)
            .background(VD.heroGradient)
            .clipShape(RoundedRectangle(cornerRadius: 17, style: .continuous))
            .opacity(disabled || session.isWorking ? 0.45 : 1)
        }
        .buttonStyle(.plain)
        .disabled(disabled || session.isWorking)
    }

    private func errorBanner(_ message: String) -> some View {
        HStack(alignment: .top, spacing: 12) {
            Image(systemName: "exclamationmark.triangle.fill")
                .foregroundStyle(VD.warning)
                .frame(width: 24, height: 24)
            Text(message)
                .font(.subheadline)
                .fixedSize(horizontal: false, vertical: true)
            Spacer(minLength: 0)
        }
        .padding(14)
        .background(VD.warning.opacity(0.12))
        .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
        .overlay(RoundedRectangle(cornerRadius: 16, style: .continuous)
            .stroke(VD.warning.opacity(0.25), lineWidth: 1))
        .accessibilityElement(children: .combine)
    }

    private var privacyNote: some View {
        HStack(alignment: .top, spacing: 10) {
            Image(systemName: "lock.shield.fill").foregroundStyle(VD.success)
            Text("API details are stored only in Keychain. Verification codes and your 2FA password are never saved.")
                .font(.footnote)
                .foregroundStyle(.secondary)
                .fixedSize(horizontal: false, vertical: true)
        }
        .padding(.horizontal, 4)
    }

    private func prefillSavedCredentials() {
        guard apiID.isEmpty, apiHash.isEmpty, phoneNumber.isEmpty,
              let saved = session.savedCredentials else { return }
        apiID = String(saved.apiID)
        apiHash = saved.apiHash
        phoneNumber = saved.phoneNumber
    }
}
