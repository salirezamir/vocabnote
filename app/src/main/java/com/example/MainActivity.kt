package com.example

import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.firebase.configureAppCheck
import com.example.data.local.LocalToCloudMergeService
import com.example.data.local.VocabLocalRepository
import com.example.data.settings.AppSettings
import com.example.data.settings.SettingsRepository
import com.example.ui.auth.AuthScreen
import com.example.ui.screens.VocabNotebookScreen
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.PaperBackground
import com.example.ui.theme.VocabNotebookTheme
import com.example.ui.viewmodel.VocabNotebookViewModel
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private var lastAppliedDarkMode: Boolean? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent BEFORE UI, ViewModels, or Firebase calls
        configureAppCheck(this, intent)

        val settingsRepo = SettingsRepository(applicationContext)
        val hasCachedTheme = settingsRepo.hasCachedDarkMode()
        val systemIsDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val initialDarkMode = if (hasCachedTheme) {
            settingsRepo.readCachedDarkMode(defaultValue = false)
        } else {
            systemIsDark
        }
        val initialOfflineMode = settingsRepo.readCachedOfflineMode(defaultValue = false)

        // Apply matching edge-to-edge system bar styles & window background immediately so first frame never flashes.
        applyWindowTheme(initialDarkMode)

        setContent {
            VocabNotebookAppRoot(
                settingsRepo = settingsRepo,
                hasCachedTheme = hasCachedTheme,
                initialDarkMode = initialDarkMode,
                initialOfflineMode = initialOfflineMode,
                onDarkModeChanged = { darkMode -> applyWindowTheme(darkMode) }
            )
        }
    }

    private fun applyWindowTheme(darkMode: Boolean) {
        if (lastAppliedDarkMode == darkMode) return
        lastAppliedDarkMode = darkMode

        val barStyle = if (darkMode) {
            SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        } else {
            SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        }
        enableEdgeToEdge(
            statusBarStyle = barStyle,
            navigationBarStyle = barStyle
        )
        window.decorView.setBackgroundColor(
            if (darkMode) DarkBackground.toArgb() else PaperBackground.toArgb()
        )
    }
}

@Composable
private fun VocabNotebookAppRoot(
    settingsRepo: SettingsRepository,
    hasCachedTheme: Boolean,
    initialDarkMode: Boolean,
    initialOfflineMode: Boolean,
    onDarkModeChanged: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val initialSettings = remember(hasCachedTheme, initialDarkMode, initialOfflineMode) {
        if (hasCachedTheme) {
            AppSettings(darkMode = initialDarkMode, offlineModeEnabled = initialOfflineMode)
        } else {
            null
        }
    }
    val appSettings by settingsRepo.settingsFlow.collectAsStateWithLifecycle(initialValue = initialSettings)

    // First-ever launch before SharedPreferences cache exists: wait one brief frame for DataStore
    // on the matching window background so light/dark never strobes.
    val resolvedSettings = appSettings
    if (resolvedSettings == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(if (initialDarkMode) DarkBackground else PaperBackground)
        )
        return
    }

    LaunchedEffect(resolvedSettings.darkMode) {
        onDarkModeChanged(resolvedSettings.darkMode)
    }

    val firebaseAuth = remember(context) {
        if (FirebaseApp.getApps(context).isNotEmpty()) {
            runCatching { Firebase.auth }.getOrNull()
        } else {
            null
        }
    }
    var currentUser by remember { mutableStateOf(firebaseAuth?.currentUser) }
    var readyCloudUid by remember { mutableStateOf<String?>(null) }
    var isMergingLocalToCloud by remember { mutableStateOf(false) }
    var pendingCloudBanner by remember { mutableStateOf<String?>(null) }

    DisposableEffect(firebaseAuth) {
        if (firebaseAuth == null) {
            onDispose { }
        } else {
            val listener = FirebaseAuth.AuthStateListener { auth ->
                val nextUser = auth.currentUser
                currentUser = nextUser
                if (nextUser == null) {
                    readyCloudUid = null
                }
            }
            firebaseAuth.addAuthStateListener(listener)
            onDispose {
                firebaseAuth.removeAuthStateListener(listener)
            }
        }
    }

    // Whenever a Google user signs in, check if local Room notebooks exist and merge them into
    // Firestore BEFORE mounting the cloud ViewModel (prevents racing with initial cloud seeding).
    val signedInUser = currentUser
    LaunchedEffect(signedInUser?.uid) {
        val uid = signedInUser?.uid ?: return@LaunchedEffect
        if (readyCloudUid == uid) return@LaunchedEffect

        val localRepo = VocabLocalRepository(context.applicationContext)
        val hasLocalData = runCatching {
            localRepo.getAllNotebooksOnce().isNotEmpty() || localRepo.getAllEntriesOnce().isNotEmpty()
        }.getOrDefault(false)

        if (hasLocalData) {
            isMergingLocalToCloud = true
            val mergeResult = LocalToCloudMergeService(context.applicationContext)
                .mergeLocalDataIntoSignedInCloud()
            mergeResult.onSuccess { summary ->
                summary.toUserMessage()?.let { pendingCloudBanner = it }
            }.onFailure { err ->
                pendingCloudBanner =
                    "Signed in, but could not merge offline notebooks yet (${err.localizedMessage ?: "network error"}). Your local copies remain safe on this device."
            }
            isMergingLocalToCloud = false
        }

        if (resolvedSettings.offlineModeEnabled) {
            settingsRepo.updateSettings { it.copy(offlineModeEnabled = false) }
        }
        readyCloudUid = uid
    }

    VocabNotebookTheme(darkTheme = resolvedSettings.darkMode) {
        when {
            signedInUser != null && readyCloudUid != signedInUser.uid -> {
                CloudMergeTransitionScreen(
                    isMerging = isMergingLocalToCloud
                )
            }
            signedInUser != null -> {
                val uid = signedInUser.uid
                key(uid) {
                    val vocabViewModel: VocabNotebookViewModel = viewModel(
                        key = uid,
                        factory = VocabNotebookViewModel.provideFactory(
                            context = context,
                            isOfflineMode = false
                        )
                    )
                    LaunchedEffect(pendingCloudBanner) {
                        val msg = pendingCloudBanner
                        if (!msg.isNullOrBlank()) {
                            vocabViewModel.postMessage(msg)
                            pendingCloudBanner = null
                        }
                    }
                    VocabNotebookScreen(
                        viewModel = vocabViewModel,
                        userEmail = signedInUser.email,
                        isOfflineMode = false,
                        onSignedIn = {
                            currentUser = firebaseAuth?.currentUser
                        },
                        onSignedOut = {
                            scope.launch {
                                settingsRepo.updateSettings { it.copy(offlineModeEnabled = false) }
                            }
                            readyCloudUid = null
                            currentUser = null
                        }
                    )
                }
            }
            resolvedSettings.offlineModeEnabled -> {
                val sessionKey = VocabLocalRepository.LOCAL_USER_ID
                key(sessionKey) {
                    val vocabViewModel: VocabNotebookViewModel = viewModel(
                        key = sessionKey,
                        factory = VocabNotebookViewModel.provideFactory(
                            context = context,
                            isOfflineMode = true
                        )
                    )
                    VocabNotebookScreen(
                        viewModel = vocabViewModel,
                        userEmail = null,
                        isOfflineMode = true,
                        onSignedIn = {
                            currentUser = firebaseAuth?.currentUser
                        },
                        onSignedOut = {
                            scope.launch {
                                settingsRepo.updateSettings { it.copy(offlineModeEnabled = false) }
                            }
                        }
                    )
                }
            }
            else -> {
                AuthScreen(
                    onAuthSuccess = {
                        currentUser = firebaseAuth?.currentUser
                    },
                    onContinueOffline = {
                        scope.launch {
                            settingsRepo.updateSettings { it.copy(offlineModeEnabled = true) }
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun CloudMergeTransitionScreen(isMerging: Boolean) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            tonalElevation = 2.dp,
            modifier = Modifier.widthIn(max = 360.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(32.dp),
                    strokeWidth = 2.8.dp,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (isMerging) {
                        stringResource(R.string.cloud_merge_title)
                    } else {
                        stringResource(R.string.cloud_loading_title)
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = if (isMerging) {
                        stringResource(R.string.cloud_merge_subtitle)
                    } else {
                        stringResource(R.string.cloud_loading_subtitle)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
