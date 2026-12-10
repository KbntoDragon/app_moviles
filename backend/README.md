# API Sistema de Tickets

Servidor Node.js + Express que conecta la app Android con la base de datos PostgreSQL en **Neon**.

```
App Android  --HTTP-->  API (este servidor)  -->  Neon (PostgreSQL)
```

## 1. Crear la base de datos en Neon

1. Entra a <https://console.neon.tech> y crea un proyecto (por ejemplo `sistema-ticket`).
2. En **Connect** copia la *connection string*. Se ve así:
   `postgresql://usuario:contraseña@ep-xxxx.region.aws.neon.tech/neondb?sslmode=verify-full`

Las tablas se crean solas la primera vez que arranca el servidor (ver `schema.sql`).
También puedes pegar `schema.sql` en el **SQL Editor** de Neon para crearlas a mano.

## 2. Configurar el servidor

En esta carpeta (`backend/`):

1. Copia `.env.example` a un archivo nuevo llamado `.env`.
2. Pega tu connection string en `DATABASE_URL`.
3. Cambia `JWT_SECRET` por un texto largo cualquiera.

El archivo `.env` no se sube a GitHub (está en `.gitignore`).

## 3. Ejecutar

```bash
npm install
npm run dev
```

Debe aparecer `API lista en http://localhost:3000`.

## 4. Conectar la app

- **Emulador:** no hay que hacer nada; la app usa `http://10.0.2.2:3000/api/` (así ve el emulador al PC).
- **Teléfono o tablet:** conéctalo a la misma red wifi que el PC y agrega en `local.properties`
  (raíz del proyecto Android):

  ```
  api.url=http://IP_DE_TU_PC:3000/api/
  ```

  La IP se ve con `ipconfig` (Dirección IPv4). Si no conecta, permite Node.js en el Firewall de Windows.

## Endpoints

| Método | Ruta | Qué hace |
|---|---|---|
| POST | `/api/auth/registro` | Crea un usuario (la contraseña se guarda cifrada con bcrypt) |
| POST | `/api/auth/login` | Inicia sesión y devuelve un token JWT |
| GET | `/api/tickets` | Tickets del usuario |
| POST | `/api/tickets` | Crea un ticket. Si llega un `idCliente` repetido (la app lo reenvió tras perder la conexión), devuelve el ticket existente en vez de duplicarlo |
| GET | `/api/tickets/:id` | Detalle de un ticket |
| PUT | `/api/tickets/:id/estado` | Cambia el estado |
| DELETE | `/api/tickets/:id` | Elimina un ticket (sus documentos se conservan) |
| GET | `/api/documentos?ticketId=` | Documentos del usuario (o de un ticket) |
| POST | `/api/documentos` | Registra un documento |
| GET | `/api/documentos/:id` | Datos de un documento |
| DELETE | `/api/documentos/:id` | Elimina un documento |

Todas las rutas de tickets y documentos piden el token en el encabezado
`Authorization: Bearer <token>`, y cada usuario solo ve sus propios datos.
