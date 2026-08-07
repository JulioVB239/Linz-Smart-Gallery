package com.linz.smartgallery

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.linz.smartgallery.ui.LinzSmartGalleryApp
import com.linz.smartgallery.ui.theme.LinzSmartGalleryTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LinzSmartGalleryTheme {
                LinzSmartGalleryApp()
            }
        }
    }
}

