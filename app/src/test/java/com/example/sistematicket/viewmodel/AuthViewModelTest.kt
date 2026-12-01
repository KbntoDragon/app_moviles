package com.example.sistematicket.viewmodel

import com.example.sistematicket.data.ApiException
import com.example.sistematicket.data.Sesion
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AuthViewModelTest {

    @get:Rule
    val reglaMain = ReglaDispatcherPrincipal()

    private val servidor = ServidorFalso()
    private lateinit var viewModel: AuthViewModel

    @Before
    fun preparar() {
        Sesion.cerrar()
        viewModel = AuthViewModel(servidor, reglaMain.dispatcher)
    }

    @After
    fun limpiar() {
        Sesion.cerrar()
    }

    private fun llenarLogin(correo: String = "ana@duoc.cl", contrasena: String = "Secreta123") {
        viewModel.onCorreoLogin(correo)
        viewModel.onContrasenaLogin(contrasena)
    }

    private fun llenarRegistro(correo: String = "ana@duoc.cl") {
        viewModel.onNombre("Ana Pérez")
        viewModel.onCorreoRegistro(correo)
        viewModel.onContrasenaRegistro("Secreta123")
        viewModel.onConfirmacion("Secreta123")
    }

    // ---------- Login ----------

    @Test
    fun login_con_campos_vacios_muestra_errores_y_no_llama_al_servidor() = runTest {
        var exito = false

        viewModel.iniciarSesion { exito = true }
        advanceUntilIdle()

        val estado = viewModel.login.value
        assertEquals("Ingresa tu correo", estado.errorCorreo)
        assertEquals("Ingresa tu contraseña", estado.errorContrasena)
        assertTrue(servidor.llamadas.isEmpty())
        assertFalse(exito)
    }

    @Test
    fun login_con_correo_mal_escrito_muestra_error_solo_en_el_correo() = runTest {
        llenarLogin(correo = "ana@gmail")

        viewModel.iniciarSesion {}
        advanceUntilIdle()

        assertEquals("El formato del correo no es válido", viewModel.login.value.errorCorreo)
        assertNull(viewModel.login.value.errorContrasena)
        assertTrue(servidor.llamadas.isEmpty())
    }

    @Test
    fun escribir_en_un_campo_borra_su_error() {
        viewModel.iniciarSesion {}
        assertNotNull(viewModel.login.value.errorCorreo)

        viewModel.onCorreoLogin("a")

        assertNull(viewModel.login.value.errorCorreo)
        assertNotNull(viewModel.login.value.errorContrasena)
    }

    @Test
    fun login_correcto_guarda_la_sesion_y_avisa_a_la_pantalla() = runTest {
        var exito = false
        llenarLogin(correo = "  Ana@DUOC.cl ")

        viewModel.iniciarSesion { exito = true }
        assertTrue(viewModel.login.value.cargando)
        advanceUntilIdle()

        assertTrue(exito)
        assertEquals(listOf("iniciarSesion ana@duoc.cl"), servidor.llamadas)
        assertEquals("token-de-prueba", Sesion.token)
        assertEquals(usuarioDePrueba, Sesion.usuario)
        assertEquals(usuarioDePrueba, viewModel.usuario.value)
        assertEquals(LoginUiState(), viewModel.login.value)
    }

    @Test
    fun login_rechazado_por_el_servidor_muestra_su_mensaje() = runTest {
        servidor.falla = ApiException("Correo o contraseña incorrectos", 401)
        var exito = false
        llenarLogin()

        viewModel.iniciarSesion { exito = true }
        advanceUntilIdle()

        val estado = viewModel.login.value
        assertEquals("Correo o contraseña incorrectos", estado.errorGeneral)
        assertFalse(estado.cargando)
        assertFalse(exito)
        assertNull(Sesion.token)
        assertNull(viewModel.usuario.value)
    }

    @Test
    fun login_no_se_envia_dos_veces_mientras_esta_cargando() = runTest {
        llenarLogin()

        viewModel.iniciarSesion {}
        viewModel.iniciarSesion {}
        advanceUntilIdle()

        assertEquals(1, servidor.llamadas.size)
    }

    // ---------- Registro ----------

    @Test
    fun registro_con_datos_invalidos_muestra_todos_los_errores() = runTest {
        viewModel.onNombre("Jo")
        viewModel.onCorreoRegistro("ana@")
        viewModel.onContrasenaRegistro("abc")
        viewModel.onConfirmacion("abcd")

        viewModel.registrar {}
        advanceUntilIdle()

        val estado = viewModel.registro.value
        assertEquals("Debe tener al menos 3 caracteres", estado.errorNombre)
        assertEquals("El formato del correo no es válido", estado.errorCorreo)
        assertEquals("Debe tener al menos 8 caracteres", estado.errorContrasena)
        assertEquals("Las contraseñas no coinciden", estado.errorConfirmacion)
        assertTrue(servidor.llamadas.isEmpty())
    }

    @Test
    fun registro_correcto_vuelve_al_login_con_el_correo_ya_escrito() = runTest {
        var exito = false
        llenarRegistro(correo = " Ana@Duoc.CL ")

        viewModel.registrar { exito = true }
        advanceUntilIdle()

        assertTrue(exito)
        assertEquals(listOf("registrar Ana Pérez ana@duoc.cl"), servidor.llamadas)
        assertEquals("ana@duoc.cl", viewModel.login.value.correo)
        assertEquals(RegistroUiState(), viewModel.registro.value)
        assertNull("Registrarse no debe iniciar sesión", Sesion.token)
    }

    @Test
    fun registro_con_correo_repetido_muestra_el_error_bajo_el_correo() = runTest {
        servidor.falla = ApiException("Este correo ya está registrado", 409)
        var exito = false
        llenarRegistro()

        viewModel.registrar { exito = true }
        advanceUntilIdle()

        val estado = viewModel.registro.value
        assertEquals("Este correo ya está registrado", estado.errorCorreo)
        assertNull(estado.errorGeneral)
        assertFalse(estado.cargando)
        assertFalse(exito)
    }

    @Test
    fun registro_con_otro_error_lo_muestra_como_error_general() = runTest {
        servidor.falla = ApiException("No se pudo conectar con el servidor", 0)
        llenarRegistro()

        viewModel.registrar {}
        advanceUntilIdle()

        val estado = viewModel.registro.value
        assertEquals("No se pudo conectar con el servidor", estado.errorGeneral)
        assertNull(estado.errorCorreo)
        assertFalse(estado.cargando)
    }

    // ---------- Cerrar sesión ----------

    @Test
    fun cerrar_sesion_borra_el_usuario_y_el_token() = runTest {
        llenarLogin()
        viewModel.iniciarSesion {}
        advanceUntilIdle()

        viewModel.cerrarSesion()

        assertNull(viewModel.usuario.value)
        assertNull(Sesion.usuario)
        assertNull(Sesion.token)
    }
}
