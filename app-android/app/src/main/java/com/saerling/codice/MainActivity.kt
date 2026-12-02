package com.saerling.codice

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.saerling.codice.ui.AppRaiz

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { AppRaiz() }
    }

    override fun onStop() {
        super.onStop()
        (application as CodiceApp).repo.guardarAhora()
    }
}
