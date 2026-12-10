package com.example.sistematicket.sync

import com.example.sistematicket.data.ApiException
import com.example.sistematicket.data.ColaTickets
import com.example.sistematicket.data.Sesion
import com.example.sistematicket.sync.SincronizadorTickets.Resultado
import com.example.sistematicket.viewmodel.ServidorFalso
import com.example.sistematicket.viewmodel.pendienteDePrueba
import com.example.sistematicket.viewmodel.usuarioDePrueba
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SincronizadorTicketsTest {

    @get:Rule
    val carpeta = TemporaryFolder()

    private val servidor = ServidorFalso()
    private lateinit var cola: ColaTickets
    private lateinit var sincronizador: SincronizadorTickets

    @Before
    fun preparar() {
        Sesion.abrir("token-de-prueba", usuarioDePrueba)
        cola = ColaTickets(File(carpeta.root, "pendientes.json"))
        sincronizador = SincronizadorTickets(cola, servidor)
    }

    @After
    fun limpiar() {
        Sesion.cerrar()
    }

    @Test
    fun envia_los_pendientes_y_los_saca_de_la_cola() {
        cola.agregar(pendienteDePrueba("Primero"))
        cola.agregar(pendienteDePrueba("Segundo"))

        val resultado = sincronizador.sincronizar()

        assertEquals(Resultado.TERMINADO, resultado)
        assertEquals(listOf("crearTicket Primero", "crearTicket Segundo"), servidor.llamadas)
        assertTrue(cola.tickets.value.isEmpty())
        assertEquals(setOf("id-Primero", "id-Segundo"), servidor.tickets.map { it.idCliente }.toSet())
    }

    @Test
    fun se_envia_con_la_fecha_en_que_el_usuario_lo_creo() {
        cola.agregar(pendienteDePrueba().copy(fechaCreacion = 1_733_000_000_000))

        sincronizador.sincronizar()

        assertEquals(1_733_000_000_000, servidor.tickets.single().fechaCreacion)
    }

    @Test
    fun sin_conexion_los_deja_en_la_cola_para_reintentar() {
        cola.agregar(pendienteDePrueba())
        servidor.falla = ApiException("No se pudo conectar con el servidor", 0)

        assertEquals(Resultado.REINTENTAR, sincronizador.sincronizar())
        assertEquals(1, cola.tickets.value.size)
        assertNull(cola.tickets.value.single().error)
    }

    @Test
    fun si_el_servidor_falla_tambien_se_reintenta() {
        cola.agregar(pendienteDePrueba())
        servidor.falla = ApiException("Error del servidor (502)", 502)

        assertEquals(Resultado.REINTENTAR, sincronizador.sincronizar())
        assertEquals(1, cola.tickets.value.size)
    }

    @Test
    fun cuando_vuelve_la_conexion_se_envian() {
        cola.agregar(pendienteDePrueba())
        servidor.falla = ApiException("No se pudo conectar con el servidor", 0)
        sincronizador.sincronizar()

        servidor.falla = null
        val resultado = sincronizador.sincronizar()

        assertEquals(Resultado.TERMINADO, resultado)
        assertTrue(cola.tickets.value.isEmpty())
        assertEquals(1, servidor.tickets.size)
    }

    @Test
    fun reenviar_un_ticket_que_ya_llego_no_lo_duplica() {
        val pendiente = pendienteDePrueba()
        cola.agregar(pendiente)
        servidor.crearTicket(pendiente) // llegó, pero la respuesta se perdió y siguió en la cola

        sincronizador.sincronizar()

        assertEquals(1, servidor.tickets.size)
        assertTrue(cola.tickets.value.isEmpty())
    }

    @Test
    fun sesion_expirada_cierra_la_sesion_y_conserva_los_tickets() {
        cola.agregar(pendienteDePrueba())
        servidor.falla = ApiException("La sesión expiró, vuelve a iniciar sesión", 401)

        assertEquals(Resultado.SESION_EXPIRADA, sincronizador.sincronizar())
        assertNull(Sesion.usuario)
        assertEquals(1, cola.tickets.value.size)
    }

    @Test
    fun un_ticket_rechazado_se_marca_con_error_y_no_frena_a_los_demas() {
        cola.agregar(pendienteDePrueba("Rechazado"))
        cola.agregar(pendienteDePrueba("Correcto"))
        servidor.fallasPorTitulo["Rechazado"] = ApiException("Datos del ticket inválidos", 400)

        assertEquals(Resultado.TERMINADO, sincronizador.sincronizar())

        val restante = cola.tickets.value.single()
        assertEquals("Rechazado", restante.titulo)
        assertEquals("Datos del ticket inválidos", restante.error)
        assertEquals(listOf("Correcto"), servidor.tickets.map { it.titulo })
    }

    @Test
    fun los_tickets_rechazados_no_se_vuelven_a_enviar() {
        cola.agregar(pendienteDePrueba(error = "Datos del ticket inválidos"))

        sincronizador.sincronizar()

        assertTrue(servidor.llamadas.isEmpty())
    }

    @Test
    fun solo_envia_los_tickets_del_usuario_conectado() {
        cola.agregar(pendienteDePrueba("De Ana"))
        cola.agregar(pendienteDePrueba("De otro usuario", usuarioId = 99))

        sincronizador.sincronizar()

        assertEquals(listOf("crearTicket De Ana"), servidor.llamadas)
        assertEquals(listOf("De otro usuario"), cola.tickets.value.map { it.titulo })
    }

    @Test
    fun sin_sesion_no_envia_nada() {
        cola.agregar(pendienteDePrueba())
        Sesion.cerrar()

        assertEquals(Resultado.TERMINADO, sincronizador.sincronizar())
        assertTrue(servidor.llamadas.isEmpty())
        assertEquals(1, cola.tickets.value.size)
    }
}
