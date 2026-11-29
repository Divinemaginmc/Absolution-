package com.example

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.FileProvider
import java.io.File
import androidx.compose.runtime.Immutable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.credentials.CredentialManager
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.RecallAiService
import com.example.auth.AuthScreen
import com.example.auth.NeonInkWelcomeOverlay
import com.example.auth.onGoogleSignInClicked
import com.example.auth.signOut
import com.example.core.configureAppCheck
import com.example.data.LocalVaultStore
import com.example.data.RecallRepository
import com.example.data.SettingsRepository
import com.example.model.AppSettings
import com.example.model.AppThemeMode
import com.example.model.MusicTrack
import com.example.ui.RecallViewModel
import com.example.ui.screens.RecallHomeScreen
import com.example.ui.theme.RecallTheme
import com.example.util.MaginMusicEngine
import com.example.util.ProceduralAmbientMixer
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Immutable
data class IncomingSharePayload(
    val id: Long,
    val title: String?,
    val text: String?,
    val imageUri: String?
)

class MainActivity : ComponentActivity() {
    private val incomingShareFlow = MutableStateFlow<IncomingSharePayload?>(null)
    private val incomingCommsRoomFlow = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        configureAppCheck(this, intent)
        com.example.util.NotificationHelper.createNotificationChannels(this)
        try {
            CookieManager.getInstance().setAcceptCookie(true)
        } catch (_: Exception) {
        }
        parseIncomingShareIntent(intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        )
        applyImmersiveFullscreen()

        setContent {
            val pendingShare by incomingShareFlow.collectAsStateWithLifecycle()
            val pendingCommsRoom by incomingCommsRoomFlow.collectAsStateWithLifecycle()
            AppContent(
                incomingShare = pendingShare,
                onShareConsumed = { incomingShareFlow.value = null },
                incomingCommsRoomCode = pendingCommsRoom,
                onCommsRoomConsumed = { incomingCommsRoomFlow.value = null }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        parseIncomingShareIntent(intent)
    }

    private fun parseIncomingShareIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            Intent.ACTION_SEND -> {
                val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT)
                val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
                @Suppress("DEPRECATION")
                val streamUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                val imgStr = streamUri?.toString()
                if (!subject.isNullOrBlank() || !sharedText.isNullOrBlank() || !imgStr.isNullOrBlank()) {
                    incomingShareFlow.value = IncomingSharePayload(
                        id = System.nanoTime(),
                        title = subject,
                        text = sharedText,
                        imageUri = imgStr
                    )
                }
            }
            Intent.ACTION_VIEW -> {
                val data = intent.data ?: return
                if (data.scheme == "absolution" && data.host == "share") {
                    val title = data.getQueryParameter("title")
                    val text = listOfNotNull(
                        data.getQueryParameter("text"),
                        data.getQueryParameter("url")
                    ).filter { it.isNotBlank() }.joinToString("\n")
                    if (!title.isNullOrBlank() || text.isNotBlank()) {
                        incomingShareFlow.value = IncomingSharePayload(
                            id = System.nanoTime(),
                            title = title,
                            text = text,
                            imageUri = null
                        )
                    }
                } else if (data.scheme == "absolution" && data.host == "comms") {
                    val room = data.getQueryParameter("room")?.trim()?.uppercase()
                    if (!room.isNullOrBlank()) {
                        incomingCommsRoomFlow.value = room
                    }
                }
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            applyImmersiveFullscreen()
        }
    }

    private fun applyImmersiveFullscreen() {
        setSystemBarsVisible(false)
    }

    fun setSystemBarsVisible(visible: Boolean) {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (visible) {
            controller.show(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    class AndroidBridge(private val context: Context) {
        @JavascriptInterface
        fun launchEmbeddedPsp(romFilePath: String): Boolean {
            return MainActivity.launchEmbeddedPsp(context, romFilePath)
        }
    }

    companion object {
        private const val PPSSPP_ACTIVITY_CLASS = "org.ppsspp.ppsspp.PpssppActivity"
        private const val PPSSPP_SHORTCUT_EXTRA = "org.ppsspp.ppsspp.Shortcuts"

        fun isEmbeddedPspAvailable(context: Context? = null): Boolean {
            val hasActivity = runCatching {
                Class.forName(PPSSPP_ACTIVITY_CLASS)
                true
            }.getOrDefault(false)
            if (!hasActivity) return false
            if (context == null) return true
            val nativeDir = context.applicationInfo?.nativeLibraryDir
            if (nativeDir.isNullOrBlank()) return false
            return File(nativeDir, "libppsspp_jni.so").exists()
        }

        fun launchEmbeddedPsp(context: Context, romUriOrPath: String): Boolean {
            val activityClass = runCatching { Class.forName(PPSSPP_ACTIVITY_CLASS) }.getOrNull()
                ?: return false
            return runCatching {
                runCatching { System.loadLibrary("ppsspp_jni") }
                val file = if (romUriOrPath.startsWith("/")) File(romUriOrPath) else null
                if (file != null && !file.exists()) return false

                val uri: Uri = try {
                    if (file != null) {
                        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                    } else {
                        val parsed = Uri.parse(romUriOrPath)
                        if (parsed.scheme == "file") {
                            val path = parsed.path
                            if (path != null && !File(path).exists()) return false
                        }
                        parsed
                    }
                } catch (_: Exception) {
                    if (file != null) Uri.fromFile(file) else Uri.parse(romUriOrPath)
                }

                val pspIntent = Intent(context, activityClass).apply {
                    action = Intent.ACTION_VIEW
                    setDataAndType(uri, "*/*")
                    putExtra(PPSSPP_SHORTCUT_EXTRA, true)
                    putExtra("org.ppsspp.ppsspp.Shortcuts", true)
                    putExtra("rom", romUriOrPath)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    // NO FLAG_ACTIVITY_NEW_TASK so PPSSPP runs directly inside Absolution's window & back stack
                    if (context !is Activity) {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                }
                context.startActivity(pspIntent)
                true
            }.getOrDefault(false)
        }
    }
}

@Composable
fun AppContent(
    incomingShare: IncomingSharePayload? = null,
    onShareConsumed: () -> Unit = {},
    incomingCommsRoomCode: String? = null,
    onCommsRoomConsumed: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settingsRepo = remember(context) { SettingsRepository(context.applicationContext) }
    val appSettings by settingsRepo.settingsFlow.collectAsStateWithLifecycle(
        initialValue = AppSettings()
    )

    val isSystemDark = isSystemInDarkTheme()
    val isDarkTheme = when (appSettings.themeMode) {
        AppThemeMode.CLEAN_LIGHT -> false
        AppThemeMode.SYSTEM -> isSystemDark
        AppThemeMode.ICHIGO_NEON,
        AppThemeMode.YOUTUBE_DARK,
        AppThemeMode.AMOLED_BLACK -> true
    }

    RecallTheme(
        themeMode = appSettings.themeMode,
        accentPalette = appSettings.accentPalette,
        fontScalePreset = appSettings.fontScalePreset,
        darkTheme = isDarkTheme
    ) {
        val isFirebaseInitialized = remember(context) {
            try {
                FirebaseApp.getApps(context).isNotEmpty() || FirebaseApp.initializeApp(context) != null
            } catch (_: Exception) {
                false
            }
        }

        var currentUser by remember {
            mutableStateOf<FirebaseUser?>(
                if (isFirebaseInitialized) {
                    try {
                        Firebase.auth.currentUser
                    } catch (_: Exception) {
                        null
                    }
                } else null
            )
        }

        if (isFirebaseInitialized) {
            DisposableEffect(Unit) {
                val listener = FirebaseAuth.AuthStateListener { auth ->
                    currentUser = auth.currentUser
                }
                Firebase.auth.addAuthStateListener(listener)
                onDispose { Firebase.auth.removeAuthStateListener(listener) }
            }
        }

        val user = currentUser
        val inGuestMode = user == null && appSettings.guestModeEnabled

        if (user == null && !inGuestMode) {
            AuthScreen(
                settings = appSettings,
                onAuthSuccess = { preferredName, preferredAvatarUri ->
                    try {
                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().flush()
                    } catch (_: Exception) {
                    }
                    scope.launch {
                        settingsRepo.updateGuestProfile(
                            displayName = preferredName.ifBlank { null },
                            avatarUri = preferredAvatarUri
                        )
                        settingsRepo.setGuestModeEnabled(false)
                    }
                    if (isFirebaseInitialized) {
                        currentUser = Firebase.auth.currentUser
                    }
                },
                onContinueAsGuest = { chosenName, chosenAvatarUri ->
                    scope.launch {
                        settingsRepo.enterGuestMode(chosenName, chosenAvatarUri)
                    }
                }
            )
            return@RecallTheme
        }

        val resolvedUid = user?.uid ?: "local_guest"
        val resolvedName = if (user != null) {
            user.displayName?.takeIf { it.isNotBlank() }
                ?: appSettings.guestDisplayName.takeIf { it != "Creator" }
                ?: user.email?.substringBefore("@")
                ?: "Creator"
        } else {
            appSettings.guestDisplayName.ifBlank { "Creator" }
        }
        val resolvedAvatarUri = appSettings.guestAvatarUri ?: user?.photoUrl?.toString()

        val credentialManager = remember(context) { CredentialManager.create(context) }
        var showLaunchWelcome by rememberSaveable(resolvedUid) {
            mutableStateOf(appSettings.showWelcomeOnLaunch)
        }

        val lifecycleOwner = LocalLifecycleOwner.current
        DisposableEffect(lifecycleOwner, appSettings.ambientRainVolume, appSettings.ambientVinylVolume, appSettings.ambientCyberVolume) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_STOP) {
                    MaginMusicEngine.pauseOnBackground()
                    ProceduralAmbientMixer.pauseOnBackground()
                } else if (event == Lifecycle.Event.ON_RESUME) {
                    ProceduralAmbientMixer.resumeIfConfigured(
                        appSettings.ambientRainVolume,
                        appSettings.ambientVinylVolume,
                        appSettings.ambientCyberVolume
                    )
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }

        LaunchedEffect(resolvedUid) {
            val persisted = settingsRepo.settingsFlow.first()
            MaginMusicEngine.playAppStartJingle(persisted.appStartJingle, scope, persisted.musicVolume)
            if (persisted.autoPlayMusicOnStart && persisted.selectedMusicTrack != MusicTrack.OFF) {
                MaginMusicEngine.playTrack(persisted.selectedMusicTrack, scope, persisted.musicVolume)
            }
            ProceduralAmbientMixer.resumeIfConfigured(
                persisted.ambientRainVolume,
                persisted.ambientVinylVolume,
                persisted.ambientCyberVolume
            )
        }

        key(resolvedUid, inGuestMode) {
            val viewModel: RecallViewModel = viewModel(
                key = "${resolvedUid}_$inGuestMode",
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        val repo = if (!inGuestMode && isFirebaseInitialized) {
                            val databaseId = app.getString(R.string.firestore_database_id)
                            RecallRepository(FirebaseFirestore.getInstance(databaseId))
                        } else {
                            null
                        }
                        RecallViewModel(
                            repository = repo,
                            localVault = LocalVaultStore(app),
                            aiService = RecallAiService(),
                            settingsRepository = SettingsRepository(app),
                            currentUserId = resolvedUid,
                            currentDisplayName = resolvedName,
                            isGuestMode = inGuestMode,
                            appContext = app.applicationContext
                        )
                    }
                }
            )

            val userProfile by viewModel.userProfile.collectAsStateWithLifecycle()
            val activeName = userProfile?.displayName?.ifBlank { resolvedName } ?: resolvedName
            val activeAvatar = userProfile?.avatarUri ?: resolvedAvatarUri

            Box(modifier = Modifier.fillMaxSize()) {
                RecallHomeScreen(
                    viewModel = viewModel,
                    onConnectGoogle = {
                        if (!isFirebaseInitialized) {
                            viewModel.showMessage("Cloud sync requires google-services.json configuration.")
                        } else {
                            onGoogleSignInClicked(
                                context = context,
                                credentialManager = credentialManager,
                                onAuthSuccess = {
                                    try {
                                        CookieManager.getInstance().setAcceptCookie(true)
                                        CookieManager.getInstance().flush()
                                    } catch (_: Exception) {
                                    }
                                    scope.launch { settingsRepo.setGuestModeEnabled(false) }
                                    currentUser = Firebase.auth.currentUser
                                },
                                onAuthError = { msg -> viewModel.showMessage(msg) },
                                scope = scope
                            )
                        }
                    },
                    onSignOut = {
                        if (inGuestMode) {
                            scope.launch { settingsRepo.setGuestModeEnabled(false) }
                        } else {
                            signOut(credentialManager = credentialManager, scope = scope) {
                                scope.launch { settingsRepo.setGuestModeEnabled(false) }
                            }
                        }
                    },
                    incomingShare = incomingShare,
                    onShareConsumed = onShareConsumed,
                    incomingCommsRoomCode = incomingCommsRoomCode,
                    onCommsRoomConsumed = onCommsRoomConsumed,
                    isLaunchWelcomeVisible = showLaunchWelcome && appSettings.showWelcomeOnLaunch
                )

                if (showLaunchWelcome && appSettings.showWelcomeOnLaunch) {
                    NeonInkWelcomeOverlay(
                        displayName = activeName,
                        avatarUri = activeAvatar,
                        settings = appSettings,
                        onComplete = { showLaunchWelcome = false }
                    )
                }
            }
        }
    }
}
