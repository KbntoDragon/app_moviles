package com.example.sistematicket.data

import com.example.sistematicket.viewmodel.pendienteDePrueba
import com.example.sistematicket.viewmodel.usuarioDePrueba
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ColaTicketsTest {

    @get:Rule
    val carpeta = TemporaryFolder()

    private val archivo by lazy { File(carpeta.root, "pendientes.json") }

    @Test
    fun sin_archivo_la_cola_empieza_vacia() {
        assertTrue(ColaTickets(archivo).tickets.value.isEmpty())
    }

    @Test
    fun los_tickets_sobreviven_a_cerrar_y_abrir_la_app() {
        val cola = ColaTickets(archivo)
        val conTildes = pendienteDePrueba("Cañería rota en el baño").copy(descripcion = "Pérdida de agua \"urgente\"")
        cola.agregar(pendienteDePrueba())
        cola.agregar(conTildes)

        // Una cola nueva sobre el mismo archivo es lo que pasa al volver a abrir la app
        val reabierta = ColaTickets(archivo)

        assertEquals(cola.tickets.value, reabierta.tickets.value)
        assertEquals("Pérdida de agua \"urgente\"", reabierta.tickets.value[1].descripcion)
    }

    @Test
    fun quitar_y_marcar_error_tambien_quedan_guardados() {
        val cola = ColaTickets(archivo)
        cola.agregar(pendienteDePrueba("Primero"))
        cola.agregar(pendienteDePrueba("Segundo"))
        cola.agregar(pendienteDePrueba("Tercero"))

        cola.quitar("id-Primero")
        cola.marcarError("id-Segundo", "Datos del ticket inválidos")

        val reabierta = ColaTickets(archivo)
        assertEquals(listOf("Segundo", "Tercero"), reabierta.tickets.value.map { it.titulo })
        assertEquals("Datos del ticket inválidos", reabierta.tickets.value[0].error)
        assertEquals(null, reabierta.tickets.value[1].error)
    }

    @Test
    fun por_enviar_no_incluye_rechazados_ni_tickets_de_otros_usuarios() {
        val cola = ColaTickets(archivo)
        cola.agregar(pendienteDePrueba("Mío"))
        cola.agregar(pendienteDePrueba("Rechazado", error = "Datos del ticket inválidos"))
        cola.agregar(pendienteDePrueba("De otro", usuarioId = 99))

        assertEquals(listOf("Mío"), cola.porEnviar(usuarioDePrueba.id).map { it.titulo })
    }

    @Test
    fun no_quedan_archivos_temporales_despues_de_guardar() {
        val cola = ColaTickets(archivo)
        cola.agregar(pendienteDePrueba())

        assertTrue(archivo.exists())
        assertFalse(File(carpeta.root, "pendientes.json.tmp").exists())
    }

    @Test
    fun un_archivo_danado_no_cierra_la_app() {
        archivo.writeText("esto no es JSON")

        assertTrue(ColaTickets(archivo).tickets.value.isEmpty())
    }
}
