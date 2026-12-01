package com.example.sistematicket.data

object Sesion {
    var usuario: Usuario? = null
    var token: String? = null

    fun cerrar() {
        usuario = null
        token = null
    }
}
