package com.ticketreminder

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ticketreminder.data.AppContainer
import com.ticketreminder.importing.TicketScanner
import com.ticketreminder.ui.nav.AppNavHost
import com.ticketreminder.ui.theme.AppTheme
import com.ticketreminder.ui.theme.ThemeMode
import com.ticketreminder.ui.theme.isDarkTheme

/**
 * MainActivity — sole Activity host.
 * Installs AppNavHost inside AppTheme with edge-to-edge enabled.
 * Observes routes from AppDao and passes them to the nav host.
 */
class MainActivity : ComponentActivity() {

    private val container: AppContainer by lazy { AppContainer(this) }
    private val shares by viewModels<BookingShareModel>()
    private val scanner by lazy { TicketScanner(applicationContext) }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        takeBookingShare(intent)?.let { shares.open(it, scanner::read) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val incoming = takeBookingShare(intent)
        if (savedInstanceState == null && incoming != null) shares.open(incoming, scanner::read)
        com.ticketreminder.scheduling.Notifications.createChannels(this)
        enableEdgeToEdge()
        setContent {
            val themeModeName by container.themeMode.collectAsStateWithLifecycle()
            val themeMode = runCatching { ThemeMode.valueOf(themeModeName) }.getOrDefault(ThemeMode.SYSTEM)
            val darkTheme = themeMode.isDarkTheme()
            LaunchedEffect(darkTheme) {
                setTheme(if (darkTheme) R.style.Theme_TicketReminder_Dark else R.style.Theme_TicketReminder_Light)
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { darkTheme },
                    navigationBarStyle = SystemBarStyle.auto(0xE6FFFFFF.toInt(), 0x801B1B1B.toInt()) { darkTheme },
                )
            }
            AppTheme(themeMode = themeMode) {
                AppNavHost(container = container, shares = shares, scanner = scanner)
            }
        }
        // Non-blocking update check on launch
        container.updateCoordinator.checkOnLaunch()
    }
}
