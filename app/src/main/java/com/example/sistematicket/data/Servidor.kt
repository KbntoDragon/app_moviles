package com.example.sistematicket.data

/**
 * Llamadas a la API que usan los ViewModels.
 * La app usa [ServidorRemoto]; las pruebas unitarias usan una versión falsa que no necesita internet.
 */
interface Servidor {
    fun registrar(nombre: String, correo: String, contrasena: String): Usuario
    fun iniciarSesion(correo: String, contrasena: String): ApiCliente.ResultadoLogin

    fun listarTickets(): List<Ticket>
    fun crearTicket(ticket: TicketPendiente): Ticket
    fun obtenerTicket(id: Long): Ticket
    fun cambiarEstado(id: Long, estado: String): Ticket
    fun eliminarTicket(id: Long)

    fun listarDocumentos(ticketId: Long?): List<Documento>
    fun crearDocumento(
        ticketId: Long?, nombre: String, categoria: String, tipoMime: String, ruta: String, tamano: Long
    ): Documento
    fun obtenerDocumento(id: Long): Documento
    fun eliminarDocumento(id: Long)
}

object ServidorRemoto : Servidor {
    override fun registrar(nombre: String, correo: String, contrasena: String): Usuario =
        ApiCliente.registrar(nombre, correo, contrasena)

    override fun iniciarSesion(correo: String, contrasena: String): ApiCliente.ResultadoLogin =
        ApiCliente.iniciarSesion(correo, contrasena)

    override fun listarTickets(): List<Ticket> = ApiCliente.listarTickets()

    override fun crearTicket(ticket: TicketPendiente): Ticket =
        ApiCliente.crearTicket(
            ticket.idCliente, ticket.titulo, ticket.descripcion, ticket.categoria,
            ticket.prioridad, ticket.fechaCreacion
        )

    override fun obtenerTicket(id: Long): Ticket = ApiCliente.obtenerTicket(id)

    override fun cambiarEstado(id: Long, estado: String): Ticket = ApiCliente.cambiarEstado(id, estado)

    override fun eliminarTicket(id: Long) = ApiCliente.eliminarTicket(id)

    override fun listarDocumentos(ticketId: Long?): List<Documento> = ApiCliente.listarDocumentos(ticketId)

    override fun crearDocumento(
        ticketId: Long?, nombre: String, categoria: String, tipoMime: String, ruta: String, tamano: Long
    ): Documento = ApiCliente.crearDocumento(ticketId, nombre, categoria, tipoMime, ruta, tamano)

    override fun obtenerDocumento(id: Long): Documento = ApiCliente.obtenerDocumento(id)

    override fun eliminarDocumento(id: Long) = ApiCliente.eliminarDocumento(id)
}
