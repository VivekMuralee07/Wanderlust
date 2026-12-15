package com.wanderlust.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.wanderlust.app.reminders.ReminderScheduler
import com.wanderlust.app.ui.LockScreen
import com.wanderlust.app.ui.WanderlustNavHost
import com.wanderlust.app.ui.theme.ImmersiveDark
import com.wanderlust.app.ui.theme.ThemeMode
import com.wanderlust.app.ui.theme.WanderlustTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import kotlinx.coroutines.launch

/** Files shared into the app from another app (e.g. photos from Google Photos, a ticket PDF from email). */
data class SharedPayload(val uris: List<Uri>, val mimeType: String) {
    val isImages get() = mimeType.startsWith("image/")
}

class MainActivity : FragmentActivity() {

    private val shared = mutableStateOf<SharedPayload?>(null)
    private val openRoute = mutableStateOf<String?>(null)
    private val locked = mutableStateOf(false)
    private var stoppedAt = 0L

    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as WanderlustApp).container
        locked.value = container.settings.state.value.appLockEnabled && canLock(this)
        handleIntent(intent)
        // quietly look for a newer release (at most every 12 h; never in debug builds)
        container.appScope.launch { container.updater.checkInBackground() }
        askForNotificationsOnce()
        setContent {
            val settings by container.settings.state.collectAsState()
            val mode = runCatching { ThemeMode.valueOf(settings.themeMode) }.getOrDefault(ThemeMode.DARK)
            WanderlustTheme(mode, settings.dynamicColor) {
                CompositionLocalProvider(LocalApp provides container) {
                    if (!settings.onboarded) {
                        com.wanderlust.app.ui.onboarding.OnboardingScreen()
                    } else {
                        WanderlustNavHost(
                            shared = shared.value, onSharedConsumed = { shared.value = null },
                            openRoute = openRoute.value, onRouteOpened = { openRoute.value = null },
                        )
                    }
                    if (locked.value) ImmersiveDark { LockScreen(onUnlock = ::authenticate) }
                }
            }
        }
        if (locked.value) authenticate()
    }

    override fun onStop() {
        super.onStop()
        stoppedAt = SystemClock.elapsedRealtime()
    }

    override fun onStart() {
        super.onStart()
        val settings = (application as WanderlustApp).container.settings.state.value
        // re-lock after a minute in the background
        if (settings.appLockEnabled && stoppedAt > 0 && SystemClock.elapsedRealtime() - stoppedAt > 60_000 && canLock(this)) {
            locked.value = true
            authenticate()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun authenticate() {
        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { locked.value = false }
        })
        prompt.authenticate(promptInfo())
    }

    private fun askForNotificationsOnce() {
        if (Build.VERSION.SDK_INT < 33) return
        val prefs = getSharedPreferences("wanderlust_reminders", MODE_PRIVATE)
        if (prefs.getBoolean("asked_notifications", false)) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return
        prefs.edit().putBoolean("asked_notifications", true).apply()
        notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun handleIntent(intent: Intent?) {
        intent ?: return
        val tab = intent.getStringExtra(ReminderScheduler.EXTRA_TAB).orEmpty()
        val trip = intent.getLongExtra(ReminderScheduler.EXTRA_TRIP, 0L)
        when {
            tab == "VAULT" -> openRoute.value = com.wanderlust.app.ui.Routes.VAULT
            trip > 0 -> openRoute.value = com.wanderlust.app.ui.Routes.trip(trip, tab)
        }
        val type = intent.type ?: return
        val uris: List<Uri> = when (intent.action) {
            Intent.ACTION_SEND -> listOfNotNull(intent.parcelable(Intent.EXTRA_STREAM))
            Intent.ACTION_SEND_MULTIPLE -> intent.parcelableList(Intent.EXTRA_STREAM)
            else -> emptyList()
        }
        if (uris.isNotEmpty()) shared.value = SharedPayload(uris, type)
    }

    @Suppress("DEPRECATION")
    private fun Intent.parcelable(key: String): Uri? =
        if (Build.VERSION.SDK_INT >= 33) getParcelableExtra(key, Uri::class.java) else getParcelableExtra(key)

    @Suppress("DEPRECATION")
    private fun Intent.parcelableList(key: String): List<Uri> =
        (if (Build.VERSION.SDK_INT >= 33) getParcelableArrayListExtra(key, Uri::class.java) else getParcelableArrayListExtra(key)) ?: emptyList()

    companion object {
        private val AUTHENTICATORS = BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL

        /** Biometrics or a screen lock (PIN/pattern/password) must be set up to use app lock. */
        fun canLock(activity: FragmentActivity): Boolean =
            if (Build.VERSION.SDK_INT >= 30) BiometricManager.from(activity).canAuthenticate(AUTHENTICATORS) == BiometricManager.BIOMETRIC_SUCCESS
            else (activity.getSystemService(android.app.KeyguardManager::class.java)).isDeviceSecure

        @Suppress("DEPRECATION")
        fun promptInfo(): BiometricPrompt.PromptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock Wanderlust")
            .setSubtitle("Your tickets and travel documents are protected")
            .apply { if (Build.VERSION.SDK_INT >= 30) setAllowedAuthenticators(AUTHENTICATORS) else setDeviceCredentialAllowed(true) }
            .build()
    }
}
