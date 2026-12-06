package io.github.saif64.bubble

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.saif64.bubble.design.BubbleTheme
import io.github.saif64.bubble.welcome.WelcomeScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            BubbleTheme {
                // shortcut: the button does nothing until slice 1 adds the SMS role request.
                WelcomeScreen(onSetDefault = {})
            }
        }
    }
}
