import { Router } from "express";
import { pool } from "../db.js";
import { leerId, requiereSesion } from "../autenticacion.js";

const CAMPOS = `id, usuario_id AS "usuarioId", titulo, descripcion, categoria, prioridad,
    estado, fecha_creacion AS "fechaCreacion", id_cliente AS "idCliente"`;
const ESTADOS = ["Abierto", "En proceso", "Cerrado"];
const PRIORIDADES = ["Baja", "Media", "Alta"];
const MAX_ADELANTO_FECHA = 5 * 60 * 1000;

export const rutasTickets = Router();
rutasTickets.use(requiereSesion);

rutasTickets.get("/", async (req, res) => {
    const { rows } = await pool.query(
        `SELECT ${CAMPOS} FROM tickets WHERE usuario_id = $1 ORDER BY fecha_creacion DESC`,
        [req.usuario.id]
    );
    res.json(rows);
});

rutasTickets.post("/", async (req, res) => {
    const titulo = String(req.body?.titulo ?? "").trim();
    const descripcion = String(req.body?.descripcion ?? "").trim();
    const categoria = String(req.body?.categoria ?? "").trim();
    const prioridad = String(req.body?.prioridad ?? "");
    // Identificador que genera la app. Si llega dos veces (se cortó la conexión), no se duplica el ticket.
    const idCliente = req.body?.idCliente == null ? null : String(req.body.idCliente).trim();
    // Si el ticket se creó sin conexión, se respeta la hora en que el usuario lo creó (nunca una fecha futura).
    const fechaEnviada = Number(req.body?.fechaCreacion);
    const fechaCreacion = Number.isInteger(fechaEnviada) && fechaEnviada > 0 &&
        fechaEnviada <= Date.now() + MAX_ADELANTO_FECHA ? fechaEnviada : Date.now();

    const idClienteInvalido = idCliente !== null && (idCliente.length === 0 || idCliente.length > 64);
    if (titulo.length < 5 || descripcion.length < 10 || !categoria || !PRIORIDADES.includes(prioridad) ||
        idClienteInvalido) {
        return res.status(400).json({ error: "Datos del ticket inválidos" });
    }

    const insertado = await pool.query(
        `INSERT INTO tickets (usuario_id, id_cliente, titulo, descripcion, categoria, prioridad, estado, fecha_creacion)
         VALUES ($1, $2, $3, $4, $5, $6, 'Abierto', $7)
         ON CONFLICT (usuario_id, id_cliente) DO NOTHING
         RETURNING ${CAMPOS}`,
        [req.usuario.id, idCliente, titulo, descripcion, categoria, prioridad, fechaCreacion]
    );
    if (insertado.rows.length > 0) {
        return res.status(201).json(insertado.rows[0]);
    }

    // Ese ticket ya había llegado antes: se devuelve el que está guardado.
    const { rows } = await pool.query(
        `SELECT ${CAMPOS} FROM tickets WHERE usuario_id = $1 AND id_cliente = $2`,
        [req.usuario.id, idCliente]
    );
    res.status(200).json(rows[0]);
});

rutasTickets.get("/:id", async (req, res) => {
    const { rows } = await pool.query(
        `SELECT ${CAMPOS} FROM tickets WHERE id = $1 AND usuario_id = $2`,
        [leerId(req.params.id), req.usuario.id]
    );
    if (rows.length === 0) return res.status(404).json({ error: "Ticket no encontrado" });
    res.json(rows[0]);
});

rutasTickets.put("/:id/estado", async (req, res) => {
    const estado = String(req.body?.estado ?? "");
    if (!ESTADOS.includes(estado)) {
        return res.status(400).json({ error: "Estado inválido" });
    }
    const { rows } = await pool.query(
        `UPDATE tickets SET estado = $1 WHERE id = $2 AND usuario_id = $3 RETURNING ${CAMPOS}`,
        [estado, leerId(req.params.id), req.usuario.id]
    );
    if (rows.length === 0) return res.status(404).json({ error: "Ticket no encontrado" });
    res.json(rows[0]);
});

rutasTickets.delete("/:id", async (req, res) => {
    const { rowCount } = await pool.query(
        "DELETE FROM tickets WHERE id = $1 AND usuario_id = $2",
        [leerId(req.params.id), req.usuario.id]
    );
    if (rowCount === 0) return res.status(404).json({ error: "Ticket no encontrado" });
    res.status(204).end();
});
