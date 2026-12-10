package com.example.sistematicket.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Usuario conectado y su token. Se guarda en el teléfono (SharedPreferences) para que la sesión siga
 * abierta aunque se cierre la app: así el usuario puede trabajar sin internet y los tickets pendientes
 * se pueden enviar después.
 */
object Sesion {

    private const val ARCHIVO = "sesion"
    private const val TOKEN = "token"
    private const val USUARIO_ID = "usuario_id"
    private const val USUARIO_NOMBRE = "usuario_nombre"
    private const val USUARIO_CORREO = "usuario_correo"

    private val _usuarioActual = MutableStateFlow<Usuario?>(null)
    val usuarioActual: StateFlow<Usuario?> = _usuarioActual.asStateFlow()

    val usuario: Usuario? get() = _usuarioActual.value

    @Volatile
    var token: String? = null
        private set

    @Volatile
    private var preferencias: SharedPreferences? = null

    /** Recupera la sesión guardada en el teléfono. Se llama al abrir la app y antes de enviar pendientes. */
    @Synchronized
    fun iniciar(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(ARCHIVO, Context.MODE_PRIVATE)
        preferencias = prefs

        val tokenGuardado = prefs.getString(TOKEN, null)
        val id = prefs.getLong(USUARIO_ID, 0)
        val nombre = prefs.getString(USUARIO_NOMBRE, null)
        val correo = prefs.getString(USUARIO_CORREO, null)
        val completa = tokenGuardado != null && id > 0 && nombre != null && correo != null

        token = if (completa) tokenGuardado else null
        _usuarioActual.value = if (completa) Usuario(id, nombre!!, correo!!) else null
    }

    @Synchronized
    fun abrir(token: String, usuario: Usuario) {
        this.token = token
        _usuarioActual.value = usuario
        preferencias?.edit()
            ?.putString(TOKEN, token)
            ?.putLong(USUARIO_ID, usuario.id)
            ?.putString(USUARIO_NOMBRE, usuario.nombre)
            ?.putString(USUARIO_CORREO, usuario.correo)
            ?.apply()
    }

    @Synchronized
    fun cerrar() {
        token = null
        _usuarioActual.value = null
        preferencias?.edit()?.clear()?.apply()
    }
}
