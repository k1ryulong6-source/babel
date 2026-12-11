package com.babel.tower

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.babel.tower.ui.AppModel
import com.babel.tower.ui.BabelApp

class MainActivity : ComponentActivity() {
    private lateinit var model: AppModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        model = AppModel(this)
        setContent { BabelApp(model) }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isFinishing) { model.speaker.shutdown(); model.sfx.release() }
    }
}
