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
| Backend | Java 21, Spring Boot 4.2 (Web MVC, Data JPA, Validation, Security con JWT), Maven |
| Base de datos | PostgreSQL 18; el esquema se maneja solo con migraciones de Flyway (`ddl-auto=validate`) |
| Web | Next.js 16 con TypeScript, App Router, Tailwind CSS 4 e íconos de Lucide |
| Tiempo real | Server-Sent Events: `SseEmitter` de Spring Web MVC y `EventSource` del navegador, sin dependencias extra. Los eventos solo avisan; la web recarga con los GET de siempre |
| Pruebas | JUnit 5 y Testcontainers con PostgreSQL real |
| CI | GitHub Actions |
| Local | PostgreSQL con Docker Compose |

Llega en una fase siguiente: Spring AI con Gemini (fase 4).

El tiempo real usa SSE y no WebSocket/STOMP, como se pensó al principio. Todo el tráfico va del servidor a la web (los cambios ya van por la API REST). SSE es una petición HTTP normal: pasa por el rewrite de Next y por un proxy sin configuración especial, y usa las mismas cookies y filtros de seguridad que cualquier GET.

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

Además necesitas, para la sesión del personal:

- `JWT_SECRETO`: una clave aleatoria de 32 bytes en Base64. Sin ella el backend no arranca. En PowerShell:

  ```powershell
  $b = New-Object byte[] 32; [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($b); [Convert]::ToBase64String($b)
  ```

- `COOKIE_SEGURA=false` en local, porque sin HTTPS el navegador no guarda una cookie `Secure`.
- `DEMO_CONTRASENA_PERSONAL`: la contraseña del personal de la demo, de al menos 10 caracteres. Sin ella no se crean esos usuarios.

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

La web queda en `http://localhost:3000`. El sistema de diseño se ve en `http://localhost:3000/diseno` y el ingreso del personal en `http://localhost:3000/personal/ingresar`.

La web reenvía `/api/*` al backend (`http://localhost:8080` por defecto). Si el backend está en otra dirección, crea `web/.env.local` con `API_URL=...`: Next lee las variables de su propia carpeta.

Para probar desde el celular en la misma red Wi-Fi, abre la web con la IP del computador (en PowerShell, `ipconfig`, "Dirección IPv4"), por ejemplo `http://192.168.1.3:3000/m/...`. Antes agrega esa IP a `web/.env.local` con `DEV_ORIGENES=192.168.1.3` (varias, separadas por comas) y reinicia `npm run dev`. Sin esto, Next bloquea en desarrollo los recursos pedidos desde otro host y la página se queda en "Cargando…". Si el celular no conecta, revisa que el Firewall de Windows permita Node.js en redes privadas.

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

### `POST /api/auth/ingresar`, `GET /api/auth/yo` y `POST /api/auth/salir`

Sesión del personal. `ingresar` recibe `{ "correo", "contrasena" }`. Responde con el usuario y su negocio, más la cookie de sesión; el token nunca va en el cuerpo. `yo` devuelve el usuario de la sesión actual, o `401`. `salir` borra la cookie.

```json
{
  "id": 2,
  "nombre": "Andrés Gómez",
  "correo": "mesero@cafelaceiba.example",
  "rol": "MESERO",
  "negocio": { "id": 1, "nombre": "Café La Ceiba", "barrio": "Laureles", "ciudad": "Medellín", "demo": true, "tema": "noche" }
}
```

### Mesa y comensales

El QR de cada mesa abre `/m/{token}` en la web.

| Endpoint | Acceso | Qué hace |
| --- | --- | --- |
| `GET /api/mesas/{token}` | Público | Negocio, número de mesa y si la cuenta ya se pidió. No dice quién está en la mesa. |
| `POST /api/mesas/{token}/comensales` | Público | Entra a la mesa con `{ "nombre" }`: se une a la sesión vigente o abre una nueva. Deja el token del comensal en la cookie `parche_comensal`. |
| `GET /api/comensal/yo` | Cookie del comensal | Su mesa, él mismo (con `confirmado`) y quienes están con él. Sirve para recuperar el lugar al volver. |
| `POST /api/comensal/salir` | Público | Borra la cookie en ese navegador ("No soy yo"). |
| `GET /api/personal/mesas` | Mesero o dueño | Mesas abiertas de su negocio, con sus comensales (y lo que ya pidió cada uno, `totalPedido`), los pedidos que están en la cocina (`pedidos`, con estado, quién lo pidió y sus líneas) y si llevan más de 2 horas sin actividad. |
| `POST /api/personal/pedidos/{id}/entregado` | Mesero o dueño | Un pedido listo llegó a la mesa. Responde la mesa actualizada. |
| `POST /api/personal/pedidos/{id}/cancelar` | Mesero o dueño | Cancela un pedido que todavía no está listo; la cocina lo ve hasta "Entendido". Con la mesa ya cerrada responde 409 (`MESA_CERRADA`). Responde la mesa actualizada. |
| `POST /api/personal/sesiones/{id}/confirmar` | Mesero o dueño | Confirma a los comensales indicados en `{ "comensales": [...], "revisado" }`. En una mesa con más de 2 horas sin actividad y algo pendiente responde 409 (`PENDIENTES_DE_ANTES`) con `idSesion`, `sinPagar`, `pagosPorConfirmar` y `pedidosSinEntregar`; con `"revisado": true` ("Es el mismo grupo") confirma igual. |
| `POST /api/personal/sesiones/{id}/comensales/{idComensal}/retirar` | Mesero o dueño | "No está en la mesa": su cookie deja de valer y su carrito sin enviar se descarta. Sus pedidos siguen si ya estaba confirmado; si no, se cancelan. Lleva lo que vio el mesero en el aviso, `{ "totalPedido", "totalCarrito", "confirmado" }`: si cambió, responde 409 (`MONTO_DESACTUALIZADO`) y no quita a nadie. Quitar a alguien que ya no está responde la mesa como está. |
| `POST /api/personal/sesiones/{id}/cerrar` | Mesero o dueño | Cierra la mesa. Con consumo sin pagar, pagos por confirmar o pedidos sin entregar responde 409 (`CIERRE_CON_PENDIENTES`) con `sinPagar`, `pagosPorConfirmar` y `pedidosSinEntregar`; `{ "forzar": true }` la cierra igual. |

### Modo mesero

| Endpoint | Acceso | Qué hace |
| --- | --- | --- |
| `GET /api/personal/mesas/todas` | Mesero o dueño | Las mesas activas del negocio por número, con `libre` (se puede abrir), `idSesion` y `pendientesDeAntes`. |
| `POST /api/personal/mesas/{idMesa}/abrir` | Mesero o dueño | "Abrir mesa" sin que nadie escanee. 409 `MESA_OCUPADA` si ya tiene una sesión vigente, o `PENDIENTES_DE_ANTES` (con la lista) si esa sesión tiene pendientes de antes. Responde la mesa. |
| `POST /api/personal/sesiones/{id}/comensales` | Mesero o dueño | "Agregar persona" con `{ "nombre" }`: alguien sin celular, que nace confirmado. Responde la mesa. |
| `GET /api/personal/menu` | Mesero o dueño | El menú del negocio, igual al del comensal. |
| `POST /api/personal/sesiones/{id}/comensales/{idComensal}/pedidos` | Mesero o dueño | Pide por esa persona `{ "items": [{ "idProducto", "cantidad", "nota" }], "nuevaParte" }`. Va directo a la cocina, sin pasar por su carrito. Responde 409 si la persona no está confirmada (`SIN_CONFIRMAR`), con la cuenta pedida (`CUENTA_PEDIDA`), con productos agotados (`PRODUCTO_NO_DISPONIBLE`) o si su parte ya está paga (`PARTE_PAGADA`); con `"nuevaParte": true` el pedido va a su parte aparte sin pagar o, si no hay, a una nueva ("Ana (2)"). Con la parte sin pagos, `nuevaParte` no cambia nada. |

### Menú, carrito y pedidos del comensal

Todos con la cookie del comensal. Las respuestas del carrito y de "Pedir" devuelven la mesa actualizada.

| Endpoint | Qué hace |
| --- | --- |
| `GET /api/comensal/menu` | Categorías activas con todos sus productos; los agotados con `disponible: false`. |
| `GET /api/comensal/mesa` | Cada persona con su carrito (precios vigentes) y sus pedidos (estado, `enEspera`), más el total de la mesa. |
| `POST /api/comensal/carrito` | `{ "idProducto", "cantidad", "nota" }`. Si ya hay una línea del mismo producto con la misma nota, suma. |
| `PATCH /api/comensal/carrito/{idItem}` | `{ "cantidad", "nota" }`, solo en el carrito propio. |
| `DELETE /api/comensal/carrito/{idItem}` | Quita una línea del carrito propio. |
| `POST /api/comensal/pedidos` | "Pedir": envía todo el carrito propio como un pedido. Responde 409 con el carrito vacío (`CARRITO_VACIO`), con la cuenta pedida (`CUENTA_PEDIDA`) o con productos que se agotaron (`PRODUCTO_NO_DISPONIBLE`, con la lista `items`). |

### Cuenta y pagos

| Endpoint | Acceso | Qué hace |
| --- | --- | --- |
| `GET /api/comensal/cuenta` | Cookie del comensal | La parte de cada persona (lo consumido, con sus líneas), quién la cubrió y si el mesero ya lo confirmó, los totales de la mesa y cómo pagar por Bre-B (`breb`, o `null`). |
| `POST /api/comensal/cuenta/pedir` | Cookie del comensal | "Pedir la cuenta": la mesa deja de pedir hasta que el mesero la reabra. |
| `POST /api/comensal/pagos` | Cookie del comensal | `{ "comensales", "montoVisto", "propina", "metodo" }`: paga esas partes (la propia, la de otros o ambas) y avisa al mesero. 409 `PARTE_YA_PAGADA` si alguien ya cubrió una, 409 `CUENTA_DESACTUALIZADA` si el monto cambió; la propina va de 0 al 30 % del monto o $10.000. |
| `GET /api/comensal/cuenta/qr` | Cookie del comensal | La imagen del QR de Bre-B del negocio de la mesa. |
| `POST /api/personal/pagos/{id}/confirmar` | Mesero o dueño | El dinero llegó: el pago queda confirmado. |
| `POST /api/personal/pagos/{id}/rechazar` | Mesero o dueño | "No llegó": el pago pasa al historial (V5) y sus partes vuelven a quedar sin pagar. |
| `POST /api/personal/sesiones/{id}/pagos` | Mesero o dueño | El mesero cobra directamente unas partes (efectivo, datáfono o Bre-B): el pago queda confirmado. También en una mesa cerrada con saldo; 409 `SALDO_PERDIDO` si el dueño lo dio por perdido. |
| `GET /api/personal/saldos` | Mesero o dueño | "Saldos pendientes": las mesas cerradas de los últimos 30 días con consumo sin pagar o pagos por confirmar, con su cuenta. |
| `POST /api/personal/sesiones/{id}/saldo/perdido` | Dueño | "Dar por perdido" con `{ "montoVisto" }`: queda quién, cuándo y cuánto. 403 para el mesero; 409 si la mesa sigue abierta (`MESA_ABIERTA`), no tiene saldo (`SIN_SALDO`), tiene pagos por confirmar (`SALDO_CON_PAGOS_POR_CONFIRMAR`) o el monto cambió (`CUENTA_DESACTUALIZADA`). |
| `POST /api/personal/sesiones/{id}/reabrir` | Mesero o dueño | "Reabrir la cuenta": la mesa vuelve a poder pedir. |
| `GET`/`PUT /api/negocio/pagos` | Dueño | La llave de Bre-B y su titular. |
| `GET`/`PUT`/`DELETE /api/negocio/pagos/qr` | Dueño | La imagen del QR que dio el banco (campo `archivo`): PNG, JPEG o WebP de hasta 1 MB, reconocida por sus bytes. |

### Wi-Fi para clientes

Todas las respuestas que llevan la clave van con `Cache-Control: no-store`. Ningún endpoint público la lleva, y los errores y registros nunca la repiten.

| Endpoint | Acceso | Qué hace |
| --- | --- | --- |
| `GET`/`PUT`/`DELETE /api/negocio/wifi` | Dueño | La red (hasta 32 bytes, tal cual, con sus espacios) y la clave `{ "red", "clave" }`: de 8 a 63 caracteres ASCII, o vacía para una red abierta. |
| `GET /api/personal/wifi` | Todo el personal | La red, la clave y `qr`: los módulos del código QR (filas de "1" y "0", generados con ZXing). 404 si el negocio no tiene. |
| `GET /api/comensal/wifi` | Cookie del comensal | Lo mismo, solo para quien ya está confirmado (409 `SIN_CONFIRMAR`). `GET /api/comensal/yo` dice si hay Wi-Fi (`hayWifi`), sin la red ni la clave. |

### Llamar al mesero

| Endpoint | Acceso | Qué hace |
| --- | --- | --- |
| `POST /api/comensal/llamados` | Cookie del comensal | `{ "motivo" }` opcional (`PREGUNTA`, `CUBIERTOS`, `OTRO`): llama al mesero. Con un llamado activo no crea otro. 409 `LLAMADO_RECIENTE` antes de 30 s desde que la persona canceló uno; 409 `LLAMADOS_POR_CONFIRMAR` si se pasa el límite de quienes no están confirmados. Responde la mesa con `miLlamado`. |
| `POST /api/comensal/llamados/cancelar` | Cookie del comensal | "Ya no lo necesito". |
| `POST /api/comensal/llamados/recordar` | Cookie del comensal | "Recordar al mesero": vuelve a sonar. 409 `RECORDAR_PRONTO` antes de 3 minutos desde el último aviso, 409 `LLAMADO_EN_CAMINO` si alguien ya dijo "Voy". |
| `POST /api/personal/llamados/{id}/voy` | Mesero o dueño | "Voy": los demás ven quién va. 409 `LLAMADO_EN_CAMINO` si ya va otro. |
| `POST /api/personal/llamados/{id}/atendido` | Mesero o dueño | "Atendido", con o sin "Voy" antes. |

Los llamados activos llegan con las mesas (`GET /api/personal/mesas`, campo `llamados`), y el del comensal con su mesa (`GET /api/comensal/mesa`, campos `miLlamado` y `segundosParaLlamar`).

### Notificaciones push

Para el mesero, la cocina y el dueño. Ver la sección [Notificaciones push](#notificaciones-push-1).

| Endpoint | Qué hace |
| --- | --- |
| `GET /api/personal/push/clave` | `{ "clavePublica" }`: la clave VAPID para suscribirse, o `null` si el servidor no tiene push configurado. |
| `PUT /api/personal/push` | La suscripción del navegador (`{ "endpoint", "keys": { "p256dh", "auth" } }`, lo que da `PushSubscription.toJSON()`): activa o renueva las notificaciones en ese dispositivo (204). 400 si el servicio de push no está en la lista permitida o las claves no son válidas; 409 `PUSH_SIN_CONFIGURAR` sin claves en el servidor. |
| `DELETE /api/personal/push` | `{ "endpoint" }`: las desactiva en ese dispositivo (204). Solo borra las de la misma persona. |
| `POST /api/personal/push/prueba` | `{ "endpoint" }`: "Probar", una notificación a ese dispositivo (204; el envío sigue aparte). 409 `SIN_NOTIFICACIONES` si ese dispositivo no las tiene activas. |

### Cocina

Para el rol cocina y el dueño. Cada acción responde la pantalla actualizada; si el pedido ya cambió en otra pantalla, 409 (`ESTADO_DESACTUALIZADO`). Un pedido de un comensal sin confirmar no existe para la cocina (404).

| Endpoint | Qué hace |
| --- | --- |
| `GET /api/cocina/pedidos` | Por preparar, agrupado por mesa (`mesas`, la que espera hace más tiempo primero), y listos para llevar (`listos`). Cada pedido trae su estado, desde cuándo lo ve la cocina (`visibleDesde`), si está cancelado y sus líneas: cantidad, producto y nota. Sin nombres ni montos. |
| `POST /api/cocina/pedidos/{id}/empezar` | Nuevo → Preparando. |
| `POST /api/cocina/pedidos/{id}/listo` | Preparando → Listo, o directo desde Nuevo ("Ya está listo"), pasando por Preparando en la misma transacción. |
| `POST /api/cocina/pedidos/{id}/entregado` | Listo → Entregado, cuando la cocina entrega directo. |
| `POST /api/cocina/pedidos/{id}/cancelacion-vista` | "Entendido": un pedido cancelado sale de la pantalla. |

### Tiempo real

Tres conexiones de Server-Sent Events (`text/event-stream`). Ver la sección [Tiempo real](#tiempo-real-1).

| Endpoint | Quién | Eventos |
| --- | --- | --- |
| `GET /api/comensal/eventos` | Comensal (cookie del comensal) | `mesa`: cambió algo en su mesa. `fin`: su lugar o la mesa terminó. |
| `GET /api/personal/eventos` | Mesero o dueño | `mesas` con `{ "idSesion" }`: cambió una mesa de su negocio. `reconectar`: abrir otra conexión ya (a la mitad de la vida de la sesión). `fin`: la sesión ya no vale. |
| `GET /api/cocina/eventos` | Cocina o dueño | `pedidos`: cambió lo que ve la cocina (un pedido se volvió visible, cambió de estado o se canceló). `reconectar` y `fin`, como el personal. |

Todas envían `conectada` al abrir y un comentario vacío cada 20 s. Sin sesión válida responden 401; con un rol que no corresponde, 403; con el servidor lleno, 429 (`DEMASIADAS_CONEXIONES`, con `Retry-After`). Cada comensal puede tener 5 conexiones y cada persona del personal 10; una más reemplaza a la más vieja, porque una pestaña recargada o que vuelve del segundo plano deja conexiones muertas que el servidor solo descubre en el siguiente latido.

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

## Personal y sesión

El personal (dueño, mesero y cocina) ingresa con correo y contraseña en `/personal/ingresar`.

- **Sesión.** Un JWT firmado con HS256 viaja en la cookie `parche_sesion`, que es `HttpOnly` (el JavaScript de la página no la puede leer), `SameSite=Lax` y `Secure` fuera de desarrollo local. El backend también acepta `Authorization: Bearer`.
- **Mismo origen.** El navegador habla solo con la web: `/api/*` se reenvía al backend, así que no hace falta CORS.
- **Revocación inmediata.** En cada petición se vuelve a leer el usuario. Si lo desactivan, su sesión deja de valer en el acto, y si le cambian el rol, se usa el nuevo.
- **Renovación deslizante.** El token dura `JWT_DURACION` (12 horas por defecto). Cuando pasa la mitad de su vida, la respuesta trae una cookie nueva. Si no se usa durante toda la duración, vence.
- **CSRF.** Con `SameSite=Lax` el navegador no envía la cookie en peticiones que cambian datos iniciadas desde otro sitio. Por eso ningún `GET` de la API cambia datos, y una prueba obliga a revisar cada `GET` nuevo.
- **Contraseñas.** Se guardan con BCrypt (`{bcrypt}$2a$...`).
  - Correo inexistente, contraseña incorrecta y usuario inactivo responden igual y tardan lo mismo.
  - En 15 minutos, 5 intentos fallidos con un correo desde una misma IP, 30 con un correo sumando todas las IP o 20 desde una misma IP responden `429` con `Retry-After`. Así, quien adivina desde un lugar no bloquea a la persona real, que ingresa desde otro.
  - El límite por IP solo cuenta IP públicas: ver [`docs/pendientes.md`](docs/pendientes.md) (fase 5).
- **Permisos.** Lo público es el menú, la mesa por token, ingresar y salir; lo demás exige sesión. Los permisos por rol se ponen con `@PreAuthorize` en cada endpoint.

### Personal de la demo

Con el perfil `demo` y `DEMO_CONTRASENA_PERSONAL` definida, al arrancar se crean tres personas ficticias de Café La Ceiba, todas con esa contraseña:

| Correo | Rol |
| --- | --- |
| `dueno@cafelaceiba.example` | Dueño (Laura Restrepo) |
| `mesero@cafelaceiba.example` | Mesero (Andrés Gómez) |
| `cocina@cafelaceiba.example` | Cocina (Camila Arango) |

Ninguna contraseña ni hash está en el repositorio. Si cambias la variable, el siguiente arranque actualiza el hash.

## Sesión de mesa

- **Entrar.** Al escanear el QR, la persona escribe su nombre y entra a la sesión vigente de la mesa, o abre una nueva.
  - Si dos personas escanean a la vez, la fila de la mesa se bloquea, así que no se abren dos sesiones ni se repite el orden de llegada.
  - Máximo 20 personas por mesa, y como mucho 10 esperando confirmación a la vez.
  - El mesero confirma, quita y cierra con el mismo bloqueo de la fila de la mesa, así que esas acciones y los ingresos no se pisan entre sí.
- **Recuperar el lugar.** El token del comensal vive en una cookie `httpOnly` de 12 horas: cerrar el navegador o cambiar de pestaña no lo saca de la mesa. En otro celular entra como alguien nuevo.
- **Pedidos hechos desde fuera con una foto del QR.**
  - Cada comensal nace **sin confirmar**, y sus pedidos no llegarán a la cocina hasta que un mesero confirme, en `/personal/mesas`, que está en la mesa.
  - El mesero confirma a quienes ve en pantalla. Quien llegue después queda por confirmar.
  - Si alguien no está en la mesa, el mesero lo quita y su cookie deja de valer de inmediato.
- **Sesiones abandonadas.** Una sesión sin ningún comensal confirmado y 30 minutos sin actividad, o con alguno confirmado y 3 horas sin actividad, queda abandonada, **salvo que tenga plata pendiente**: consumo sin pagar o pagos por confirmar. Una mesa así nunca se cierra sola; la cierra el mesero con la lista de pendientes. Los pedidos sin entregar no la detienen si ya están pagados (si nadie tocó "Entregado", la mesa no queda abierta para siempre); siguen en la lista del mesero al cerrar.
  - Se evalúa con el mismo criterio (`InactividadService`) en cada petición del comensal, en el latido del tiempo real, en la vista del mesero y al escanear. Los pendientes solo se consultan cuando ya pasó el tiempo.
  - Cuando alguien escanea una mesa abandonada, la sesión se cierra (`INACTIVIDAD`) y se abre una nueva. Quien estaba en ella ve "Esta mesa estuvo mucho tiempo sin actividad" y puede volver a entrar.
  - Actividad es lo que cambia algo en la mesa: una confirmación o retiro del mesero, y lo que hace alguien confirmado (un cambio en su carrito, un pedido, un pago o un llamado). Mirar el menú, recargar o entrar a la mesa no cuenta: así, ingresos repetidos con una foto del QR no la mantienen abierta, y un grupo nuevo que escanea una mesa quieta no borra la marca de "revisar" antes de que el mesero vea los pendientes de antes.
  - El mesero no ve las sesiones abandonadas.
  - En `/personal/mesas` se marcan las mesas con más de 2 horas sin actividad: entre ellas, las que siguen abiertas por tener algo pendiente.
- **Cuenta pedida.** Con la cuenta pedida se puede entrar a la mesa (por ejemplo, para ver la parte propia) pero no pedir más.

## Menú y carrito

- **El menú.** Es una sola lista con una sección por categoría. Los chips de categoría quedan fijos arriba al hacer scroll. Los productos agotados se ven en `ink-muted` con "Agotado", sin botón.
- **El carrito de cada persona** vive en el servidor. Cada una edita solo el suyo, y la mesa ve lo de todos: en el menú, con los avatares de quienes eligieron o pidieron cada producto, y en "La mesa", con lo que cada uno está eligiendo y lo que ya pidió.
- **Notas.** Cada línea puede llevar una nota de hasta 140 caracteres ("sin cebolla"). El mismo producto con otra nota es otra línea. Mientras está en el carrito se ve el precio vigente, y al pedir quedan fijos el nombre y el precio.
- **"Pedir"** envía todo el carrito propio a la cocina. "Pagar mi parte" queda para la cuenta (bloque 9).
  - Si un producto se agotó mientras estaba en el carrito, no se envía nada hasta quitarlo.
  - Dos toques seguidos en "Pedir" crean un solo pedido, porque se bloquea la fila de la mesa.
- **Pedidos retenidos.** El pedido de un comensal sin confirmar se guarda, pero la cocina no lo ve hasta que el mesero lo confirme. El cliente lo ve como "Esperando al mesero", y el mesero, como "1 pedido espera tu confirmación". Si el mesero quita a alguien sin confirmar, sus pedidos retenidos se cancelan. Si ya estaba confirmado, sus pedidos siguen: la cocina los ve, cuentan en el total de la mesa y en "La mesa" sale como "Ya no está en la mesa".
- **Cambios al mismo tiempo.** Agregar, cambiar, quitar y "Pedir" bloquean la fila de la mesa, igual que el mesero al confirmar, quitar o cerrar: un cambio en el carrito no deshace un cierre de mesa ni saca una línea de un pedido ya enviado. Si al cambiar la nota una línea queda igual a otra, se juntan.
- **Actividad.** Los cambios en el carrito y los pedidos mantienen viva la sesión, siempre que el mesero ya haya confirmado a alguien en la mesa.
- **Área segura del iPhone.** La web ocupa toda la pantalla (`viewport-fit=cover`). El contenido respeta el notch y los bordes, y el pie fijo usa `pb-segura`.

## Tiempo real

La mesa y el mesero ven los cambios al instante, con Server-Sent Events: `SseEmitter` en el backend y `EventSource` en la web, sin dependencias extra.

- **Los eventos solo avisan.** No llevan nombres ni montos. Quien los recibe vuelve a pedir lo suyo con los GET de siempre (`/api/comensal/mesa`, `/api/personal/mesas`), que aplican lo que cada uno puede ver. Los avisos seguidos se juntan en una sola recarga.
- **Salen después del commit** (`@TransactionalEventListener`): nunca se avisa de algo que se deshizo, y quien recarga ya ve el cambio.
- **Aislamiento.** La mesa y el negocio de cada conexión salen de la sesión autenticada, nunca de la petición. Un comensal recibe solo lo de su mesa; el personal, solo lo de su negocio.
- **Cortes.** Al quitar a alguien se cierra su conexión, y al cerrar la mesa, las de todos. Cada 20 s un latido revalida todas las conexiones con las mismas reglas de cada petición (lugar vigente, mesa no abandonada, usuario activo con el rol y el negocio de siempre) y corta las que ya no valen.
- **Sesión del personal.** El servidor cierra su conexión a la mitad de la vida del token con el evento `reconectar`. La reconexión pasa por el filtro de renovación y recibe una cookie nueva, como cualquier petición: quien solo mira la pantalla no termina en el ingreso.
- **La base de datos.** Una conexión abierta no ocupa una conexión del pool (`spring.jpa.open-in-view=false`). Solo el latido toma una, un momento, para revalidar a todos con unas pocas consultas en total.
- **Escritura.** Cada conexión tiene su propia cola, que vacía un hilo virtual: una conexión lenta (un celular que perdió la señal) solo se frena a sí misma. Si su cola se llena, se descarta. El latido corre en su propio hilo, así que sus consultas no demoran los avisos.
- **En la web** (`lib/en-vivo.ts`):
  - Al abrir o reabrir la conexión se recarga el estado completo.
  - `EventSource` no dice el código HTTP de un error. Ante un error, la web consulta el GET normal: si la sesión terminó (401), muestra su pantalla y no reintenta. Si fue la red o el servidor, reintenta con espera creciente (1, 2, 4… hasta 30 s) y, mientras tanto, vuelve a la actualización periódica (10 s en la mesa, 15 s en el mesero). Conectada, la actualización periódica es cada minuto, de respaldo.
  - Safari corta la conexión con la pestaña en segundo plano y al volver la sigue mostrando abierta. Por eso la web la cierra al ocultarse y abre otra de inmediato al volver (también desde el historial y al volver la red), aunque la vieja parezca abierta.
  - El mesero ve "En vivo" o "Reconectando".
- **A través del rewrite de Next.** La respuesta lleva `Cache-Control: no-cache, no-transform`: sin `no-transform`, Next la comprime y entrega los eventos todos juntos al cerrar. El latido (20 s) es menor que los 30 s tras los que el proxy de Next corta una conexión sin tráfico. Funciona igual por la IP de la red local (`DEV_ORIGENES`).
- **Ajustes** (`parche.tiempo-real.*`, con valores por defecto): `latido`, `duracion-maxima` (30 min), `maximo-por-comensal`, `maximo-por-usuario` y `maximo-total`.

## Cuenta y pago

- **La parte de cada persona** es lo que consumió: sus pedidos que la cocina vio y no se cancelaron, con el precio fijado al pedir. El carrito no cuenta. Quien el mesero quitó sigue teniendo su parte: lo que se cocinó, se cobra.
- **Pagar por otros.** "Pagar mi parte" deja elegir la propia y la de otras personas, incluida la de quien ya no está. Cada persona queda cubierta por un solo pago (la base lo garantiza), el pago bloquea la fila de la mesa y lleva el monto que vio quien paga: dos personas no pagan la misma parte. Quien sigue en la mesa ve "Beto pagó tu parte".
- **Se puede pagar en cualquier momento.** Quien ya está cubierto no puede pedir más (su parte no se cobraría otra vez), y un pedido pagado no se cancela.
- **Propina voluntaria.** Apagada por defecto: "10 % sugerido" (redondeado a $100) u "Otro valor", hasta el 30 % del monto o $10.000.
- **Confirmación.** Parche no mueve dinero ni puede verificar una transferencia. La persona avisa ("Ya transferí" o "Pagaré con el mesero") y la mesa ve "Pago por confirmar". El mesero confirma ("Pagado") o marca "No llegó": el pago queda en el historial (`pago_rechazado`, V5) y esas partes vuelven a "Sin pagar". También puede registrar un cobro directo.
- **Pedir la cuenta y reabrirla.** "Pedir la cuenta" para los pedidos de toda la mesa; el mesero la reabre.
- **Cerrar.** Si queda consumo sin pagar, pagos por confirmar o pedidos sin entregar, el mesero ve la lista desde el primer toque en "Cerrar mesa" y decide si cierra de todos modos ("Cancelar" es la opción destacada). El servidor revisa otra vez al cerrar, por si algo cambió.
- **Propinas aparte.** En la vista del mesero cada pago dice lo que recibió con la propina aparte ("$27.500, incluye $2.500 de propina") y el resumen separa el consumo de las propinas.
- **Bre-B.** El dueño escribe su llave y sube el QR que le dio su banco en `/personal/pagos`; no se genera ningún QR. En la demo, la cuenta dice "Demo: ningún pago es real." y muestra un ejemplo de llave marcado como tal.

## Llamar al mesero

- **El comensal** toca la campana del pie (al lado de "La mesa", sin competir con "Pedir" ni con "Pagar mi parte"), elige un motivo si quiere ("Una pregunta", "Cubiertos o servilletas", "Otro") y llama. El pie muestra el estado: "Llamaste al mesero", "El mesero viene en camino" y "Atendido".
- **Un llamado activo por persona** (la base lo garantiza). Tocar otra vez muestra el estado, "Ya no lo necesito" y, después de 3 minutos sin "Voy", "Recordar al mesero". Después de cancelar ("Ya no lo necesito") hay que esperar 30 s para volver a llamar, y la hoja lo muestra con cuenta regresiva (la mesa trae `segundosParaLlamar`); después de "Atendido" se puede llamar enseguida.
- **Quien no está confirmado** también puede llamar (sirve para pedir que lo confirmen), con límites por mesa contra una foto del QR: como mucho 2 llamados activos y 3 cada 10 minutos de personas sin confirmar. Sus llamados no mantienen viva la mesa.
- **El mesero** ve "Llamados" arriba de las mesas, del más antiguo al más nuevo, con la mesa, quién llama y el motivo, y toca "Voy" (los demás ven "Va Andrés") y "Atendido". Sin "Voy" durante 2 minutos, el llamado se destaca: "Esperando 2 min".
- **Sonido y título.** Cada llamado nuevo y cada "Recordar" suenan, y el título de la pestaña lleva la cuenta ("(2) Llamados · Mesas abiertas"). El navegador exige un toque para activar el audio: la vista muestra "Activar sonido". **El sonido solo funciona con la vista abierta y la pantalla encendida:** con el celular bloqueado en el bolsillo no suena. Para eso están las [notificaciones push](#notificaciones-push-1): llegan con el celular bloqueado.
- **Al quitar a alguien o cerrar la mesa**, sus llamados activos se descartan; un llamado activo no impide cerrar. La cocina no recibe nada de esto.

## Modo mesero

Para quien no tiene celular, no tiene datos o prefiere pedirle al mesero. El mesero hace lo mismo que haría la persona desde su celular, con las mismas reglas. Se usa en el celular del mesero, con una mano (docs/diseno, "Modo mesero").

- **Abrir mesa.** "Abrir mesa" muestra los números de las mesas; las ocupadas no se pueden tocar. Abrir una no necesita escaneo, y si alguien escanea después cae en la misma sesión.
- **Agregar persona.** Con su nombre. Queda confirmada y en la lista dice "Sin celular". Cuenta en el límite de 20 personas por mesa.
- **Pedir por alguien.** "Pedir" en cada persona confirmada (con o sin celular) abre "Pedir para Doña Marta": el menú con "+" y "− 2 +", la nota de cada producto y "Revisar el pedido" antes de "Enviar a la cocina". El pedido va directo a la cocina y suma a la parte de esa persona. Queda registrado qué mesero lo pidió, y en el celular de la persona dice "Lo pidió Andrés".
- **Después de pagar.** Quien ya pagó no pide desde su celular ("Ya pagaste tu parte. Para pedir algo más, llama al mesero."). El mesero sí puede: lo nuevo va a una parte aparte, "Ana (2)", que se cobra con "Registrar pago" como cualquier otra. Mientras esa parte siga sin pagar, lo que se pida después para Ana suma a ella; una vez pagada, lo siguiente va a "Ana (3)".
- **Cobrar.** La parte de quien no tiene celular se cobra con "Registrar pago" (efectivo, datáfono o Bre-B).
- **Pendientes de antes.** Si una mesa lleva más de 2 horas sin actividad y tiene algo pendiente, puede que el grupo anterior se haya ido sin cerrarla y que quien escaneó sea de otro grupo. Al confirmar a alguien ahí (o al tocarla en "Abrir mesa", donde dice "Revisar"), el mesero ve la lista y decide: "Es el mismo grupo" (confirma o lleva a la mesa) o "Es un grupo nuevo" (cierra la anterior; quienes llegaron vuelven a escanear o, desde "Abrir mesa", la mesa se abre de nuevo).
- **Saldos pendientes.** Debajo de las mesas abiertas, las mesas cerradas de los últimos 30 días con plata por cobrar, cada una en una línea ("Mesa 1 · jueves · Falta $59.500") que se abre al tocarla para ver la cuenta: se cobran con "Registrar pago" o confirmando los pagos avisados, y salen de la lista cuando no queda nada. Pasadas 24 h, dicen el día y la hora del cierre ("Se cerró el jueves a las 11:02 p. m."), o la fecha si fue hace más de una semana, en la hora de Colombia.
- **Dar por perdido.** Solo el dueño (el mesero no ve el botón y el servidor le responde 403), con una segunda confirmación que dice el monto. Queda registrado quién, cuándo y cuánto (`sesion_mesa.saldo_perdido_*`). Con pagos por confirmar no se ofrece: primero se resuelven.

## Wi-Fi

Para quien tiene celular pero no tiene datos: no puede abrir el QR de la mesa, que es una página web.

- **El dueño** configura la red y la clave en "Pagos y Wi-Fi" (`/personal/pagos`), y desde ahí abre la tarjeta para imprimir (`/personal/pagos/wifi`): el nombre del negocio, el QR de 6 cm, la red y la clave, siempre en el tema claro.
- **"Compartir el Wi-Fi"** muestra el QR para conectarse con la cámara, más la red y la clave. Lo tienen el personal (junto a "Abrir mesa") y los comensales confirmados (en "La mesa").
- **El QR lo genera el backend** con ZXing (`com.google.zxing:core`, sin otras dependencias): manda los módulos y la web los dibuja como SVG con los tokens `qr-oscuro` y `qr-claro`, con 4 módulos de margen, en los dos temas. El texto es el formato estándar `WIFI:T:WPA;S:…;P:…;;`, con `\`, `;`, `,`, `:` y `"` escapados.
- **La clave no se reparte de más.** Es la de la red de invitados, no una credencial del sistema, pero no va en `/api/mesas/{token}` ni en ninguna respuesta pública, ni en los errores o registros, y las respuestas que la llevan no se guardan en caché.

## Cocina

La pantalla de la cocina está en `/personal/cocina`, para el rol cocina y el dueño. Está pensada para una tablet o un computador en horizontal, leída a 2–3 m (docs/diseno, "Pantalla de cocina").

- **Qué ve.** Solo los pedidos de comensales confirmados, agrupados por mesa y ordenados por la hora en que la cocina los vio: un pedido retenido cuenta desde que el mesero confirma a su comensal, no desde que se envió. Cada línea con cantidad, producto y nota. Sin nombres ni montos.
- **Estados.** Nuevo → Preparando → Listo → Entregado. "Empezar" y "Listo" en la cocina; "Ya está listo" pasa directo de Nuevo a Listo (un tinto). Los listos pasan a "Listos para llevar", donde el mesero (desde su vista) o la cocina marcan "Entregado". "Listo", "Ya está listo" y "Entregado" esperan 5 s con "Deshacer" antes de enviarse. Dos pantallas o dos toques a la vez no avanzan dos veces: cada cambio bloquea la fila de la mesa.
- **Cancelaciones.** El mesero cancela un pedido que todavía no está listo. La cocina lo ve en su tarjeta ("Cancelado", "El mesero lo canceló.", las líneas tachadas) hasta que alguien toca "Entendido", aunque la pantalla se recargue o haya varias.
- **Aviso de pedido nuevo.** Al abrir la pantalla, "Empezar turno" desbloquea el sonido (los navegadores no dejan sonar nada sin un toque) y pide mantener la pantalla encendida. Cada pedido nuevo suena con dos tonos cortos (Web Audio, sin archivos), entra con la franja amarilla "Nuevo" y suma al título de la pestaña ("(2) Cocina"). Si el sonido quedó bloqueado, arriba dice "Sonido apagado: toca para activarlo".
- **Tiempo real.** El canal `GET /api/cocina/eventos`, con la misma reconexión que la mesa y el mesero. La mesa ve cada estado ("En preparación", "Listo", "Entregado", "Cancelado") y el mesero ve los pedidos de cada mesa en "En la cocina".

## App instalable

El personal (mesero, cocina y dueño) puede instalar Parche en el celular o la tablet y abrirla desde el ícono, a pantalla completa. Al comensal nunca se le invita a instalar nada: el menú por QR sigue siendo una página web (docs/diseno, "App instalable").

- **Cómo se instala.** En el inicio del personal (`/personal`) aparece la tarjeta "Parche en tu celular", nunca una ventana automática. En Android y Chrome, "Instalar Parche" abre el diálogo del navegador. En el iPhone, que no tiene ese diálogo, la tarjeta explica los pasos: Compartir, "Agregar a inicio", y abrir Parche desde el ícono e ingresar otra vez, porque la app instalada no comparte la sesión con Safari. "Ahora no" la oculta en ese navegador por 7 días, y mientras tanto el enlace "Instalar en el celular" la vuelve a mostrar. Instalada, no aparece ninguno de los dos.
- **El manifest** (`/app.webmanifest`, armado en `web/lib/instalable.ts`) solo lo enlazan las páginas de `/personal`. No es `app/manifest.ts` a propósito: ese lo enlazaría Next en todas las páginas, también en las del comensal. Abre en `/personal`, a pantalla completa (`standalone`), con el fondo `ground` del tema noche. Los íconos son la "p" del logotipo al 62 % del alto (192, 512, 512 enmascarable y 180 para el iPhone), en `web/public/iconos/`.
- **El service worker** (`web/public/sw.js`, escrito a mano, sin dependencias) se registra solo en producción y con alcance `/personal`, así que nunca controla las páginas del comensal. Solo guarda archivos que no cambian: `/_next/static/*` (llevan un hash en el nombre) y `/iconos/`. **Nunca toca `/api/`**: ni los datos de las mesas, ni el canal en vivo, ni la cuenta; tampoco guarda las pantallas, que siempre se piden a la red. Sin red, una pantalla del personal muestra "Sin conexión" (`/sin-conexion`) con "Intentar de nuevo".
- **Actualizaciones.** `sw.js` se sirve con `Cache-Control: no-cache` y se registra con `updateViaCache: "none"`; al volver a la app se busca una versión nueva, y la nueva reemplaza a la anterior de una vez (`skipWaiting` y `clients.claim`). Como no guarda pantallas ni datos, no quedan versiones viejas mezcladas con nuevas. Al activarse, borra lo guardado de más de 30 días y, si pasa de 300 archivos, los más viejos.
- **Pruebas.** `web/lib/sw.test.ts` carga `sw.js` y prueba qué hace con cada petición (`/api/`, el canal en vivo, la cuenta, otros orígenes, las pantallas del comensal); `web/lib/instalable.test.ts` prueba el manifest, cuándo se invita a instalar y los 7 días de "Ahora no".

### Regenerar los íconos

Los PNG se dibujan en canvas desde `/diseno/icono`, con la fuente del logotipo y midiendo la tinta de la letra, y se suben al repositorio. Con la web corriendo (`npm run dev`) y un Edge o Chrome abierto con el puerto de depuración:

```powershell
cd web
Start-Process msedge "--headless=new", "--remote-debugging-port=9222", "--user-data-dir=$env:TEMP\parche-iconos"
node scripts/iconos.mjs http://localhost:3000 9222
```

### Probarla en el celular

El service worker y la instalación necesitan HTTPS (o `localhost`). Lo más simple es un túnel rápido de Cloudflare, sin cuenta, hacia la web en modo producción:

```powershell
winget install --id Cloudflare.cloudflared   # una sola vez
cd web
npm run build
npm start                                     # en otra terminal; antes, detén `npm run dev`
cloudflared tunnel --url http://localhost:3000
```

`cloudflared` imprime una dirección `https://….trycloudflare.com`: ábrela en el celular, en `/personal`. **Cierra el túnel (Ctrl+C) al terminar cada prueba:** mientras esté abierto, la app y la demo quedan expuestas en internet para cualquiera que tenga la dirección.

## Notificaciones push

Para que el personal se entere con el celular bloqueado. Cada persona las activa en su dispositivo desde la tarjeta "Notificaciones" del inicio (`/personal`); nadie las recibe sin activarlas (docs/diseno, "Notificaciones").

| Aviso | Le llega a | Al tocarla |
| --- | --- | --- |
| "Mesa 4: Llamado al mesero" y "Siguen esperando al mesero" (el recordatorio reemplaza al llamado) | Mesero y dueño | Mesas abiertas |
| "Mesa 4: Alguien espera confirmación" (a lo sumo una por minuto y por mesa) | Mesero y dueño | Mesas abiertas |
| "Mesa 4: Pago por confirmar" | Mesero y dueño | Mesas abiertas |
| "Mesa 4: Pedido nuevo" (solo de comensales confirmados; uno retenido avisa al confirmarlo) | Cocina y dueño | Cocina |

- **El dueño las recibe solo si las activa** en su celular, como cualquiera. Cada aviso lleva una etiqueta por mesa y tipo (`tag`): en Android y en el computador, uno nuevo reemplaza al anterior en vez de apilarse. **En el iPhone no:** Safari en iOS ignora `tag` ([WebKit 258922](https://bugs.webkit.org/show_bug.cgi?id=258922)) y cada aviso queda aparte en el Centro de notificaciones; según los reportes de WebKit, cerrarlas desde el service worker tampoco funciona. Es una limitación conocida (`docs/pendientes.md`). Nunca llevan nombres ni montos, porque se ven en la pantalla bloqueada.
- **Implementación propia, sin dependencias.** El cifrado del mensaje es [RFC 8291](https://www.rfc-editor.org/rfc/rfc8291) (Message Encryption for Web Push) sobre [RFC 8188](https://www.rfc-editor.org/rfc/rfc8188) (`aes128gcm`), con ECDH P-256, HKDF y AES-GCM de la JDK (`CifradoPush`). La firma del servidor es [RFC 8292](https://www.rfc-editor.org/rfc/rfc8292) (VAPID: un JWT ES256 por servicio de push, `FirmaVapid`), y el envío sigue [RFC 8030](https://www.rfc-editor.org/rfc/rfc8030) con `TTL`, `Urgency` y `Topic` (`PushService`, con el `HttpClient` de la JDK).
- **Dónde están las pruebas.** `CifradoPushTest` reproduce el ejemplo del apéndice A del RFC 8291 byte por byte: cada valor intermedio, el encabezado, el texto cifrado y el cuerpo completo; además ida y vuelta, claves inválidas y un mensaje demasiado largo. `FirmaVapidTest` verifica el JWT y su firma, y que el backend no arranca con las claves mal puestas. `PushTest` levanta un servicio de push falso y comprueba qué le llega a quién (descifrando cada mensaje como lo haría el navegador y verificando la firma VAPID), la lista de servicios permitidos, el aislamiento entre negocios, un servicio lento o caído y la limpieza de suscripciones. `PushSinConfigurarTest`, el servidor sin claves. En la web, `lib/notificaciones.test.ts` (estados de la tarjeta) y `lib/sw.test.ts` (qué muestra la notificación y qué abre).
- **Una falla de push nunca rompe nada.** Los avisos salen después de confirmada la transacción, en un grupo aparte de 2 hilos con una cola de 200 (lleno, se descartan con un registro), a todos los dispositivos en paralelo y con 5 s de espera máxima. Ningún error de push llega al comensal ni al mesero, y el sonido y el tiempo real siguen como antes.
- **Solo servicios de push conocidos.** El servidor solo envía a `fcm.googleapis.com` (Chrome y Android), `*.push.apple.com` (iPhone y Safari), `updates.push.services.mozilla.com` (Firefox) y `*.notify.windows.com` (Edge en Windows), por HTTPS y sin redirecciones; cualquier otra dirección se rechaza al guardarla y otra vez al enviar (`parche.push.servicios-permitidos`). Así nadie puede usar el servidor para hacer peticiones a otras direcciones.
- **Limpieza.** Una suscripción que el servicio da por terminada (404 o 410) se borra. También las que llevan 30 días sin abrir la app, las de usuarios o negocios desactivados y las que pasan de 10 por persona. Al salir de la app, las de ese dispositivo se desactivan. Si el mismo celular lo activa otra persona, pasa a ser de ella.
- **Sin claves, sin push.** Si `VAPID_CLAVE_PUBLICA` y `VAPID_CLAVE_PRIVADA` están vacías, el backend arranca igual y la tarjeta no aparece. Con solo una, o con un par que no corresponde, no arranca.

### Activarlas (lo que te toca a ti)

1. **Genera las claves**, una sola vez:

   ```powershell
   cd web
   node scripts/claves-vapid.mjs
   ```

2. **Copia las tres líneas** que imprime en el `.env` de la raíz (`VAPID_CLAVE_PUBLICA`, `VAPID_CLAVE_PRIVADA` y `VAPID_CONTACTO`, con tu correo como `mailto:...`). La privada no va en ningún otro lado: ni en el código, ni en commits, ni en mensajes. Si algún día la cambias, cada persona tiene que activarlas otra vez.
3. **Reinicia el backend** (`.\mvnw.cmd spring-boot:run`).
4. **Pruébalas en el iPhone** (iOS 16.4 o más reciente), con la web en producción y el túnel, como en [Probarla en el celular](#probarla-en-el-celular): abre la dirección del túnel en Safari, instala Parche (Compartir, "Agregar a inicio"), ábrela desde el ícono e ingresa. En el iPhone solo funcionan con la app instalada.
5. En el inicio, toca **"Activar notificaciones"** y acepta el permiso. Toca **"Probar"**: debe llegar "Prueba: Así te llegan los avisos." Bloquea el celular y, desde otro (o desde el computador), llama al mesero en una mesa de la demo: debe llegar "Mesa N: Llamado al mesero".
6. **Cierra el túnel (Ctrl+C) al terminar cada prueba**: mientras esté abierto, la app y la demo quedan expuestas en internet. Como la dirección del túnel cambia cada vez, la app instalada y sus notificaciones son de esa dirección: en la siguiente prueba hay que instalarla y activarlas de nuevo.

## Base de datos y datos de ejemplo

- El esquema se define **solo** con migraciones versionadas en `db/migration` (`V{n}__descripcion.sql`). Las migraciones ya aplicadas no se editan.

### Modelo de datos

| Migración | Tablas |
| --- | --- |
| `V1__esquema_inicial.sql` | `negocio`, `usuario`, `mesa`, `categoria`, `producto` |
| `V2__pedido_a_la_mesa.sql` | `sesion_mesa`, `comensal`, `pedido`, `item_pedido`, `pago`, `pago_comensal`, `qr_pago`; tema y datos de Bre-B en `negocio` |
| `V3__confirmacion_y_actividad.sql` | Confirmación y retiro de comensales por el mesero; última actividad y motivo del cierre de cada sesión |
| `V4__cancelacion_vista_en_cocina.sql` | `pedido.cancelacion_vista_en`: cuándo la cocina tocó "Entendido" en un pedido cancelado |
| `V5__pagos_rechazados.sql` | `pago_rechazado` y `pago_rechazado_comensal`: historial de los pagos que el mesero marcó como "No llegó" |
| `V6__llamados.sql` | `llamado`: los llamados al mesero con su historial (Voy, Atendido, cancelado o descartado) y un solo llamado activo por persona |
| `V7__atender_sin_celular.sql` | Modo mesero: comensales sin celular (`comensal.agregado_por`, sin token), quién pidió cada pedido (`pedido.pedido_por`) y quién abrió la sesión (`sesion_mesa.abierta_por`) |
| `V8__saldos_y_wifi.sql` | Saldos dados por perdidos (`sesion_mesa.saldo_perdido_en`, `_por` y `_monto`, juntos y solo en una sesión cerrada) y el Wi-Fi para clientes (`negocio.wifi_red`, `negocio.wifi_clave`) |
| `V9__suscripciones_push.sql` | `suscripcion_push`: los dispositivos de cada persona del personal con notificaciones activas (dirección del servicio de push y claves públicas del navegador) |

- **Ningún dato mezcla negocios ni mesas.** Las llaves foráneas son compuestas: un ítem solo puede apuntar a un producto de su negocio, a un comensal de su misma sesión y a un pedido de ese mismo comensal.
- **Una sesión por mesa.** Es la visita de un grupo, y cada mesa tiene a lo sumo una sesión sin cerrar.
- **Comensales anónimos.** Cada persona de la mesa es anónima en la fase 1: su navegador guarda un token, y en la base solo queda el hash SHA-256. Su `orden` (1, 2, 3...) define su color. Quien agrega el mesero no tiene token: lleva el mesero que lo agregó (la base exige uno de los dos).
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

Son pruebas de integración contra un PostgreSQL 18 real en Testcontainers, así que Docker tiene que estar corriendo. Cubren los endpoints del menú y de la mesa (éxito, 404, validaciones, negocios y mesas inactivos, aislamiento entre negocios), el cuerpo de error uniforme, el resultado de las migraciones, las restricciones del modelo de pedidos (una sesión por mesa, nada mezclado entre negocios ni mesas, límites del QR), los pagos que cubren a uno o varios comensales, la sesión del personal (ingreso, renovación, vencimiento, límite de intentos y permisos por rol) la sesión de mesa (entrar, recuperar el lugar, escaneos simultáneos, confirmar, quitar, cerrar, cierres por inactividad, que una mesa con plata pendiente no se cierra sola y que un pedido pagado sin "Entregado" no la detiene) el carrito y los pedidos (sumar, notas, límites, agotados, retención, actividad y doble toque en "Pedir") y el tiempo real (con un servidor real: quién se conecta, qué evento le llega a quién, aislamiento entre mesas y negocios, que una operación fallida no avisa, cortes al quitar, al cerrar, por abandono o por usuario desactivado, la reconexión a la mitad de la sesión del personal y que más conexiones que el pool de la base no lo ocupan) y la cocina (qué ve y en qué orden, sin nombres ni montos, cada estado con cada rol, "Ya está listo", cancelaciones y "Entendido", aislamiento entre negocios y su canal de tiempo real) y la cuenta (partes con retirados, cancelados y retenidos, pagar por otros, la misma parte dos veces, el monto viejo, la propina, quien está cubierto no pide, confirmar, "No llegó" con historial, registrar, pedir y reabrir la cuenta, cerrar con pendientes, el QR por sus bytes y el aislamiento entre negocios) y los llamados al mesero (con y sin motivo, uno activo por persona, llamar enseguida después de "Atendido", los 30 s después de cancelar y los segundos que faltan, recordar, los límites de quien no está confirmado, "Voy" y "Atendido" con dos meseros, el orden, que la cocina no los atiende, el aislamiento entre negocios, el descarte al quitar, al cerrar y por abandono, y que llegan a la mesa y al personal pero no a la cocina ni a otra mesa) y el modo mesero (abrir una mesa libre, ocupada, de otro negocio o abandonada, agregar personas y el límite de la mesa, pedir por alguien con y sin celular, sin confirmar, con la cuenta pedida, agotados, la parte paga, la parte aparte "Ana (2)" que suma hasta que se paga, el nombre de esa parte (también con alguien que ya se fue), los permisos de la cocina y que la mesa, el personal y la cocina reciben su evento) y los pendientes de antes (al confirmar y al abrir, "es el mismo grupo" y "es un grupo nuevo", y que entrar a la mesa no borra la marca de "revisar") y los saldos pendientes (una mesa cerrada con saldo, cobrarla, un pago por confirmar, la ventana de 30 días y el aislamiento entre negocios) y "Dar por perdido" (403 para el mesero y la cocina, el monto viejo, con pagos por confirmar, dos veces, en una mesa abierta, de otro negocio y la restricción de V8) y el Wi-Fi (configurarlo solo el dueño, las validaciones sin repetir la clave en la respuesta ni en los registros, que la mesa pública no la lleva, que solo el comensal confirmado la recibe, `no-store`, y que el QR, leído con ZXing, da la red del negocio) y las notificaciones push (el ejemplo del RFC 8291 byte por byte, la firma VAPID, qué aviso le llega a quién con un servicio de push falso, la lista de servicios permitidos, el aislamiento entre negocios, que un servicio lento o caído no frena nada y la limpieza de suscripciones; ver [Notificaciones push](#notificaciones-push-1)).

Para la web:

```powershell
cd web
npm run lint
npm test        # pruebas con el ejecutor de Node, sin dependencias
npm run build
```

## CI

[`.github/workflows/ci.yml`](.github/workflows/ci.yml) corre en cada pull request y en cada push a `main`, con dos jobs: el backend (`./mvnw verify`, con Testcontainers) y la web (`npm ci`, `npm audit --omit=dev --audit-level=high`, verificación de tokens, lint, pruebas y build). El audit falla con vulnerabilidades altas o críticas en las dependencias de producción de la web; las de desarrollo no lo frenan.

[`.github/dependabot.yml`](.github/dependabot.yml) revisa cada lunes las dependencias de Maven (`backend/`), npm (`web/`) y GitHub Actions. Las actualizaciones menores y de parche de cada ecosistema llegan juntas en un solo PR, las mayores una por PR, con un tope de 3 PR abiertos por ecosistema (2 para Actions). Cada PR de Dependabot pasa por el mismo CI antes de fusionarse.

## Licencia

Código bajo la [licencia MIT](LICENSE). © 2026 Santiago Sánchez Ramírez.
