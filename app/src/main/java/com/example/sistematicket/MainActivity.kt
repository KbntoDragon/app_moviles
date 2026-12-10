package com.example.sistematicket

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.sistematicket.data.Sesion
import com.example.sistematicket.ui.theme.SistemaTicketTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Recupera la sesión guardada: si el usuario ya había entrado, no tiene que volver a hacerlo (ni tener internet).
        Sesion.iniciar(applicationContext)
        setContent {
            SistemaTicketTheme {
                AppNavegacion()
            }
        }
    }
}
