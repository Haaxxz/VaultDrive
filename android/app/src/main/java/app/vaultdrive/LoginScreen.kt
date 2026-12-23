package app.vaultdrive

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun LoginScreen(
    state: AuthState,
    savedApiId: Int?,
    dark: Boolean,
    toggleDark: () -> Unit,
    onCredentials: (TelegramCredentials) -> Unit,
    onPhone: (String) -> Unit,
    onCode: (String) -> Unit,
    onPassword: (String) -> Unit,
    onRetry: () -> Unit
) {
    var apiId by remember(savedApiId) { mutableStateOf(savedApiId?.toString() ?: "") }
    var apiHash by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showHash by remember { mutableStateOf(false) }
    var showPassword by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(48.dp).clip(RoundedCornerShape(16.dp))
                    .background(Brush.linearGradient(listOf(AccentBlue, AccentViolet))),
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Default.Send, "VaultDrive", Modifier.size(24.dp), tint = Color.White) }
            Spacer(Modifier.weight(1f))
            IconBtn(if (dark) Icons.Default.LightMode else Icons.Default.DarkMode, "Appearance", toggleDark)
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Your Telegram vault", style = MaterialTheme.typography.headlineLarge)
            Text(
                "Sign in with your own Telegram API credentials. Nothing opens until Telegram confirms you.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        PremiumCard(Modifier.fillMaxWidth()) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(40.dp).clip(RoundedCornerShape(13.dp))
                        .background(AccentBlue.copy(alpha = .14f)),
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.Default.Lock, "Private", Modifier.size(22.dp), tint = AccentBlue) }
                Column(Modifier.weight(1f)) {
                    Text("Stored on this device only", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "API hash is encrypted with Android Keystore. Codes and 2FA are never saved.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        when (state) {
            AuthState.Loading -> {
                SkeletonRows()
                Text("Checking your Telegram session…", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            AuthState.NeedsCredentials, is AuthState.Error -> {
                StepLabel(1, "API credentials")
                LoginField(apiId, { apiId = it.filter(Char::isDigit) }, "API ID", Icons.Default.Badge, KeyboardType.Number)
                LoginField(
                    apiHash, { apiHash = it.trim() }, "API hash", Icons.Default.Key, KeyboardType.Password,
                    visualTransformation = if (showHash) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = if (showHash) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                    trailingLabel = if (showHash) "Hide API hash" else "Show API hash",
                    onTrailing = { showHash = !showHash }
                )
                Text(
                    "Create these at my.telegram.org → API development tools. Use the pair you already created if you have one.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                PrimaryAction("Continue") {
                    val id = apiId.toIntOrNull()
                    when {
                        id == null || id <= 0 -> localError = "Enter a valid numeric API ID."
                        apiHash.length < 16 -> localError = "Enter the full API hash."
                        else -> { localError = null; onCredentials(TelegramCredentials(id, apiHash)) }
                    }
                }
            }
            AuthState.NeedsPhone -> {
                StepLabel(2, "Phone number")
                LoginField(phone, { phone = it }, "Phone number", Icons.Default.Phone, KeyboardType.Phone)
                Text("Include country code, for example +971…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                PrimaryAction("Send code") {
                    if (phone.count(Char::isDigit) < 7) localError = "Enter a valid phone number with country code."
                    else { localError = null; onPhone(phone.trim()) }
                }
            }
            is AuthState.NeedsCode -> {
                StepLabel(3, "Verification code")
                Text("Code sent to ${state.phoneNumber}" + (state.hint?.let { " · $it" } ?: ""), color = MaterialTheme.colorScheme.onSurfaceVariant)
                LoginField(code, { code = it.filter(Char::isDigit).take(8) }, "Verification code", Icons.Default.Pin, KeyboardType.NumberPassword)
                PrimaryAction("Verify") {
                    if (code.length < 4) localError = "Enter the verification code from Telegram."
                    else { localError = null; onCode(code) }
                }
            }
            is AuthState.NeedsPassword -> {
                StepLabel(4, "Two-step verification")
                if (!state.hint.isNullOrBlank()) Text("Hint: ${state.hint}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                LoginField(
                    password, { password = it }, "2FA password", Icons.Default.Password, KeyboardType.Password,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                    trailingLabel = if (showPassword) "Hide password" else "Show password",
                    onTrailing = { showPassword = !showPassword }
                )
                PrimaryAction("Unlock Vault") {
                    if (password.isEmpty()) localError = "Enter your two-step verification password."
                    else { localError = null; onPassword(password) }
                }
            }
            is AuthState.Authenticated -> Unit // Root swaps to the app; login is not shown.
        }

        val error = localError ?: (state as? AuthState.Error)?.message
        if (error != null) {
            PremiumCard(Modifier.fillMaxWidth()) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.ErrorOutline, "Error", Modifier.size(24.dp), tint = DangerCoral)
                    Text(error, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    if (state is AuthState.Error && state.retryable) {
                        IconButton(onClick = onRetry, modifier = Modifier.size(44.dp)) {
                            Icon(Icons.Default.Refresh, "Retry", Modifier.size(22.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StepLabel(step: Int, title: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            Modifier.size(30.dp).clip(RoundedCornerShape(10.dp))
                .background(Brush.linearGradient(listOf(AccentBlue, AccentViolet))),
            contentAlignment = Alignment.Center
        ) { Text(step.toString(), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp) }
        Text(title, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun LoginField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    icon: ImageVector,
    keyboardType: KeyboardType,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailingIcon: ImageVector? = null,
    trailingLabel: String? = null,
    onTrailing: (() -> Unit)? = null
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label) },
        leadingIcon = { Icon(icon, label, Modifier.size(22.dp)) },
        trailingIcon = if (trailingIcon != null && onTrailing != null) {
            { IconButton(onClick = onTrailing, modifier = Modifier.size(44.dp)) { Icon(trailingIcon, trailingLabel, Modifier.size(22.dp)) } }
        } else null,
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        visualTransformation = visualTransformation,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType)
    )
}

@Composable
private fun PrimaryAction(label: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(54.dp),
        shape = RoundedCornerShape(16.dp)
    ) {
        Text(label, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.width(8.dp))
        Icon(Icons.Default.ArrowForward, null, Modifier.size(20.dp))
    }
}
