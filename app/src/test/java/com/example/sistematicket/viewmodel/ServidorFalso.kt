package com.example.sistematicket.viewmodel

import com.example.sistematicket.data.ApiCliente
import com.example.sistematicket.data.ApiException
import com.example.sistematicket.data.Catalogo
import com.example.sistematicket.data.Documento
import com.example.sistematicket.data.Servidor
import com.example.sistematicket.data.Ticket
import com.example.sistematicket.data.TicketPendiente
import com.example.sistematicket.data.TiposArchivo
import com.example.sistematicket.data.Usuario

val usuarioDePrueba = Usuario(1, "Ana Pérez", "ana@duoc.cl")

fun pendienteDePrueba(
    titulo: String = "No funciona el wifi",
    usuarioId: Long = usuarioDePrueba.id,
    idCliente: String = "id-$titulo",
    error: String? = null
) = TicketPendiente(idCliente, usuarioId, titulo, "El wifi del laboratorio no conecta", "Red / Internet", "Alta", 1_000, error)

fun ticketDePrueba(id: Long, estado: String = Catalogo.ABIERTO) = Ticket(
    id = id,
    usuarioId = usuarioDePrueba.id,
    titulo = "Ticket $id",
    descripcion = "Descripción del ticket $id",
    categoria = "Software",
    prioridad = "Media",
    estado = estado,
    fechaCreacion = 0
)

fun documentoDePrueba(
    id: Long,
    nombre: String = "documento$id.pdf",
    tipoMime: String = TiposArchivo.PDF,
    ticketId: Long? = null,
    ruta: String = "/no/existe/$nombre"
) = Documento(id, usuarioDePrueba.id, ticketId, nombre, "Evidencia", tipoMime, ruta, 1024, 0)

/**
 * Reemplaza a la API real en las pruebas: guarda los datos en memoria y anota cada llamada en [llamadas].
 * Si se asigna [falla], todas las llamadas lanzan ese error, como si el servidor lo hubiera respondido.
 */
class ServidorFalso : Servidor {

    val llamadas = mutableListOf<String>()
    var falla: ApiException? = null

    /** Errores solo para ciertos tickets, según su título (por ejemplo, uno que el servidor rechaza). */
    val fallasPorTitulo = mutableMapOf<String, ApiException>()

    val tickets = mutableListOf<Ticket>()
    val documentos = mutableListOf<Documento>()
    private var siguienteId = 100L

    private fun <T> responder(llamada: String, respuesta: () -> T): T {
        llamadas += llamada
        falla?.let { throw it }
        return respuesta()
    }

    override fun registrar(nombre: String, correo: String, contrasena: String) =
        responder("registrar $nombre $correo") { usuarioDePrueba.copy(nombre = nombre, correo = correo) }

    override fun iniciarSesion(correo: String, contrasena: String) =
        responder("iniciarSesion $correo") { ApiCliente.ResultadoLogin("token-de-prueba", usuarioDePrueba) }

    override fun listarTickets() = responder("listarTickets") { tickets.toList() }

    // Igual que el backend real: si el idCliente ya llegó antes, devuelve ese ticket en vez de duplicarlo.
    override fun crearTicket(ticket: TicketPendiente) = responder("crearTicket ${ticket.titulo}") {
        fallasPorTitulo[ticket.titulo]?.let { throw it }
        tickets.firstOrNull { it.idCliente == ticket.idCliente }
            ?: Ticket(
                siguienteId++, ticket.usuarioId, ticket.titulo, ticket.descripcion, ticket.categoria,
                ticket.prioridad, Catalogo.ABIERTO, ticket.fechaCreacion, ticket.idCliente
            ).also { tickets.add(0, it) }
    }

    override fun obtenerTicket(id: Long) = responder("obtenerTicket $id") { tickets.first { it.id == id } }

    override fun cambiarEstado(id: Long, estado: String) = responder("cambiarEstado $id $estado") {
        val posicion = tickets.indexOfFirst { it.id == id }
        tickets[posicion] = tickets[posicion].copy(estado = estado)
        tickets[posicion]
    }

    override fun eliminarTicket(id: Long) = responder("eliminarTicket $id") {
        tickets.removeAll { it.id == id }
        Unit
    }

    override fun listarDocumentos(ticketId: Long?) = responder("listarDocumentos $ticketId") {
        documentos.filter { ticketId == null || it.ticketId == ticketId }
    }

    override fun crearDocumento(
        ticketId: Long?, nombre: String, categoria: String, tipoMime: String, ruta: String, tamano: Long
    ) = responder("crearDocumento $nombre") {
        Documento(siguienteId++, usuarioDePrueba.id, ticketId, nombre, categoria, tipoMime, ruta, tamano, 0)
            .also { documentos.add(it) }
    }

    override fun obtenerDocumento(id: Long) = responder("obtenerDocumento $id") { documentos.first { it.id == id } }

    override fun eliminarDocumento(id: Long) = responder("eliminarDocumento $id") {
        documentos.removeAll { it.id == id }
        Unit
    }
}
