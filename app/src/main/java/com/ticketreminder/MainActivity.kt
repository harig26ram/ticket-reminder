package com.ticketreminder

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ticketreminder.data.AppContainer
import com.ticketreminder.ui.nav.AppNavHost
import com.ticketreminder.ui.theme.AppTheme
import kotlinx.coroutines.launch

/**
 * MainActivity — sole Activity host.
 * Installs AppNavHost inside AppTheme with edge-to-edge enabled.
 * Observes routes from AppDao and passes them to the nav host.
 */
class MainActivity : ComponentActivity() {

    private val container: AppContainer by lazy { AppContainer(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AppTheme {
                // Observe routes from DAO and pass to nav host
                val routes by container.database.appDao().observeRoutes()
                    .collectAsStateWithLifecycle(initialValue = emptyList())

                AppNavHost(
                    onAddRoute = { /* TODO: navigate to route editor */ },
                    onEditRoute = { routeId -> /* TODO: navigate to route editor with routeId */ },
                    onNewTrip = { routeId -> /* TODO: navigate to new trip with routeId */ },
                    onDeleteRoute = { routeId ->
                        lifecycleScope.launch {
                            container.database.appDao().deleteRoute(routeId)
                        }
                    },
                    routesList = routes,
                )
            }
        }
    }
}