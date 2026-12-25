package com.example.workouts.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.workouts.WorkoutsApp
import com.example.workouts.ui.body.BodyScreen
import com.example.workouts.ui.days.DaysScreen
import com.example.workouts.ui.more.MoreScreen
import com.example.workouts.ui.training.TrainingScreen
import com.example.workouts.ui.progress.ProgressScreen
import com.example.workouts.ui.session.SessionScreen
import com.example.workouts.ui.today.TodayScreen
import kotlinx.serialization.Serializable

@Serializable data class TodayRoute(val groupId: Long = 0L, val date: Long = 0L)
@Serializable data class SessionRoute(val groupId: Long, val date: Long = 0L, val exerciseId: Long = 0L)
@Serializable data class DaysRoute(val date: Long = 0L)
@Serializable object InsightsRoute
@Serializable data class ProgressRoute(val exerciseId: Long, val days: Int = 0)
@Serializable object MoreRoute
@Serializable object BodyRoute

@Composable
fun app(): WorkoutsApp = LocalContext.current.applicationContext as WorkoutsApp

/** Ignores a second tap that lands while the first navigation is still animating. */
private fun <T : Any> NavHostController.navigateOnce(route: T) {
    if (currentBackStackEntry?.lifecycle?.currentState == Lifecycle.State.RESUMED) {
        navigate(route) { launchSingleTop = true }
    }
}

@Composable
fun AppNav(startOnBody: Boolean = false) {
    val nav = rememberNavController()
    LaunchedEffect(startOnBody) { if (startOnBody) nav.navigate(BodyRoute) { launchSingleTop = true } }
    NavHost(navController = nav, startDestination = TodayRoute()) {
        composable<TodayRoute> { entry ->
            val route = entry.toRoute<TodayRoute>()
            TodayScreen(
                groupId = route.groupId.takeIf { it != 0L },
                date = route.date.takeIf { it != 0L },
                onBegin = { g, d, ex -> nav.navigateOnce(SessionRoute(g, d, ex)) },
                onDays = { d -> nav.navigateOnce(DaysRoute(d)) },
                onInsights = { nav.navigateOnce(InsightsRoute) },
                onBody = { nav.navigateOnce(BodyRoute) },
                onMore = { nav.navigateOnce(MoreRoute) },
            )
        }
        composable<SessionRoute> { entry ->
            val route = entry.toRoute<SessionRoute>()
            SessionScreen(
                groupId = route.groupId,
                date = route.date.takeIf { it != 0L },
                exerciseId = route.exerciseId.takeIf { it != 0L },
                onBack = { nav.popBackStack() },
                // Home, not the per-muscle Today a grid tile pushed: home shows every session of
                // the day, and a pushed Today(group) left on top would greet tomorrow with that group.
                onDone = { nav.popBackStack(TodayRoute(), inclusive = false) },
                onHistory = { nav.navigateOnce(ProgressRoute(it)) },
            )
        }
        composable<DaysRoute> { entry ->
            val route = entry.toRoute<DaysRoute>()
            DaysScreen(
                date = route.date.takeIf { it != 0L },
                onBack = { nav.popBackStack() },
                onOpenDay = { g -> if (route.date != 0L) nav.navigateOnce(SessionRoute(g, route.date)) else nav.navigateOnce(TodayRoute(g)) },
                onMore = { nav.navigateOnce(MoreRoute) },
            )
        }
        composable<InsightsRoute> {
            TrainingScreen(onBack = { nav.popBackStack() }, onOpenExercise = { id, days -> nav.navigateOnce(ProgressRoute(id, days)) })
        }
        composable<ProgressRoute> { entry ->
            val route = entry.toRoute<ProgressRoute>()
            ProgressScreen(exerciseId = route.exerciseId, days = route.days, onBack = { nav.popBackStack() })
        }
        composable<MoreRoute> {
            MoreScreen(onBack = { nav.popBackStack() })
        }
        composable<BodyRoute> {
            BodyScreen(onBack = { nav.popBackStack() })
        }
    }
}
