package com.example.sistematicket.data

data class Ticket(
    val id: Long,
    val usuarioId: Long,
    val titulo: String,
    val descripcion: String,
    val categoria: String,
    val prioridad: String,
    val estado: String,
    val fechaCreacion: Long,
    /** Identificador que generó el teléfono al crearlo (null en tickets antiguos). */
    val idCliente: String? = null
)
