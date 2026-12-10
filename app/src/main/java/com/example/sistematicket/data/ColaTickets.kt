package com.example.sistematicket.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Ticket creado en el teléfono que todavía no llega al servidor. */
data class TicketPendiente(
    /** Identificador generado en el teléfono. El servidor lo usa para no guardar el mismo ticket dos veces. */
    val idCliente: String,
    val usuarioId: Long,
    val titulo: String,
    val descripcion: String,
    val categoria: String,
    val prioridad: String,
    val fechaCreacion: Long,
    /** Motivo por el que el servidor lo rechazó. Si tiene valor, ya no se vuelve a intentar. */
    val error: String? = null
)

/**
 * Bandeja de salida: tickets guardados en el teléfono que esperan ser enviados al servidor.
 * Se guardan en un archivo JSON dentro de la app, así no se pierden aunque se cierre la app
 * o se apague el teléfono. Las funciones leen y escriben el archivo: llámalas fuera del hilo principal.
 */
class ColaTickets(private val archivo: File) {

    private val _tickets = MutableStateFlow(leer())
    val tickets: StateFlow<List<TicketPendiente>> = _tickets.asStateFlow()

    /** Tickets del usuario que todavía hay que enviar (los rechazados no se reintentan). */
    fun porEnviar(usuarioId: Long): List<TicketPendiente> =
        _tickets.value.filter { it.usuarioId == usuarioId && it.error == null }

    @Synchronized
    fun agregar(ticket: TicketPendiente) = guardar(_tickets.value + ticket)

    @Synchronized
    fun quitar(idCliente: String) = guardar(_tickets.value.filterNot { it.idCliente == idCliente })

    @Synchronized
    fun marcarError(idCliente: String, error: String) =
        guardar(_tickets.value.map { if (it.idCliente == idCliente) it.copy(error = error) else it })

    /**
     * Escribe primero un archivo temporal y después lo reemplaza de una sola vez:
     * si la app se cierra a mitad de la escritura, el archivo anterior queda intacto.
     */
    private fun guardar(lista: List<TicketPendiente>) {
        val temporal = File(archivo.parentFile, archivo.name + ".tmp")
        temporal.writeText(aJson(lista).toString(), Charsets.UTF_8)
        Files.move(
            temporal.toPath(), archivo.toPath(),
            StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE
        )
        _tickets.value = lista
    }

    private fun leer(): List<TicketPendiente> {
        if (!archivo.exists()) return emptyList()
        return try {
            val lista = JSONArray(archivo.readText(Charsets.UTF_8))
            (0 until lista.length()).map { desdeJson(lista.getJSONObject(it)) }
        } catch (e: JSONException) {
            emptyList()
        } catch (e: IOException) {
            emptyList()
        }
    }

    private fun aJson(lista: List<TicketPendiente>): JSONArray {
        val arreglo = JSONArray()
        lista.forEach { ticket ->
            arreglo.put(
                JSONObject()
                    .put("idCliente", ticket.idCliente)
                    .put("usuarioId", ticket.usuarioId)
                    .put("titulo", ticket.titulo)
                    .put("descripcion", ticket.descripcion)
                    .put("categoria", ticket.categoria)
                    .put("prioridad", ticket.prioridad)
                    .put("fechaCreacion", ticket.fechaCreacion)
                    .put("error", ticket.error ?: JSONObject.NULL)
            )
        }
        return arreglo
    }

    private fun desdeJson(o: JSONObject) = TicketPendiente(
        idCliente = o.getString("idCliente"),
        usuarioId = o.getLong("usuarioId"),
        titulo = o.getString("titulo"),
        descripcion = o.getString("descripcion"),
        categoria = o.getString("categoria"),
        prioridad = o.getString("prioridad"),
        fechaCreacion = o.getLong("fechaCreacion"),
        error = if (o.isNull("error")) null else o.getString("error")
    )

    companion object {
        @Volatile
        private var instancia: ColaTickets? = null

        /** La app y el envío automático deben compartir la misma cola, por eso hay una sola. */
        fun obtener(context: Context): ColaTickets =
            instancia ?: synchronized(this) {
                instancia ?: ColaTickets(File(context.applicationContext.filesDir, "tickets_pendientes.json"))
                    .also { instancia = it }
            }
    }
}
