import { Router } from "express";
import bcrypt from "bcryptjs";
import { pool } from "../db.js";
import { firmarToken } from "../autenticacion.js";

export const rutasAuth = Router();

rutasAuth.post("/registro", async (req, res) => {
    const nombre = String(req.body?.nombre ?? "").trim();
    const correo = String(req.body?.correo ?? "").trim().toLowerCase();
    const contrasena = String(req.body?.contrasena ?? "");

    if (nombre.length < 3 || !correo.includes("@") || contrasena.length < 8) {
        return res.status(400).json({ error: "Datos de registro inválidos" });
    }

    const existe = await pool.query("SELECT 1 FROM usuarios WHERE correo = $1", [correo]);
    if (existe.rowCount > 0) {
        return res.status(409).json({ error: "Este correo ya está registrado" });
    }

    const hash = await bcrypt.hash(contrasena, 10);
    try {
        const { rows } = await pool.query(
            `INSERT INTO usuarios (nombre, correo, contrasena, fecha_registro)
             VALUES ($1, $2, $3, $4)
             RETURNING id, nombre, correo`,
            [nombre, correo, hash, Date.now()]
        );
        res.status(201).json({ usuario: rows[0] });
    } catch (error) {
        if (error.code === "23505") {
            return res.status(409).json({ error: "Este correo ya está registrado" });
        }
        throw error;
    }
});

rutasAuth.post("/login", async (req, res) => {
    const correo = String(req.body?.correo ?? "").trim().toLowerCase();
    const contrasena = String(req.body?.contrasena ?? "");

    const { rows } = await pool.query(
        "SELECT id, nombre, correo, contrasena FROM usuarios WHERE correo = $1",
        [correo]
    );
    const encontrado = rows[0];
    if (!encontrado || !(await bcrypt.compare(contrasena, encontrado.contrasena))) {
        return res.status(401).json({ error: "Correo o contraseña incorrectos" });
    }

    const usuario = { id: encontrado.id, nombre: encontrado.nombre, correo: encontrado.correo };
    res.json({ token: firmarToken(usuario), usuario });
});
