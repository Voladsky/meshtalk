package com.offlinechat.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.offlinechat.ui.chat.ChatScreen
import com.offlinechat.ui.peers.PeersScreen

/** Маршруты приложения: список собеседников и чат с конкретным собеседником. */
@Composable
fun AppNavHost(
    pendingChatUuid: String? = null,
    onChatOpened: () -> Unit = {},
) {
    val navController = rememberNavController()

    // Переход в чат по тапу на уведомление (приходит из MainActivity).
    LaunchedEffect(pendingChatUuid) {
        if (pendingChatUuid != null) {
            navController.navigate("chat/$pendingChatUuid") { launchSingleTop = true }
            onChatOpened()
        }
    }

    NavHost(navController = navController, startDestination = "peers") {
        composable("peers") {
            PeersScreen(onPeerClick = { uuid -> navController.navigate("chat/$uuid") })
        }
        composable(
            route = "chat/{chatUuid}",
            arguments = listOf(navArgument("chatUuid") { type = NavType.StringType })
        ) { backStackEntry ->
            val chatUuid = backStackEntry.arguments?.getString("chatUuid")
            if (chatUuid != null) {
                ChatScreen(chatUuid = chatUuid, onBack = { navController.popBackStack() })
            }
        }
    }
}
