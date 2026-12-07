package ir.gpos.waiter

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import ir.gpos.waiter.ui.GposApp
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    companion object { const val EXTRA_ORDER = "orderId" }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Notifier.ensureChannels(this)
        if (savedInstanceState == null) handle(intent)
        setContent { GposApp(vm) }
        // به‌روزرسانی زنده‌ی میزها و سفارش‌ها تا وقتی اپ روی صفحه است
        lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.STARTED) { vm.pollLoop() } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handle(intent)
    }

    /** لمس اعلان «آماده تحویل» ← مستقیم جزئیات همان سفارش (حتی روی صفحه‌ی قفل). */
    private fun handle(i: Intent?) {
        val id = i?.getIntExtra(EXTRA_ORDER, 0) ?: 0
        if (id > 0 && vm.session != null) {
            if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) }
            vm.openDetail(id)
        }
    }

    override fun onStart() { super.onStart(); AppState.foreground = true; Notifier.cancelReady(this) }
    override fun onStop() { AppState.foreground = false; super.onStop() }
    override fun onResume() { super.onResume(); vm.permTick++ }
}
