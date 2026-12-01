import jwt from "jsonwebtoken";

export function firmarToken(usuario) {
    return jwt.sign(
        { id: usuario.id, nombre: usuario.nombre, correo: usuario.correo },
        process.env.JWT_SECRET,
        { expiresIn: "7d" }
    );
}

export function requiereSesion(req, res, next) {
    const [tipo, token] = (req.headers.authorization ?? "").split(" ");
    if (tipo !== "Bearer" || !token) {
        return res.status(401).json({ error: "Debes iniciar sesión" });
    }
    try {
        req.usuario = jwt.verify(token, process.env.JWT_SECRET);
        next();
    } catch {
        res.status(401).json({ error: "La sesión expiró, vuelve a iniciar sesión" });
    }
}

export function leerId(valor) {
    const id = Number(valor);
    return Number.isInteger(id) && id > 0 ? id : null;
}
