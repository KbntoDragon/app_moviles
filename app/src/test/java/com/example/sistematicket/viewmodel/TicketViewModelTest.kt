package com.example.sistematicket.viewmodel

import com.example.sistematicket.data.ApiException
import com.example.sistematicket.data.Catalogo
import com.example.sistematicket.data.Sesion
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TicketViewModelTest {

    @get:Rule
    val reglaMain = ReglaDispatcherPrincipal()

    private val servidor = ServidorFalso()
    private lateinit var viewModel: TicketViewModel

    @Before
    fun preparar() {
        Sesion.usuario = usuarioDePrueba
        viewModel = TicketViewModel(servidor, reglaMain.dispatcher)
    }

    @After
    fun limpiar() {
        Sesion.cerrar()
    }

    private fun llenarFormulario() {
        viewModel.onTitulo("  No funciona el wifi  ")
        viewModel.onDescripcion("El wifi del laboratorio no conecta")
        viewModel.onCategoria("Red / Internet")
        viewModel.onPrioridad("Alta")
    }

    // ---------- Crear ticket ----------

    @Test
    fun crear_ticket_vacio_muestra_errores_y_no_llama_al_servidor() = runTest {
        var exito = false

        viewModel.crearTicket { exito = true }
        advanceUntilIdle()

        val estado = viewModel.nuevo.value
        assertEquals("Ingresa un título", estado.errorTitulo)
        assertEquals("Describe el problema", estado.errorDescripcion)
        assertEquals("Selecciona una categoría", estado.errorCategoria)
        assertTrue(servidor.llamadas.isEmpty())
        assertFalse(exito)
    }

    @Test
    fun crear_ticket_con_textos_muy_cortos_muestra_errores() = runTest {
        viewModel.onTitulo("Hola")
        viewModel.onDescripcion("corto")
        viewModel.onCategoria("Software")

        viewModel.crearTicket {}
        advanceUntilIdle()

        val estado = viewModel.nuevo.value
        assertEquals("Debe tener al menos 5 caracteres", estado.errorTitulo)
        assertEquals("Debe tener al menos 10 caracteres", estado.errorDescripcion)
        assertNull(estado.errorCategoria)
        assertTrue(servidor.llamadas.isEmpty())
    }

    @Test
    fun crear_ticket_correcto_lo_envia_limpia_el_formulario_y_recarga_la_lista() = runTest {
        var exito = false
        llenarFormulario()

        viewModel.crearTicket { exito = true }
        assertTrue(viewModel.nuevo.value.guardando)
        advanceUntilIdle()

        assertTrue(exito)
        assertEquals(listOf("crearTicket No funciona el wifi", "listarTickets"), servidor.llamadas)
        assertEquals(NuevoTicketUiState(), viewModel.nuevo.value)
        val creado = viewModel.tickets.value.single()
        assertEquals("No funciona el wifi", creado.titulo)
        assertEquals("Alta", creado.prioridad)
        assertEquals(Catalogo.ABIERTO, creado.estado)
    }

    @Test
    fun crear_ticket_con_error_del_servidor_conserva_lo_escrito_y_muestra_el_error() = runTest {
        servidor.falla = ApiException("La sesión expiró, vuelve a iniciar sesión", 401)
        var exito = false
        llenarFormulario()

        viewModel.crearTicket { exito = true }
        advanceUntilIdle()

        assertFalse(exito)
        assertFalse(viewModel.nuevo.value.guardando)
        assertEquals("  No funciona el wifi  ", viewModel.nuevo.value.titulo)
        assertEquals("La sesión expiró, vuelve a iniciar sesión", viewModel.error.value)

        viewModel.errorMostrado()
        assertNull(viewModel.error.value)
    }

    // ---------- Lista y filtros ----------

    @Test
    fun sin_sesion_no_se_piden_los_tickets() = runTest {
        Sesion.cerrar()

        viewModel.cargarTickets()
        advanceUntilIdle()

        assertTrue(servidor.llamadas.isEmpty())
    }

    @Test
    fun filtrar_por_estado_muestra_solo_esos_tickets() = runTest {
        servidor.tickets += listOf(
            ticketDePrueba(1, Catalogo.ABIERTO),
            ticketDePrueba(2, Catalogo.CERRADO),
            ticketDePrueba(3, Catalogo.ABIERTO)
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.ticketsFiltrados.collect {} }

        viewModel.cargarTickets()
        advanceUntilIdle()
        assertEquals(listOf(1L, 2L, 3L), viewModel.ticketsFiltrados.value.map { it.id })

        viewModel.filtrar(Catalogo.ABIERTO)
        advanceUntilIdle()
        assertEquals(listOf(1L, 3L), viewModel.ticketsFiltrados.value.map { it.id })

        viewModel.filtrar(null)
        advanceUntilIdle()
        assertEquals(3, viewModel.ticketsFiltrados.value.size)
    }

    // ---------- Detalle ----------

    @Test
    fun cambiar_estado_actualiza_el_detalle_y_la_lista() = runTest {
        servidor.tickets += ticketDePrueba(7)
        viewModel.cargarDetalle(7)
        advanceUntilIdle()

        viewModel.cambiarEstado(Catalogo.EN_PROCESO)
        advanceUntilIdle()

        assertTrue("cambiarEstado 7 En proceso" in servidor.llamadas)
        assertEquals(Catalogo.EN_PROCESO, viewModel.detalle.value?.estado)
        assertEquals(Catalogo.EN_PROCESO, viewModel.tickets.value.single().estado)
    }

    @Test
    fun eliminar_ticket_lo_quita_de_la_lista_y_avisa_a_la_pantalla() = runTest {
        servidor.tickets += listOf(ticketDePrueba(1), ticketDePrueba(2))
        viewModel.cargarTickets()
        viewModel.cargarDetalle(1)
        advanceUntilIdle()
        var eliminado = false

        viewModel.eliminarTicket { eliminado = true }
        advanceUntilIdle()

        assertTrue(eliminado)
        assertTrue("eliminarTicket 1" in servidor.llamadas)
        assertEquals(listOf(2L), viewModel.tickets.value.map { it.id })
    }

    @Test
    fun limpiar_deja_el_viewmodel_como_nuevo() = runTest {
        servidor.tickets += ticketDePrueba(1)
        viewModel.cargarTickets()
        viewModel.cargarDetalle(1)
        viewModel.filtrar(Catalogo.CERRADO)
        viewModel.onTitulo("Algo escrito")
        advanceUntilIdle()

        viewModel.limpiar()

        assertTrue(viewModel.tickets.value.isEmpty())
        assertNull(viewModel.detalle.value)
        assertNull(viewModel.filtroEstado.value)
        assertEquals(NuevoTicketUiState(), viewModel.nuevo.value)
    }
}
