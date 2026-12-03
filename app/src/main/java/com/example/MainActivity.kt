package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.GoogleAuthHelper
import com.example.data.StockoraRepository
import com.example.localization.LocalStockoraStrings
import com.example.localization.stringsForLanguage
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.MainShellScreen
import com.example.ui.theme.StockoraNavy
import com.example.ui.theme.StockoraSapphire
import com.example.ui.theme.StockoraSkyAccent
import com.example.ui.theme.StockoraTheme
import com.example.viewmodel.StockoraViewModel
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            StockoraRootApp()
        }
    }
}

@Composable
private fun StockoraRootApp() {
    val rootContext = LocalContext.current
    val firebaseReady = remember(rootContext) {
        if (FirebaseApp.getApps(rootContext).isEmpty()) {
            runCatching { FirebaseApp.initializeApp(rootContext) }
        }
        FirebaseApp.getApps(rootContext).isNotEmpty()
    }

    var currentUser by remember(firebaseReady) {
        mutableStateOf<FirebaseUser?>(
            if (firebaseReady) runCatching { Firebase.auth.currentUser }.getOrNull() else null
        )
    }
    var preAuthLanguage by remember { mutableStateOf("en") }

    DisposableEffect(firebaseReady) {
        if (!firebaseReady) {
            onDispose {}
        } else {
            val auth = runCatching { Firebase.auth }.getOrNull()
            if (auth == null) {
                onDispose {}
            } else {
                val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
                    currentUser = firebaseAuth.currentUser
                }
                auth.addAuthStateListener(listener)
                onDispose { auth.removeAuthStateListener(listener) }
            }
        }
    }

    var showSplash by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        delay(650L)
        showSplash = false
    }

    Crossfade(
        targetState = showSplash,
        animationSpec = tween(durationMillis = 280),
        label = "stockora_launch_crossfade",
        modifier = Modifier.fillMaxSize()
    ) { splashVisible ->
        if (splashVisible) {
            StockoraBrandSplashOverlay()
        } else {
            val user = currentUser
            if (!firebaseReady || user == null) {
                val preStrings = remember(preAuthLanguage) { stringsForLanguage(preAuthLanguage) }
                CompositionLocalProvider(
                    LocalStockoraStrings provides preStrings,
                    LocalLayoutDirection provides preStrings.layoutDirection
                ) {
                    StockoraTheme(darkTheme = isSystemInDarkTheme()) {
                        AuthScreen(
                            selectedLanguageCode = preAuthLanguage,
                            onLanguageSelected = { preAuthLanguage = it },
                            onAuthSuccess = {
                                if (firebaseReady) {
                                    currentUser = runCatching { Firebase.auth.currentUser }.getOrNull()
                                }
                            },
                            initialErrorMessage = if (!firebaseReady) {
                                "Firebase is not configured in this APK build. Add GOOGLE_SERVICES_JSON_BASE64 in GitHub Actions secrets (or download the APK directly from AI Studio) to enable Google Sign-In and cloud sync."
                            } else {
                                null
                            }
                        )
                    }
                }
            } else {
                val uid = user.uid
                val context = LocalContext.current
                val scope = rememberCoroutineScope()
                val credentialManager = remember(context) { CredentialManager.create(context) }

                // Key both composition and ViewModel strictly by authenticated UID
                key(uid) {
                    val viewModel: StockoraViewModel = viewModel(
                        key = uid,
                        factory = viewModelFactory {
                            initializer {
                                val app = checkNotNull(this[APPLICATION_KEY]) {
                                    "APPLICATION_KEY missing from CreationExtras"
                                }
                                val databaseId = app.getString(R.string.firestore_database_id)
                                val db = FirebaseFirestore.getInstance(databaseId)
                                StockoraViewModel(
                                    repository = StockoraRepository(db),
                                    currentUserId = uid,
                                    currentUserEmail = user.email,
                                    currentUserName = user.displayName ?: user.email?.substringBefore("@") ?: "Owner"
                                )
                            }
                        }
                    )

                    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                    val activeCompany = uiState.activeCompany
                    val activeLanguage = uiState.userProfile?.languageCode
                        ?: activeCompany?.languageDefault
                        ?: preAuthLanguage
                    val localizedStrings = remember(activeLanguage) { stringsForLanguage(activeLanguage) }

                    val systemDark = isSystemInDarkTheme()
                    val useDarkTheme = when (uiState.userProfile?.themeMode) {
                        "DARK" -> true
                        "LIGHT" -> false
                        else -> activeCompany?.darkThemeDefault ?: systemDark
                    }

                    CompositionLocalProvider(
                        LocalStockoraStrings provides localizedStrings,
                        LocalLayoutDirection provides localizedStrings.layoutDirection
                    ) {
                        StockoraTheme(
                            darkTheme = useDarkTheme,
                            brandPrimaryHex = activeCompany?.primaryColorHex,
                            brandSecondaryHex = activeCompany?.secondaryColorHex,
                            brandAccentHex = activeCompany?.accentColorHex
                        ) {
                            MainShellScreen(
                                state = uiState,
                                viewModel = viewModel,
                                onSignOut = {
                                    GoogleAuthHelper.signOut(
                                        credentialManager = credentialManager,
                                        scope = scope
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StockoraBrandSplashOverlay() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    colors = listOf(StockoraNavy, StockoraSapphire, StockoraSkyAccent)
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.padding(32.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = Color.White.copy(alpha = 0.14f),
                modifier = Modifier.size(104.dp)
            ) {
                AsyncImage(
                    model = R.drawable.stockora_icon_fg_1796281231493,
                    contentDescription = "STOCKORA brand emblem",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(28.dp))
                )
            }
            Text(
                text = "STOCKORA",
                style = MaterialTheme.typography.headlineLarge.copy(
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 4.sp
                ),
                color = Color.White
            )
            Text(
                text = "Smart Business Management Platform",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.85f)
            )
            Spacer(Modifier.height(12.dp))
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color.White.copy(alpha = 0.14f)
            ) {
                Text(
                    text = "MULTI-COMPANY SAAS · CLOUD SYNC",
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.4.sp),
                    color = Color.White.copy(alpha = 0.90f),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
        }
    }
}
