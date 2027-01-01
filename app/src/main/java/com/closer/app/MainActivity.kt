package com.closer.app

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.closer.app.backend.AuthState
import com.closer.app.data.AppThemeMode
import com.closer.app.ui.AppViewModel
import com.closer.app.ui.AuthScreen
import com.closer.app.ui.HomeScreen
import com.closer.app.ui.OnboardingScreen
import com.closer.app.ui.components.AmbientGlassBackground
import com.closer.app.ui.theme.CloserTheme
import com.closer.app.ui.theme.CloserThemeDefaults

class MainActivity : ComponentActivity() {

    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            vm.handleDeepLink(intent?.dataString)
        }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        setContent {
            val themeMode by vm.themeMode.collectAsState()
            val systemDark = isSystemInDarkTheme()
            val useDark = when (themeMode) {
                AppThemeMode.SYSTEM -> systemDark
                AppThemeMode.BLUSH_LIGHT -> false
                AppThemeMode.AFTERGLOW_DARK -> true
            }
            DisposableEffect(useDark) {
                val barStyle = if (useDark) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
                onDispose {}
            }
            CloserTheme(darkTheme = useDark) {
                CloserRoot(vm)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        vm.handleDeepLink(intent.dataString)
    }
}

private enum class RootDest { LOADING, AUTH, ONBOARDING, HOME }

@Composable
private fun CloserRoot(vm: AppViewModel) {
    val authState by vm.authState.collectAsState()
    val onboarded by vm.onboarded.collectAsState()
    val destination = when (authState) {
        AuthState.Loading -> RootDest.LOADING
        AuthState.SignedOut -> RootDest.AUTH
        is AuthState.SignedIn, AuthState.GuestRelay -> if (onboarded) RootDest.HOME else RootDest.ONBOARDING
    }

    AnimatedContent(
        targetState = destination,
        transitionSpec = {
            val forward = targetState.ordinal >= initialState.ordinal
            if (forward) {
                (slideInHorizontally { it / 4 } + fadeIn())
                    .togetherWith(slideOutHorizontally { -it / 4 } + fadeOut())
            } else {
                (slideInHorizontally { -it / 4 } + fadeIn())
                    .togetherWith(slideOutHorizontally { it / 4 } + fadeOut())
            }
        },
        label = "root-transition",
    ) { dest ->
        when (dest) {
            RootDest.LOADING -> {
                val c = CloserThemeDefaults.colors
                AmbientGlassBackground {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = c.rose)
                    }
                }
            }
            RootDest.AUTH -> AuthScreen(vm)
            RootDest.ONBOARDING -> OnboardingScreen(vm)
            RootDest.HOME -> HomeScreen(vm)
        }
    }
}
