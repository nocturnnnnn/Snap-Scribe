package com.genius.snapscribe

import android.graphics.Color
import android.os.Bundle
import androidx.compose.foundation.layout.fillMaxSize
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.res.stringResource
import androidx.compose.runtime.remember
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.genius.snapscribe.di.AppContainer
import com.genius.snapscribe.domain.model.ThemeMode
import com.genius.snapscribe.ui.SnapScribeApp
import com.genius.snapscribe.ui.theme.SnapScribeTheme
import com.genius.snapscribe.util.hasMediaPermission
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

class MainActivity : AppCompatActivity() {
    private val vault by lazy { getSharedPreferences("device_gate", MODE_PRIVATE) }
    var lockEnabled by mutableStateOf(false)
        private set
    private var open by mutableStateOf(false)
    private var incoming by mutableStateOf(emptyList<android.net.Uri>())

    @Suppress("DEPRECATION")
    private fun receive(intent: android.content.Intent) {
        if (intent.type?.startsWith("image/") != true) return
        val items = when (intent.action) {
            android.content.Intent.ACTION_SEND -> listOfNotNull(intent.getParcelableExtra<android.net.Uri>(android.content.Intent.EXTRA_STREAM))
            android.content.Intent.ACTION_SEND_MULTIPLE -> intent.getParcelableArrayListExtra<android.net.Uri>(android.content.Intent.EXTRA_STREAM).orEmpty()
            else -> return
        }
        incoming = items.filter { it.scheme == "content" && it.authority != "$packageName.fileprovider" }
        intent.removeExtra(android.content.Intent.EXTRA_STREAM)
    }

    private var changing = false
    private var authenticating = false
    private var signal: android.os.CancellationSignal? = null

    private val credential = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) {
        authenticated(it.resultCode == RESULT_OK)
    }

    private fun authenticated(success: Boolean) {
        authenticating = false
        if (success) {
            if (changing) {
                lockEnabled = !lockEnabled
                vault.edit().putBoolean("enabled", lockEnabled).apply()
            }
            open = true
        }
        changing = false
    }

    fun changeLock() = authenticate(true)

    @Suppress("DEPRECATION")
    private fun authenticate(toggle: Boolean) {
        if (authenticating) return
        val manager = getSystemService(android.app.KeyguardManager::class.java)
        if (!manager.isDeviceSecure) {
            android.widget.Toast.makeText(this, R.string.no_lock, android.widget.Toast.LENGTH_LONG).show()
            return
        }
        changing = toggle
        authenticating = true
        val title = getString(R.string.unlock)
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            val cancel = android.os.CancellationSignal()
            signal = cancel
            android.hardware.biometrics.BiometricPrompt.Builder(this)
                .setTitle(title)
                .setAllowedAuthenticators(android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL)
                .build().authenticate(cancel, mainExecutor, object : android.hardware.biometrics.BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: android.hardware.biometrics.BiometricPrompt.AuthenticationResult) {
                        authenticated(true)
                    }
                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                        authenticated(false)
                    }
                })
        } else {
            val intent = manager.createConfirmDeviceCredentialIntent(title, null)
            if (intent != null) credential.launch(intent) else authenticated(false)
        }
    }

    override fun onStop() {
        if (lockEnabled) open = false
        super.onStop()
    }

    override fun onDestroy() {
        signal?.cancel()
        super.onDestroy()
    }


    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        receive(intent)
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)

        enableEdgeToEdge()
        setContent {
            var services by remember { mutableStateOf<AppContainer?>(null) }
            LaunchedEffect(Unit) {
                val (enabled, app) = withContext(Dispatchers.IO) {
                    vault.getBoolean("enabled", false) to (application as SnapScribeApplication).container
                }
                // Read the device gate before composing any archive content.
                lockEnabled = enabled
                services = app
                app.settingsRepository.clearRecentSearches()
            }
            val container = services
            val settings = container?.settingsRepository?.settings?.collectAsStateWithLifecycle(initialValue = null)?.value
            if (container == null || settings == null) {
                androidx.compose.foundation.layout.Box(
                    androidx.compose.ui.Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center
                ) { androidx.compose.material3.CircularProgressIndicator() }
                return@setContent
            }
            val initialOnboardingDone = remember { settings.onboardingDone }
            val owner = LocalLifecycleOwner.current
            val canScan = settings.onboardingDone && (!lockEnabled || open)
            LaunchedEffect(owner, canScan) {
                if (canScan) owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                    delay(1500)
                    withContext(Dispatchers.IO) {
                        if (hasMediaPermission(this@MainActivity)) {
                            container.galleryIndexScheduler?.schedulePeriodicScan()
                            container.galleryIndexScheduler?.triggerImmediateScan()
                        }
                    }
                }
            }
            val systemDark = isSystemInDarkTheme()
            val useDark = when (settings.themeMode) {
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
                ThemeMode.SYSTEM -> systemDark
            }

            DisposableEffect(useDark) {
                enableEdgeToEdge(
                    statusBarStyle = if (useDark) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (useDark) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                )
                onDispose {}
            }

            SnapScribeTheme(
                themeMode = settings.themeMode,
                highContrast = settings.highContrast,
                textScale = settings.textScale,
            ) {
                // Keep activity-result launchers registered when a picker covers the app.
                var mounted by remember { mutableStateOf(false) }
                if (open || !lockEnabled) mounted = true
                if (mounted) SnapScribeApp(
                    container = container,
                    initialOnboardingDone = initialOnboardingDone,
                    currentOnboardingDone = settings.onboardingDone,
                )
                if (lockEnabled && !open) {
                    androidx.compose.ui.window.Dialog(
                        onDismissRequest = {},
                        properties = androidx.compose.ui.window.DialogProperties(
                            dismissOnBackPress = false, dismissOnClickOutside = false, usePlatformDefaultWidth = false,
                            securePolicy = androidx.compose.ui.window.SecureFlagPolicy.SecureOn,
                        ),
                    ) {
                        androidx.compose.material3.Surface(androidx.compose.ui.Modifier.fillMaxSize()) {
                            androidx.compose.foundation.layout.Box(contentAlignment = androidx.compose.ui.Alignment.Center) {
                                androidx.compose.material3.Button(onClick = { authenticate(false) }) {
                                    androidx.compose.material3.Text(stringResource(R.string.unlock))
                                }
                            }
                        }
                    }
                } else if (incoming.isNotEmpty()) {
                    com.genius.snapscribe.ui.screens.camera.ImportDialog(incoming) { incoming = emptyList() }
                }
            }
        }
    }
}
