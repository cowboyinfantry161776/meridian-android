package me.grok.meridian

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import me.grok.meridian.ui.MeridianRoot
import me.grok.meridian.ui.MeridianViewModel
import me.grok.meridian.ui.theme.MeridianTheme

class MainActivity : ComponentActivity() {
    private val viewModel: MeridianViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MeridianTheme {
                MeridianRoot(viewModel)
            }
        }
    }
}
