package com.ticketreminder.ui.nav

import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.ComposeNavigator
import androidx.navigation.compose.composable
import androidx.navigation.createGraph
import androidx.navigation.navArgument
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LiveTrackingRouteTest {
    @Test
    fun preservesTrainNameInNavigationArguments() {
        val controller = NavHostController(ApplicationProvider.getApplicationContext())
        controller.navigatorProvider.addNavigator(ComposeNavigator())
        controller.graph = controller.createGraph(startDestination = "start") {
            composable("start") {}
            composable(
                route = LIVE_TRACKING_TRAIN_ROUTE,
                arguments = listOf("trainNumber", "journeyDate", "trainName").map { name ->
                    navArgument(name) { type = NavType.StringType }
                },
            ) {}
        }
        val trainName = "Express + Mail & Local #1 / %20"

        controller.navigate(liveTrackingTrainRoute("20602", "2027-03-21", trainName))

        val arguments = requireNotNull(controller.currentBackStackEntry?.arguments)
        assertEquals("20602", arguments.getString("trainNumber"))
        assertEquals("2027-03-21", arguments.getString("journeyDate"))
        assertEquals(trainName, arguments.getString("trainName"))

        controller.navigate(liveTrackingTrainRoute("20602", "2027-03-21"))

        assertEquals("Train 20602", controller.currentBackStackEntry?.arguments?.getString("trainName"))
    }
}
