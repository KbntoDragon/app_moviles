package com.example.sistematicket.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.sistematicket.data.ApiException
import com.example.sistematicket.data.Servidor
import com.example.sistematicket.data.ServidorRemoto
import com.example.sistematicket.data.Sesion
import com.example.sistematicket.data.Usuario
import com.example.sistematicket.util.Validaciones
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class LoginUiState(
    val correo: String = "",
    val contrasena: String = "",
    val errorCorreo: String? = null,
    val errorContrasena: String? = null,
    val errorGeneral: String? = null,
    val cargando: Boolean = false
)

data class RegistroUiState(
    val nombre: String = "",
    val correo: String = "",
    val contrasena: String = "",
    val confirmacion: String = "",
    val errorNombre: String? = null,
    val errorCorreo: String? = null,
    val errorContrasena: String? = null,
    val errorConfirmacion: String? = null,
    val errorGeneral: String? = null,
    val cargando: Boolean = false
)

class AuthViewModel(
    private val servidor: Servidor = ServidorRemoto,
    private val io: CoroutineDispatcher = Dispatchers.IO
) : ViewModel() {

    private val _usuario = MutableStateFlow(Sesion.usuario)
    val usuario: StateFlow<Usuario?> = _usuario.asStateFlow()

    private val _login = MutableStateFlow(LoginUiState())
    val login: StateFlow<LoginUiState> = _login.asStateFlow()

    private val _registro = MutableStateFlow(RegistroUiState())
    val registro: StateFlow<RegistroUiState> = _registro.asStateFlow()

    fun onCorreoLogin(valor: String) =
        _login.update { it.copy(correo = valor, errorCorreo = null, errorGeneral = null) }

    fun onContrasenaLogin(valor: String) =
        _login.update { it.copy(contrasena = valor, errorContrasena = null, errorGeneral = null) }

    fun iniciarSesion(onExito: () -> Unit) {
        val estado = _login.value
        if (estado.cargando) return

        val errorCorreo = Validaciones.correo(estado.correo)
        val errorContrasena = Validaciones.contrasenaLogin(estado.contrasena)
        if (errorCorreo != null || errorContrasena != null) {
            _login.update { it.copy(errorCorreo = errorCorreo, errorContrasena = errorContrasena) }
            return
        }

        _login.update { it.copy(cargando = true, errorGeneral = null) }
        viewModelScope.launch {
            try {
                val resultado = withContext(io) {
                    servidor.iniciarSesion(estado.correo.trim().lowercase(), estado.contrasena)
                }
                Sesion.token = resultado.token
                Sesion.usuario = resultado.usuario
                _usuario.value = resultado.usuario
                _login.value = LoginUiState()
                onExito()
            } catch (e: ApiException) {
                _login.update { it.copy(cargando = false, errorGeneral = e.message) }
            }
        }
    }

    fun onNombre(valor: String) = _registro.update { it.copy(nombre = valor, errorNombre = null) }

    fun onCorreoRegistro(valor: String) =
        _registro.update { it.copy(correo = valor, errorCorreo = null, errorGeneral = null) }

    fun onContrasenaRegistro(valor: String) =
        _registro.update { it.copy(contrasena = valor, errorContrasena = null) }

    fun onConfirmacion(valor: String) =
        _registro.update { it.copy(confirmacion = valor, errorConfirmacion = null) }

    fun registrar(onExito: () -> Unit) {
        val estado = _registro.value
        if (estado.cargando) return

        val conErrores = estado.copy(
            errorNombre = Validaciones.nombre(estado.nombre),
            errorCorreo = Validaciones.correo(estado.correo),
            errorContrasena = Validaciones.contrasenaNueva(estado.contrasena),
            errorConfirmacion = Validaciones.confirmacion(estado.contrasena, estado.confirmacion)
        )
        val hayErrores = listOf(
            conErrores.errorNombre, conErrores.errorCorreo,
            conErrores.errorContrasena, conErrores.errorConfirmacion
        ).any { it != null }
        if (hayErrores) {
            _registro.value = conErrores
            return
        }

        val correo = estado.correo.trim().lowercase()
        _registro.update { it.copy(cargando = true, errorGeneral = null) }
        viewModelScope.launch {
            try {
                withContext(io) {
                    servidor.registrar(estado.nombre.trim(), correo, estado.contrasena)
                }
                _registro.value = RegistroUiState()
                _login.value = LoginUiState(correo = correo)
                onExito()
            } catch (e: ApiException) {
                _registro.update {
                    if (e.codigo == 409) {
                        it.copy(cargando = false, errorCorreo = e.message)
                    } else {
                        it.copy(cargando = false, errorGeneral = e.message)
                    }
                }
            }
        }
    }

    fun limpiarRegistro() {
        _registro.value = RegistroUiState()
    }

    fun cerrarSesion() {
        Sesion.cerrar()
        _usuario.value = null
        _login.value = LoginUiState()
    }
}
