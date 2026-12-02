# Parche

Plataforma web para restaurantes y cafeterías de Medellín: pedido a la mesa por QR o NFC, cuenta dividida por persona, pantalla de cocina en tiempo real, panel del dueño, registro de clientes, reactivación por WhatsApp y reportes con preguntas en lenguaje natural.

> **Datos de demostración.** El negocio que trae el proyecto, **Café La Ceiba**, es ficticio. Sus mesas, productos y precios son simulados y la API lo marca con `"demo": true`.

## Estado

El proyecto se construye por fases. Fase actual: **1. Pedido a la mesa (MVP)**. La fase 0 cerró con la etiqueta `v0.1`.

| Fase | Qué incluye | Versión |
| --- | --- | --- |
| 0. Base | Monorepo, backend y web compilando, PostgreSQL con Flyway, menú de Café La Ceiba, CI | v0.1 |
| **1. Pedido a la mesa (MVP)** | Menú por QR, carrito por persona, cocina en tiempo real, llamar al mesero, cuenta dividida con QR de Bre-B, login del personal | v0.2 |
| 2. Panel del dueño | CRUD de menú, mesas, QR imprimibles en PDF, usuarios y roles | v0.3 |
| 3. Clientes y reactivación | Registro por código de WhatsApp, consentimiento, regla de 21 días, mensajes | v0.4 |
| 4. Reportes e IA | Historial simulado, panel de ventas, reporte semanal, preguntas a los datos | v0.5 |
| 5. Demo pública | Despliegue, modo demo, video, README final | v1.0 |

## Stack

| Parte | Tecnología |
| --- | --- |
| Backend | Java 21, Spring Boot 4.2 (Web MVC, Data JPA, Validation), Maven |
| Base de datos | PostgreSQL 18; el esquema se maneja solo con migraciones de Flyway (`ddl-auto=validate`) |
| Web | Next.js 16 con TypeScript, App Router, Tailwind CSS 4 e íconos de Lucide |
| Pruebas | JUnit 5 y Testcontainers con PostgreSQL real |
| CI | GitHub Actions |
| Local | PostgreSQL con Docker Compose |

Llegan en fases siguientes: Spring Security con JWT y WebSocket/STOMP (fase 1), y Spring AI con Gemini (fase 4).

## Estructura

```
parche/
├── backend/                 Spring Boot (paquete com.sant1sz.parche)
│   └── src/main/
│       ├── java/.../        controller, dto, exception, model, repository, service
│       └── resources/db/
│           ├── migration/   esquema: V1__esquema_inicial.sql, ...
│           └── demo/        datos simulados: R__demo_cafe_la_ceiba.sql (solo perfil demo)
├── docs/diseno/             sistema de diseño: reglas y tokens (fuente de verdad visual)
├── web/                     Next.js
├── docker-compose.yml       PostgreSQL local
├── .github/workflows/ci.yml
└── .env.example
```

## Cómo correrlo localmente

### Requisitos

- Java 21 (no hace falta instalar Maven: el proyecto trae el wrapper `mvnw`)
- Node.js 26 LTS
- Docker Desktop, abierto
- Git

### 1. Variables de entorno

Copia `.env.example` como `.env` en la raíz y cambia las contraseñas. El archivo `.env` no se sube al repositorio.

```powershell
Copy-Item .env.example .env
```

Docker Compose y el backend leen el mismo `.env`: el backend arma la conexión con `POSTGRES_PORT`, `POSTGRES_DB`, `POSTGRES_USER` y `POSTGRES_PASSWORD`, así que cada valor se define una sola vez. Por defecto, `SPRING_PROFILES_ACTIVE=demo` carga los datos de Café La Ceiba.

Para conectarte a otra base en lugar de la de Docker Compose, define `DB_URL`, `DB_USERNAME` y `DB_PASSWORD`; si existen, tienen prioridad.

### 2. Base de datos

```powershell
docker compose up -d
```

Levanta PostgreSQL 18 con un volumen persistente, en el puerto `POSTGRES_PORT` (5432 por defecto). Si ese puerto ya está ocupado, por ejemplo por un PostgreSQL instalado en Windows, cambia `POSTGRES_PORT` en `.env` (a 5433, por ejemplo); el backend usa el mismo valor.

### 3. Backend

```powershell
cd backend
.\mvnw.cmd spring-boot:run
```

En macOS o Linux: `./mvnw spring-boot:run`. Al arrancar, Flyway aplica las migraciones y, con el perfil `demo`, los datos de ejemplo. La API queda en `http://localhost:8080`.

Si no quieres usar Docker Compose, `TestParcheApplication` (en `src/test`) arranca el backend con un PostgreSQL de Testcontainers:

```powershell
.\mvnw.cmd spring-boot:test-run "-Dspring-boot.run.profiles=demo"
```

### 4. Web

```powershell
cd web
npm install
npm run dev
```

La web queda en `http://localhost:3000`. El sistema de diseño se ve en `http://localhost:3000/diseno`.

## Diseño

La identidad visual vive en [`docs/diseno/`](docs/diseno/): [`sistema-de-diseno.md`](docs/diseno/sistema-de-diseno.md) tiene las reglas (voz, temas, color, tipografía, patrones) y [`tokens.json`](docs/diseno/tokens.json), los valores.

- La web no escribe colores, fuentes ni radios a mano. `npm run tokens` genera `web/app/tokens.css` y `web/lib/tokens.ts` desde `tokens.json`; corre solo antes de `npm run dev` y `npm run build`, y el CI falla si los archivos generados no coinciden.
- Hay dos temas con los mismos nombres de token: **Noche** (por defecto) y **Día**. Se eligen con `data-theme="noche"` o `data-theme="dia"`.
- En Tailwind los tokens se usan con su nombre: `bg-ground`, `text-ink-muted`, `bg-accent text-on-accent`, `rounded-lg`, `text-display`, `text-small`. La paleta, las fuentes, los radios y las sombras por defecto de Tailwind están desactivados, así que una clase como `bg-red-500` no genera nada.
- `npm run lint` rechaza en los `.tsx` los colores fijos (hex, `rgb()`, `oklch()`...), las clases con valores arbitrarios de color, fuente o radio (`bg-[#fff]`, `text-[13px]`, `rounded-[10px]`...) y los `style` con esas propiedades si no usan `var(--token)`.
- El espaciado usa la escala de Tailwind, que coincide con los tokens: `space-5` (20 px) es `p-5`.
- La página [`/diseno`](web/app/diseno/page.tsx) muestra el menú en los dos temas, cada color con su contraste, la escala tipográfica, los espacios y los radios.

Para cambiar un color, edita `tokens.json` (y el documento si cambia una regla) y corre `npm run tokens` dentro de `web/`.

## API

Todas las rutas llevan el prefijo `/api` y devuelven JSON. Los montos van en pesos colombianos, como enteros.

### `GET /api/negocios/{id}/menu`

Devuelve las categorías activas del negocio, en orden, con sus productos disponibles. Las categorías que no tienen productos disponibles no aparecen.

```powershell
curl.exe http://localhost:8080/api/negocios/1/menu
```

```json
{
  "negocio": { "id": 1, "nombre": "Café La Ceiba", "barrio": "Laureles", "ciudad": "Medellín", "demo": true },
  "categorias": [
    {
      "id": 1,
      "nombre": "Desayunos",
      "productos": [
        { "id": 1, "nombre": "Calentado paisa", "descripcion": "Frijoles y arroz calentados, huevo frito, chorizo, arepa y quesito", "precio": 18000 }
      ]
    }
  ]
}
```

En una base nueva, Café La Ceiba tiene el id 1.

### `GET /api/mesas/{token}`

Resuelve el token del QR o NFC de una mesa y devuelve el negocio y el número de la mesa. En la fase 1 lo va a usar el QR.

```powershell
curl.exe http://localhost:8080/api/mesas/hGo0Aj_ObuejR_d4UPJumA
```

```json
{ "negocio": { "id": 1, "nombre": "Café La Ceiba", "barrio": "Laureles", "ciudad": "Medellín", "demo": true }, "numero": 1 }
```

Los tokens de las 12 mesas de la demo están en [`R__demo_cafe_la_ceiba.sql`](backend/src/main/resources/db/demo/R__demo_cafe_la_ceiba.sql).

### Errores

Todos los errores usan el mismo cuerpo ([RFC 9457](https://www.rfc-editor.org/rfc/rfc9457), `application/problem+json`), con textos en español:

```json
{
  "title": "Solicitud inválida",
  "status": 400,
  "detail": "Algunos datos de la solicitud no son válidos.",
  "instance": "/api/negocios/abc/menu",
  "codigo": "VALIDACION",
  "marcaTiempo": "2026-11-26T22:26:56.838Z",
  "errores": [{ "campo": "id", "mensaje": "Debe ser un número entero." }]
}
```

`codigo` es estable y sirve para que el cliente decida qué hacer: `RECURSO_NO_ENCONTRADO`, `VALIDACION`, `METODO_NO_PERMITIDO`, `ERROR_INTERNO`, etc. `errores` solo aparece en los errores de validación.

## Base de datos y datos de ejemplo

- El esquema se define **solo** con migraciones versionadas en `db/migration` (`V{n}__descripcion.sql`). Las migraciones ya aplicadas no se editan.

### Modelo de datos

| Migración | Tablas |
| --- | --- |
| `V1__esquema_inicial.sql` | `negocio`, `usuario`, `mesa`, `categoria`, `producto` |
| `V2__pedido_a_la_mesa.sql` | `sesion_mesa`, `comensal`, `pedido`, `item_pedido`, `pago`, `pago_comensal`, `qr_pago`; tema y datos de Bre-B en `negocio` |

- **Ningún dato mezcla negocios ni mesas.** Las llaves foráneas son compuestas: un ítem solo puede apuntar a un producto de su negocio, a un comensal de su misma sesión y a un pedido de ese mismo comensal.
- **Una sesión por mesa.** Es la visita de un grupo, y cada mesa tiene a lo sumo una sesión sin cerrar.
- **Comensales anónimos.** Cada persona de la mesa es anónima en la fase 1: su navegador guarda un token, y en la base solo queda el hash SHA-256. Su `orden` (1, 2, 3...) define su color.
- **Carrito y pedidos.** Los ítems sin `id_pedido` son el carrito, que la mesa ve en vivo. Al enviarlos a la cocina se agrupan en un `pedido`, y cada ítem guarda el nombre y el precio de ese momento.
- **Pagos.** Un pago lo hace un comensal y puede cubrir a uno o varios (`pago_comensal`): cada uno paga lo suyo, uno paga lo de otro o uno paga la mesa. Ningún comensal puede quedar cubierto por dos pagos, y la mesa queda pagada cuando todo comensal con consumo mayor que cero está cubierto (quien no pidió nada no necesita pago). La propina es voluntaria y va aparte.
- **Bre-B.** El negocio escribe su llave y sube la imagen del QR que le dio su banco (`qr_pago`: PNG, JPEG o WebP de hasta 1 MB). Café La Ceiba, al ser demo, no tiene ninguno de los dos.

Las decisiones pendientes para los próximos bloques están en [`docs/pendientes.md`](docs/pendientes.md).

### Datos de ejemplo

- Los datos simulados de Café La Ceiba viven aparte, en `db/demo/R__demo_cafe_la_ceiba.sql`. Es una migración repetible de Flyway que se carga solo con el perfil `demo`.
- Flyway la vuelve a ejecutar entera cada vez que cambia el archivo. Sus `INSERT` usan `ON CONFLICT DO NOTHING` por nombre (o por número y token, en las mesas), así que no duplica lo que sigue igual en la base. Pero si renombraste o borraste desde la aplicación un producto, una categoría o una mesa, **editar el archivo vuelve a insertar la fila original**, y los productos de una categoría renombrada dejan de insertarse.
- Para volver a la demo original, reinicia la base local (borra todos sus datos):

  ```powershell
  docker compose down -v
  docker compose up -d
  ```

- Sin el perfil `demo`, una base nueva queda con el esquema vacío. Una base que ya cargó la demo también arranca sin el perfil (Flyway ignora la migración repetible que no encuentra) y conserva los datos que tenía.

## Pruebas

```powershell
cd backend
.\mvnw.cmd verify
```

Son pruebas de integración contra un PostgreSQL 18 real en Testcontainers, así que Docker tiene que estar corriendo. Cubren los dos endpoints (éxito, 404, validaciones, negocios y mesas inactivos, aislamiento entre negocios), el cuerpo de error uniforme, el resultado de las migraciones, las restricciones del modelo de pedidos (una sesión por mesa, nada mezclado entre negocios ni mesas, límites del QR) y los pagos que cubren a uno o varios comensales.

Para la web:

```powershell
cd web
npm run lint
npm run build
```

## CI

[`.github/workflows/ci.yml`](.github/workflows/ci.yml) corre en cada pull request y en cada push a `main`, con dos jobs: el backend (`./mvnw verify`, con Testcontainers) y la web (`npm ci`, verificación de tokens, lint y build).

## Licencia

Código bajo la [licencia MIT](LICENSE). © 2026 Santiago Sánchez Ramírez.
