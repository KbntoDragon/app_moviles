import pg from "pg";
import { readFile } from "node:fs/promises";

pg.types.setTypeParser(pg.types.builtins.INT8, Number);

export const pool = new pg.Pool({ connectionString: process.env.DATABASE_URL });

export async function crearTablas() {
    const esquema = await readFile(new URL("../schema.sql", import.meta.url), "utf8");
    await pool.query(esquema);
}
