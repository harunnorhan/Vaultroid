package io.github.harunnorhan.vaultroid

import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.doOnPreDraw
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import dagger.hilt.android.AndroidEntryPoint
import io.github.harunnorhan.vaultroid.banking.HomeViewModelFactory
import io.github.harunnorhan.vaultroid.feature.auth.SessionState
import io.github.harunnorhan.vaultroid.feature.auth.SignInViewModel
import io.github.harunnorhan.vaultroid.feature.home.HomeRoute
import io.github.harunnorhan.vaultroid.startup.StartupViewModel
import javax.inject.Inject
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject internal lateinit var homeViewModelFactory: HomeViewModelFactory

    private val signInViewModel: SignInViewModel by viewModels()
    private val startupViewModel: StartupViewModel by viewModels()
    private lateinit var content: View
    private var started = false
    private var renderedGeneration: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        // A task preview can precede the app's first draw on return.
        if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(false)
        signInViewModel.checkExpiry()
        var firstContentReady = false
        splashScreen.setKeepOnScreenCondition { !firstContentReady }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(getColor(R.color.vaultroid_window_background)),
        )
        content = findViewById(android.R.id.content)
        setContent {
            val startupState by startupViewModel.state.collectAsStateWithLifecycle()
            VaultroidApp(
                auth = signInViewModel,
                homeContent = { entry, width, session, onInteraction ->
                    val home = remember(entry, session) { homeViewModelFactory.get(entry, session) }
                    HomeRoute(home, width, onInteraction)
                },
                startupState = startupState,
                onCompleteOnboarding = startupViewModel::completeOnboarding,
                onRetryStartup = startupViewModel::retryStartup,
                onFirstContentReady = { generation ->
                    renderedGeneration = generation
                    updateVisibility()
                    firstContentReady = true
                },
            )
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                signInViewModel.state.collect { updateVisibility() }
            }
        }
    }

    override fun onStart() {
        signInViewModel.foreground()
        started = true
        updateVisibility()
        super.onStart()
        // A nearly expired grant can cross its deadline between start and layout.
        // This callback never vetoes a draw or authorizes capture protection release.
        content.doOnPreDraw {
            signInViewModel.checkExpiry()
            updateVisibility()
        }
    }

    override fun onResume() {
        signInViewModel.foreground()
        updateVisibility()
        super.onResume()
    }

    override fun onStop() {
        started = false
        updateVisibility()
        if (!isChangingConfigurations) signInViewModel.background()
        super.onStop()
    }

    // Keep the opaque window background drawable while the old root is being replaced.
    // Composition and drawing never wait for a frame callback or a presentation fence.
    private fun updateVisibility() {
        val grant = signInViewModel.state.value.session as? SessionState.Authenticated
        val safe = started && renderedGeneration == grant?.session?.generation
        content.alpha = if (safe) 1f else 0f
        content.importantForAccessibility = if (safe) {
            View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
        } else {
            View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        }
    }

    private fun allowInteraction(): Boolean {
        if (!started || content.alpha == 0f) return false
        val generation = renderedGeneration ?: return true
        return signInViewModel.interact(generation)
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN && !allowInteraction()) return true
        return super.dispatchTouchEvent(event)
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_SCROLL && !allowInteraction()) return true
        return super.dispatchGenericMotionEvent(event)
    }
}
