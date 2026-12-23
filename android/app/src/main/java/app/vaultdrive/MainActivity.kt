package app.vaultdrive

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { VaultDriveApp() }
    }
}

@Composable
fun VaultDriveApp() {
    val context = LocalContext.current
    val credentialStore = remember { KeystoreCredentialStore(context.applicationContext) }
    val client = remember { TdlibTelegramClient(context.applicationContext) }
    var authState by remember { mutableStateOf<AuthState>(AuthState.Loading) }
    var dark by remember { mutableStateOf(false) }
    var tab by remember { mutableIntStateOf(0) }
    var filesSearchOpen by remember { mutableStateOf(false) }
    var filesKind by remember { mutableStateOf<FileKind?>(null) }
    val savedCredentials = remember { credentialStore.load() }

    DisposableEffect(client) {
        client.setAuthStateListener { authState = it }
        client.start(savedCredentials)
        onDispose { client.setAuthStateListener(null) }
    }

    VaultDriveTheme(dark = dark) {
        val authenticated = authState as? AuthState.Authenticated
        if (authenticated == null) {
            // Login gate only: no tabs, FAB, files or settings before auth.
            Surface(color = MaterialTheme.colorScheme.background) {
                LoginScreen(
                    state = authState,
                    savedApiId = savedCredentials?.apiId,
                    dark = dark,
                    toggleDark = { dark = !dark },
                    onCredentials = { credentials ->
                        credentialStore.save(credentials)
                        client.submitCredentials(credentials)
                    },
                    onPhone = client::submitPhoneNumber,
                    onCode = client::submitVerificationCode,
                    onPassword = client::submitTwoFactorPassword,
                    onRetry = { client.start(credentialStore.load()) }
                )
            }
            return@VaultDriveTheme
        }

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    val tabs = listOf(
                        "Home" to Icons.Default.Home,
                        "Files" to Icons.Default.Folder,
                        "Gallery" to Icons.Default.PhotoLibrary,
                        "Transfers" to Icons.Default.SwapVert,
                        "Settings" to Icons.Default.Settings
                    )
                    tabs.forEachIndexed { index, item ->
                        NavigationBarItem(
                            selected = tab == index,
                            onClick = { tab = index },
                            icon = { Icon(item.second, item.first, Modifier.size(24.dp)) },
                            label = { Text(item.first) }
                        )
                    }
                }
            }
        ) { padding ->
            Box(Modifier.padding(padding)) {
                when (tab) {
                    0 -> HomeScreen(client, authenticated.user, dark, { dark = !dark },
                        onOpenFiles = { kind ->
                            filesKind = kind; filesSearchOpen = false; tab = 1
                        },
                        onSearch = {
                            filesKind = null; filesSearchOpen = true; tab = 1
                        })
                    1 -> FilesScreen(client, filesSearchOpen, filesKind)
                    2 -> GalleryScreen(client)
                    3 -> TransfersScreen(client)
                    else -> SettingsScreen(authenticated.user, dark, { dark = !dark }) {
                        client.logout()
                        tab = 0
                    }
                }
            }
        }
    }
}
