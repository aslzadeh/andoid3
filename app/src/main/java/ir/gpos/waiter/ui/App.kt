@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package ir.gpos.waiter.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import ir.gpos.waiter.AppViewModel
import ir.gpos.waiter.Notifier
import ir.gpos.waiter.Screen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun GposApp(vm: AppViewModel) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    GposTheme(vm.theme) {
        val dark = when (vm.theme) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
        val view = LocalView.current
        SideEffect {
            view.keepScreenOn = vm.keepAwake
            (view.context as? android.app.Activity)?.window?.let { w ->
                val c = WindowCompat.getInsetsController(w, view)
                c.isAppearanceLightStatusBars = !dark; c.isAppearanceLightNavigationBars = !dark
            }
        }
        val top = vm.top
        BackHandler(enabled = vm.stack.size > 1 || (top is Screen.Home && vm.tab != 0)) {
            if (top is Screen.Home && vm.tab != 0) vm.tab = 0 else vm.back()
        }
        val snack = remember { SnackbarHostState() }
        val scope = rememberCoroutineScope()
        var lastError by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            vm.events.collect { ev ->
                scope.launch {
                    lastError = ev.error
                    snack.currentSnackbarData?.dismiss()
                    val r = snack.showSnackbar(ev.msg, actionLabel = if (ev.orderId != null) "باز کردن" else null, duration = SnackbarDuration.Short)
                    if (r == SnackbarResult.ActionPerformed && ev.orderId != null) vm.openDetail(ev.orderId)
                }
            }
        }
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            AnimatedContent(targetState = top, transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) }, label = "screen") { s ->
                when (s) {
                    Screen.Setup -> SetupScreen(vm)
                    Screen.Onboard -> OnboardScreen(vm)
                    Screen.Login -> LoginScreen(vm)
                    Screen.Home -> HomeScreen(vm)
                    Screen.Order -> OrderScreen(vm)
                    is Screen.Detail -> DetailScreen(vm, s.id)
                }
            }
            SnackbarHost(snack, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 76.dp, start = 12.dp, end = 12.dp)) { data ->
                Snackbar(
                    data, shape = MaterialTheme.shapes.medium,
                    containerColor = if (lastError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.inverseSurface,
                    contentColor = if (lastError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.inverseOnSurface,
                    actionColor = MaterialTheme.colorScheme.primary,
                )
            }
            SuccessOverlay(vm.successMsg) { vm.successMsg = null; }
        }
    }
}

@Composable
private fun SuccessOverlay(msg: String?, onDone: () -> Unit) {
    if (msg == null) return
    val ctx = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(msg) { Notifier.buzz(ctx, longArrayOf(0, 40, 60, 40)); delay(1200); onDone() }
    val sc by animateFloatAsState(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow), label = "ok")
    Box(Modifier.fillMaxSize().background(Color(0x99000000)), contentAlignment = Alignment.Center) {
        Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surface, tonalElevation = 6.dp) {
            Column(Modifier.padding(horizontal = 36.dp, vertical = 28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(Modifier.size(84.dp).scale(sc).clip(CircleShape).background(LocalStatus.current.success), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Check, null, Modifier.size(52.dp), tint = Color.White)
                }
                Text(msg, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}
