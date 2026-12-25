package com.rayxe.rayai

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.rayxe.rayai.ui.RayApp
import com.rayxe.rayai.ui.theme.RayTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { RayTheme { RayApp() } }
    }
}
