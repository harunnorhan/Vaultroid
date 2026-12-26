package io.github.harunnorhan.vaultroid

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import io.github.harunnorhan.vaultroid.feature.auth.SignInViewModel
import io.github.harunnorhan.vaultroid.startup.StartupViewModel

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val signInViewModel: SignInViewModel by viewModels()
    private val startupViewModel: StartupViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        var firstContentReady = false
        splashScreen.setKeepOnScreenCondition { !firstContentReady }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(getColor(R.color.vaultroid_window_background)),
        )
        setContent {
            val startupState by startupViewModel.state.collectAsStateWithLifecycle()
            VaultroidApp(
                auth = signInViewModel,
                startupState = startupState,
                onCompleteOnboarding = startupViewModel::completeOnboarding,
                onRetryStartup = startupViewModel::retryStartup,
                onFirstContentReady = { firstContentReady = true },
            )
        }
    }
}
