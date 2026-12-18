package net.meekorah.skat

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import net.meekorah.skat.ui.SetupScreen
import net.meekorah.skat.ui.TableScreen
import net.meekorah.skat.viewmodel.Screen
import net.meekorah.skat.viewmodel.SkatViewModel

@Composable
fun SkatApp(viewModel: SkatViewModel = viewModel()) {
    SkatTheme {
        AnimatedContent(
            targetState = viewModel.screen,
            transitionSpec = {
                if (targetState == Screen.TABLE) {
                    (slideInHorizontally { it } + fadeIn()) togetherWith
                        (slideOutHorizontally { -it } + fadeOut())
                } else {
                    (slideInHorizontally { -it } + fadeIn()) togetherWith
                        (slideOutHorizontally { it } + fadeOut())
                }
            },
            label = "ScreenTransition"
        ) { screen ->
            when (screen) {
                Screen.SETUP -> SetupScreen(viewModel)
                Screen.TABLE -> TableScreen(viewModel)
            }
        }
    }
}
