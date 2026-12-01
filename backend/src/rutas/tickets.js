import { Router } from "express";
import { pool } from "../db.js";
import { leerId, requiereSesion } from "../autenticacion.js";

const CAMPOS = `id, usuario_id AS "usuarioId", titulo, descripcion, categoria, prioridad,
    estado, fecha_creacion AS "fechaCreacion"`;
const ESTADOS = ["Abierto", "En proceso", "Cerrado"];
const PRIORIDADES = ["Baja", "Media", "Alta"];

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

    if (titulo.length < 5 || descripcion.length < 10 || !categoria || !PRIORIDADES.includes(prioridad)) {
        return res.status(400).json({ error: "Datos del ticket inválidos" });
    }

    const { rows } = await pool.query(
        `INSERT INTO tickets (usuario_id, titulo, descripcion, categoria, prioridad, estado, fecha_creacion)
         VALUES ($1, $2, $3, $4, $5, 'Abierto', $6)
         RETURNING ${CAMPOS}`,
        [req.usuario.id, titulo, descripcion, categoria, prioridad, Date.now()]
    );
    res.status(201).json(rows[0]);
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
