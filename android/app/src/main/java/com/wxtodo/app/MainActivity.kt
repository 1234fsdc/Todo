package com.wxtodo.app

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.viewmodel.compose.viewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: AppViewModel = viewModel()
            AiTodoTheme(dark = vm.darkMode) {
                // enableEdgeToEdge() 的图标对比度只看系统夜间标志，这里跟随 App 自己的深色开关
                SideEffect {
                    window.statusBarColor = if (vm.darkMode) 0xFF201C15.toInt() else 0xFFF2EDE2.toInt()
                    window.navigationBarColor = if (vm.darkMode) 0xFF2B261E.toInt() else 0xFFF4EFE5.toInt()
                    val c = WindowCompat.getInsetsController(window, window.decorView)
                    c.isAppearanceLightStatusBars = !vm.darkMode
                    c.isAppearanceLightNavigationBars = !vm.darkMode
                }
                AppRoot(vm)
            }
        }
    }
}

private data class Tab(val label: String, val glyph: String)

private val TABS = listOf(
    Tab("AI代写", "✎"),
    Tab("待办", "☰"),
)

@Composable
private fun AppRoot(vm: AppViewModel) {
    var index by rememberSaveable { mutableIntStateOf(0) }
    val context = LocalContext.current

    // 一次性提示
    LaunchedEffect(vm.message) {
        vm.message?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            vm.clearMessage()
        }
    }

    // 进入 AI 页时补一次分析（与原 onShow 行为一致）
    LaunchedEffect(index) {
        if (index == 0) vm.loadAnalysis()
    }

    val colors = MaterialTheme.colorScheme
    Scaffold(
        containerColor = colors.background,
        bottomBar = {
            NavigationBar(containerColor = colors.surfaceVariant, tonalElevation = 0.dp) {
                TABS.forEachIndexed { i, tab ->
                    NavigationBarItem(
                        selected = index == i,
                        onClick = { index = i },
                        icon = { Text(tab.glyph, fontSize = 16.sp) },
                        label = { Text(tab.label, fontSize = 11.sp) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = colors.primary,
                            selectedTextColor = colors.primary,
                            unselectedIconColor = colors.onSurfaceVariant,
                            unselectedTextColor = colors.onSurfaceVariant,
                            indicatorColor = colors.primaryContainer,
                        ),
                    )
                }
            }
        }
    ) { padding ->
        Surface(
            modifier = Modifier.fillMaxSize().padding(padding),
            color = colors.background
        ) {
            Box(Modifier.fillMaxSize()) {
                when (index) {
                    0 -> AiWriteScreen(vm) { index = 1 }
                    else -> TodosScreen(vm)
                }
            }
        }
    }
}

