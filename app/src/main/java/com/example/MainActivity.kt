package com.example

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.RecallAiService
import com.example.auth.AuthScreen
import com.example.auth.LaunchWelcomeOverlay
import com.example.auth.NeonManifestoScreen
import com.example.auth.onGoogleSignInClicked
import com.example.auth.signOut
import com.example.core.configureAppCheck
import com.example.data.LocalVaultStore
import com.example.data.RecallRepository
import com.example.data.SettingsRepository
import com.example.model.AppSettings
import com.example.model.AppThemeMode
import com.example.ui.RecallViewModel
import com.example.ui.UiState
import com.example.ui.components.AtmosphericBackdrop
import com.example.ui.components.GlowingBrandLogo
import com.example.ui.screens.RecallHomeScreen
import com.example.ui.theme.RecallTheme
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        configureAppCheck(this, intent)
        com.example.util.NotificationHelper.createNotificationChannels(this)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        )
        setContent {
            AppContent()
        }
    }
}

@Composable
fun SplashScreen(
    settings: AppSettings,
    modifier: Modifier = Modifier
) {
    AtmosphericBackdrop(
        settings = settings,
        modifier = modifier.testTag("splash_screen")
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(28.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                GlowingBrandLogo(
                    size = 120.dp,
                    cornerRadius = 28.dp
                )
                Spacer(modifier = Modifier.height(18.dp))
                Text(
                    text = stringResource(id = R.string.app_name),
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Memories • YouTube • Local AI",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun AppContent() {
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
        var showSplash by remember { mutableStateOf(true) }
        LaunchedEffect(Unit) {
            delay(180L)
            showSplash = false
        }

        if (showSplash) {
            SplashScreen(settings = appSettings)
            return@RecallTheme
        }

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

        var skippedWelcomeAfterManifesto by rememberSaveable(resolvedUid) {
            mutableStateOf(false)
        }

        if (!appSettings.hasSeenManifesto) {
            NeonManifestoScreen(
                displayName = resolvedName,
                avatarUri = resolvedAvatarUri,
                onPickPhoto = { uri ->
                    scope.launch { settingsRepo.updateGuestProfile(avatarUri = uri) }
                },
                onContinue = {
                    skippedWelcomeAfterManifesto = true
                    scope.launch { settingsRepo.setHasSeenManifesto(true) }
                }
            )
            return@RecallTheme
        }

        val credentialManager = remember(context) { CredentialManager.create(context) }
        var showLaunchWelcome by rememberSaveable(resolvedUid) {
            mutableStateOf(appSettings.showWelcomeOnLaunch && !skippedWelcomeAfterManifesto)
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
                            isGuestMode = inGuestMode
                        )
                    }
                }
            )

            val memoriesState by viewModel.memoriesState.collectAsStateWithLifecycle()
            val userProfile by viewModel.userProfile.collectAsStateWithLifecycle()
            val activeName = userProfile?.displayName?.ifBlank { resolvedName } ?: resolvedName
            val activeAvatar = userProfile?.avatarUri ?: resolvedAvatarUri
            val memoriesCount = (memoriesState as? UiState.Success)?.data?.size ?: 0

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
                    }
                )

                if (showLaunchWelcome && appSettings.showWelcomeOnLaunch) {
                    LaunchWelcomeOverlay(
                        displayName = activeName,
                        avatarUri = activeAvatar,
                        memoriesCount = memoriesCount,
                        onPickPhoto = { uri -> viewModel.updateProfileAvatar(uri) },
                        onContinue = { showLaunchWelcome = false }
                    )
                }
            }
        }
    }
}
