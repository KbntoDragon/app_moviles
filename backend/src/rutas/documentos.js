import { Router } from "express";
import { pool } from "../db.js";
import { leerId, requiereSesion } from "../autenticacion.js";

const CAMPOS = `id, usuario_id AS "usuarioId", ticket_id AS "ticketId", nombre, categoria,
    tipo_mime AS "tipoMime", ruta, tamano, fecha_carga AS "fechaCarga"`;

export const rutasDocumentos = Router();
rutasDocumentos.use(requiereSesion);

rutasDocumentos.get("/", async (req, res) => {
    const ticketId = req.query.ticketId === undefined ? null : leerId(req.query.ticketId);
    const { rows } = ticketId === null
        ? await pool.query(
            `SELECT ${CAMPOS} FROM documentos WHERE usuario_id = $1 ORDER BY fecha_carga DESC`,
            [req.usuario.id]
        )
        : await pool.query(
            `SELECT ${CAMPOS} FROM documentos WHERE usuario_id = $1 AND ticket_id = $2
             ORDER BY fecha_carga DESC`,
            [req.usuario.id, ticketId]
        );
    res.json(rows);
});

rutasDocumentos.post("/", async (req, res) => {
    const ticketId = req.body?.ticketId == null ? null : leerId(req.body.ticketId);
    const nombre = String(req.body?.nombre ?? "").trim();
    const categoria = String(req.body?.categoria ?? "").trim();
    const tipoMime = String(req.body?.tipoMime ?? "").trim();
    const ruta = String(req.body?.ruta ?? "").trim();
    const tamano = Number(req.body?.tamano);

    if (!nombre || !categoria || !tipoMime || !ruta || !Number.isFinite(tamano) || tamano < 0) {
        return res.status(400).json({ error: "Datos del documento inválidos" });
    }

    if (ticketId !== null) {
        const ticket = await pool.query(
            "SELECT 1 FROM tickets WHERE id = $1 AND usuario_id = $2",
            [ticketId, req.usuario.id]
        );
        if (ticket.rowCount === 0) return res.status(400).json({ error: "El ticket no existe" });
    }

    const { rows } = await pool.query(
        `INSERT INTO documentos (usuario_id, ticket_id, nombre, categoria, tipo_mime, ruta, tamano, fecha_carga)
         VALUES ($1, $2, $3, $4, $5, $6, $7, $8)
         RETURNING ${CAMPOS}`,
        [req.usuario.id, ticketId, nombre, categoria, tipoMime, ruta, tamano, Date.now()]
    );
    res.status(201).json(rows[0]);
});

rutasDocumentos.get("/:id", async (req, res) => {
    const { rows } = await pool.query(
        `SELECT ${CAMPOS} FROM documentos WHERE id = $1 AND usuario_id = $2`,
        [leerId(req.params.id), req.usuario.id]
    );
    if (rows.length === 0) return res.status(404).json({ error: "Documento no encontrado" });
    res.json(rows[0]);
});

rutasDocumentos.delete("/:id", async (req, res) => {
    const { rowCount } = await pool.query(
        "DELETE FROM documentos WHERE id = $1 AND usuario_id = $2",
        [leerId(req.params.id), req.usuario.id]
    );
    if (rowCount === 0) return res.status(404).json({ error: "Documento no encontrado" });
    res.status(204).end();
});
