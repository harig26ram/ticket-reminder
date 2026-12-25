package com.ticketreminder

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ticketreminder.data.AppContainer
import com.ticketreminder.ui.nav.AppNavHost
import com.ticketreminder.ui.theme.AppTheme
import com.ticketreminder.ui.theme.ThemeMode

/**
 * MainActivity — sole Activity host.
 * Installs AppNavHost inside AppTheme with edge-to-edge enabled.
 * Observes routes from AppDao and passes them to the nav host.
 */
class MainActivity : ComponentActivity() {

    private val container: AppContainer by lazy { AppContainer(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.ticketreminder.scheduling.Notifications.createChannels(this)
        enableEdgeToEdge()
        setContent {
            val themeModeName by container.themeMode.collectAsStateWithLifecycle()
            val themeMode = runCatching { ThemeMode.valueOf(themeModeName) }.getOrDefault(ThemeMode.SYSTEM)
            AppTheme(themeMode = themeMode) {
                AppNavHost(container = container)
            }
        }
        // Non-blocking update check on launch
        container.updateCoordinator.checkOnLaunch()
    }
}
