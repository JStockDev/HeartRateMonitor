package dev.jstock.hrm.ui

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable

import androidx.navigation.compose.rememberNavController
import dev.jstock.hrm.bluetooth_view_models.BluetoothManagerVM
import dev.jstock.hrm.ui.settings.Devices
import kotlinx.serialization.Serializable


@Serializable
sealed class Routes {
    @Serializable
    data object Home : Routes()

    @Serializable
    data object Record : Routes()

    @Serializable
    data object View : Routes()

    @Serializable
    data object Settings : Routes()

    @Serializable
    data object Devices : Routes()


}

@Composable
fun NavigationHost() {
    val navController = rememberNavController()
    val scannerVMOwner = LocalViewModelStoreOwner.current!!

    NavHost(
        navController = navController, startDestination = Routes.Home,
        enterTransition = {
            EnterTransition.None
        },
        exitTransition = {
            ExitTransition.None
        },
        popEnterTransition = {
            EnterTransition.None
        },
        popExitTransition = {
            ExitTransition.None
        }) {
        composable<Routes.Home> {
            Home(
                navigateToSettings = { navController.navigate(Routes.Settings) },
                navigateToRecord = { navController.navigate(Routes.Record) }
            )
        }
        composable<Routes.Settings> {
            Settings(
                managerVM = viewModel<BluetoothManagerVM>(factory = BluetoothManagerVM.Factory, viewModelStoreOwner = scannerVMOwner),
                navigateTo = { navController.navigate(Routes.Devices) },
                navigateBack = { navController.popBackStack() }
            )
        }
        composable<Routes.Devices> {
            Devices(
                managerVM = viewModel<BluetoothManagerVM>(factory = BluetoothManagerVM.Factory, viewModelStoreOwner = scannerVMOwner),
                navigateBack = { navController.popBackStack() })
        }
        composable<Routes.Record> {
            Record(
                managerVM = viewModel<BluetoothManagerVM>(factory = BluetoothManagerVM.Factory, viewModelStoreOwner = scannerVMOwner),
                navigateBack = { navController.popBackStack() })
        }
    }
}