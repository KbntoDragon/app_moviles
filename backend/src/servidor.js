import express from "express";
import { crearTablas } from "./db.js";
import { rutasAuth } from "./rutas/auth.js";
import { rutasTickets } from "./rutas/tickets.js";
import { rutasDocumentos } from "./rutas/documentos.js";

if (!process.env.DATABASE_URL || !process.env.JWT_SECRET) {
    console.error("Falta DATABASE_URL o JWT_SECRET. Copia .env.example a .env y completa los datos de Neon.");
    process.exit(1);
}

const app = express();
app.use(express.json());

app.get("/", (req, res) => res.json({ mensaje: "API Sistema de Tickets funcionando" }));
app.use("/api/auth", rutasAuth);
app.use("/api/tickets", rutasTickets);
app.use("/api/documentos", rutasDocumentos);

app.use((req, res) => res.status(404).json({ error: "Ruta no encontrada" }));
app.use((error, req, res, next) => {
    console.error(error);
    res.status(error.status ?? 500).json({ error: "Error del servidor" });
});

await crearTablas();

const puerto = Number(process.env.PORT ?? 3000);
app.listen(puerto, "0.0.0.0", () => {
    console.log(`API lista en http://localhost:${puerto}`);
});
