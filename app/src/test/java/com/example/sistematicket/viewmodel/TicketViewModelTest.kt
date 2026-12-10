package com.example.sistematicket.viewmodel

import android.app.Application
import com.example.sistematicket.data.ApiException
import com.example.sistematicket.data.Catalogo
import com.example.sistematicket.data.ColaTickets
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
import org.junit.rules.TemporaryFolder
import org.mockito.Mockito.mock
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class TicketViewModelTest {

    @get:Rule
    val reglaMain = ReglaDispatcherPrincipal()

    @get:Rule
    val carpeta = TemporaryFolder()

    private val servidor = ServidorFalso()
    private lateinit var cola: ColaTickets
    private var enviosProgramados = 0
    private lateinit var viewModel: TicketViewModel

    @Before
    fun preparar() {
        Sesion.abrir("token-de-prueba", usuarioDePrueba)
        cola = ColaTickets(File(carpeta.root, "pendientes.json"))
        viewModel = crearViewModel(cola)
    }

    @After
    fun limpiar() {
        Sesion.cerrar()
    }

    private fun crearViewModel(cola: ColaTickets) = TicketViewModel(
        mock(Application::class.java), servidor, cola, { enviosProgramados++ }, reglaMain.dispatcher
    )

    private fun llenarFormulario() {
        viewModel.onTitulo("  No funciona el wifi  ")
        viewModel.onDescripcion("El wifi del laboratorio no conecta")
        viewModel.onCategoria("Red / Internet")
        viewModel.onPrioridad("Alta")
    }

    // ---------- Crear ticket ----------

    @Test
    fun crear_ticket_vacio_muestra_errores_y_no_guarda_nada() = runTest {
        var exito = false

        viewModel.crearTicket { exito = true }
        advanceUntilIdle()

        val estado = viewModel.nuevo.value
        assertEquals("Ingresa un título", estado.errorTitulo)
        assertEquals("Describe el problema", estado.errorDescripcion)
        assertEquals("Selecciona una categoría", estado.errorCategoria)
        assertTrue(cola.tickets.value.isEmpty())
        assertEquals(0, enviosProgramados)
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
        assertTrue(cola.tickets.value.isEmpty())
    }

    @Test
    fun crear_ticket_lo_guarda_en_el_telefono_y_programa_el_envio() = runTest {
        var exito = false
        llenarFormulario()

        viewModel.crearTicket { exito = true }
        assertTrue(viewModel.nuevo.value.guardando)
        advanceUntilIdle()

        assertTrue(exito)
        assertEquals(NuevoTicketUiState(), viewModel.nuevo.value)
        assertEquals(1, enviosProgramados)
        assertTrue("El envío lo hace el trabajo en segundo plano, no la pantalla", servidor.llamadas.isEmpty())

        val guardado = cola.tickets.value.single()
        assertEquals("No funciona el wifi", guardado.titulo)
        assertEquals("El wifi del laboratorio no conecta", guardado.descripcion)
        assertEquals("Red / Internet", guardado.categoria)
        assertEquals("Alta", guardado.prioridad)
        assertEquals(usuarioDePrueba.id, guardado.usuarioId)
        assertTrue(guardado.idCliente.isNotBlank())
        assertTrue(guardado.fechaCreacion > 0)
        assertEquals(listOf(guardado), viewModel.pendientes.value)
    }

    @Test
    fun cada_ticket_nuevo_tiene_su_propio_id_cliente() = runTest {
        llenarFormulario()
        viewModel.crearTicket {}
        advanceUntilIdle()
        llenarFormulario()
        viewModel.crearTicket {}
        advanceUntilIdle()

        val ids = cola.tickets.value.map { it.idCliente }
        assertEquals(2, ids.toSet().size)
    }

    @Test
    fun si_no_se_puede_guardar_en_el_telefono_conserva_lo_escrito_y_muestra_error() = runTest {
        // Una carpeta que no existe hace fallar la escritura del archivo
        viewModel = crearViewModel(ColaTickets(File(carpeta.root, "no-existe/pendientes.json")))
        var exito = false
        llenarFormulario()

        viewModel.crearTicket { exito = true }
        advanceUntilIdle()

        assertFalse(exito)
        assertFalse(viewModel.nuevo.value.guardando)
        assertEquals("  No funciona el wifi  ", viewModel.nuevo.value.titulo)
        assertEquals("No se pudo guardar el ticket en el teléfono", viewModel.error.value)
        assertEquals(0, enviosProgramados)
    }

    // ---------- Pendientes ----------

    @Test
    fun solo_se_muestran_los_pendientes_del_usuario_conectado() = runTest {
        cola.agregar(pendienteDePrueba("Ticket de Ana"))
        cola.agregar(pendienteDePrueba("Ticket de otro usuario", usuarioId = 99))
        advanceUntilIdle()

        assertEquals(listOf("Ticket de Ana"), viewModel.pendientes.value.map { it.titulo })
    }

    @Test
    fun un_pendiente_que_ya_llego_al_servidor_no_se_muestra_dos_veces() = runTest {
        val pendiente = pendienteDePrueba()
        cola.agregar(pendiente)
        servidor.crearTicket(pendiente) // llegó al servidor, pero la respuesta se perdió

        viewModel.cargarTickets()
        advanceUntilIdle()

        assertEquals(1, viewModel.tickets.value.size)
        assertTrue(viewModel.pendientes.value.isEmpty())
    }

    @Test
    fun abrir_la_lista_con_pendientes_vuelve_a_programar_el_envio() = runTest {
        cola.agregar(pendienteDePrueba())

        viewModel.cargarTickets()
        advanceUntilIdle()

        assertEquals(1, enviosProgramados)
    }

    @Test
    fun abrir_la_lista_sin_pendientes_no_programa_envios() = runTest {
        viewModel.cargarTickets()
        advanceUntilIdle()

        assertEquals(0, enviosProgramados)
    }

    @Test
    fun cuando_se_envia_un_pendiente_se_recarga_la_lista() = runTest {
        val pendiente = pendienteDePrueba()
        cola.agregar(pendiente)
        advanceUntilIdle()

        // Lo que hace el trabajo en segundo plano: lo envía y lo saca de la cola
        servidor.crearTicket(pendiente)
        cola.quitar(pendiente.idCliente)
        advanceUntilIdle()

        assertEquals(listOf("crearTicket No funciona el wifi", "listarTickets"), servidor.llamadas)
        assertEquals("No funciona el wifi", viewModel.tickets.value.single().titulo)
        assertTrue(viewModel.pendientes.value.isEmpty())
    }

    @Test
    fun descartar_un_pendiente_rechazado_lo_quita_de_la_cola() = runTest {
        cola.agregar(pendienteDePrueba(error = "Datos del ticket inválidos"))
        advanceUntilIdle()

        viewModel.descartarPendiente("id-No funciona el wifi")
        advanceUntilIdle()

        assertTrue(cola.tickets.value.isEmpty())
        assertTrue(viewModel.pendientes.value.isEmpty())
    }

    @Test
    fun al_cerrar_sesion_los_pendientes_se_conservan_para_el_proximo_inicio() = runTest {
        cola.agregar(pendienteDePrueba())
        advanceUntilIdle()

        Sesion.cerrar()
        advanceUntilIdle()
        assertTrue(viewModel.pendientes.value.isEmpty())
        assertEquals(1, cola.tickets.value.size)

        Sesion.abrir("token-nuevo", usuarioDePrueba)
        advanceUntilIdle()
        assertEquals(1, viewModel.pendientes.value.size)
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
    fun si_la_sesion_expiro_se_cierra_la_sesion() = runTest {
        servidor.falla = ApiException("La sesión expiró, vuelve a iniciar sesión", 401)

        viewModel.cargarTickets()
        advanceUntilIdle()

        assertNull(Sesion.usuario)
        assertNull(Sesion.token)
        assertEquals("La sesión expiró, vuelve a iniciar sesión", viewModel.error.value)
    }

    @Test
    fun sin_conexion_muestra_el_error_pero_no_cierra_la_sesion() = runTest {
        servidor.falla = ApiException("No se pudo conectar con el servidor", 0)

        viewModel.cargarTickets()
        advanceUntilIdle()

        assertEquals(usuarioDePrueba, Sesion.usuario)
        assertEquals("No se pudo conectar con el servidor", viewModel.error.value)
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
