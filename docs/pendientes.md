# Pendientes

Decisiones tomadas para bloques futuros. Cuando un punto se implemente, se borra de aquí.

## Fase 1

- **Quien escanea una mesa con pendientes de antes** cae en la sesión anterior hasta que el mesero decide ("Es un grupo nuevo" la cierra): mientras tanto ve los nombres y las partes sin pagar del grupo anterior. Si molesta en la práctica, ocultarle a quien no está confirmado lo de las personas que no son de su grupo.
- **Pedir después de pagar, desde el celular.** Hoy quien ya pagó su parte le pide al mesero, que lo envía a una parte aparte ("Ana (2)"). Más adelante, que la persona lo haga sola desde su celular, con su propia parte nueva.
- **Notificaciones repetidas en el iPhone (limitación conocida).** Safari en iOS ignora el `tag` de las notificaciones ([WebKit 258922](https://bugs.webkit.org/show_bug.cgi?id=258922), abierto; tampoco funciona con Declarative Web Push), así que dos "Mesa 1 · Llamado al mesero" quedan apiladas en vez de reemplazarse, como sí pasa en Android. La etiqueta ya se envía bien (`PushTest`, `lib/sw.test.ts`): cuando WebKit la soporte, funciona sin cambios. No hay arreglo del lado de Parche: según los reportes de WebKit, cerrar las anteriores con `getNotifications()` y `close()` tampoco funciona en iOS.
- **Reloj del personal:** la cocina ("hace 4 min") y los llamados del mesero ("Esperando 2 min") restan la hora del servidor de la del dispositivo; si la tablet tiene la hora corrida, esos tiempos salen corridos. Corregirlo con la diferencia entre la cabecera `Date` de la respuesta y el reloj local, igual en las dos vistas. Del lado del comensal ya se resolvió: el servidor manda segundos.
- **Seguridad y carga (después del modo mesero y del bloque 10, antes de cualquier uso con clientes reales).**
  - Seguridad:
    - Revisión de cada endpoint como atacante: ids de otro negocio, saltarse la confirmación, montos negativos o enormes, XSS en nombres y notas, archivos disfrazados y abuso del canal en vivo.
    - Escaneo con OWASP ZAP contra la app corriendo.
    - Dependencias con vulnerabilidades conocidas: Dependabot y `npm audit` en el CI ya están; falta OWASP Dependency-Check para Maven (necesita una clave de la API de NVD, como secreto del repositorio).
    - Cabeceras de seguridad (CSP y las demás).
    - Ningún secreto en el repositorio, incluido el historial.
    - Notificaciones push al salir con la red lenta: "Salir" espera a lo sumo 3 s el DELETE de la suscripción. Si no alcanza, el servidor la conserva y ese celular sigue recibiendo los avisos de quien salió hasta que se vuelva a abrir el inicio con una sesión (la suscripción pasa a esa persona) o pasen 30 días sin abrir la app. Opciones: reintentar el DELETE al volver a abrir la app sin sesión, o mandar el endpoint en `POST /api/auth/salir` para que el backend la borre en la misma petición.
  - Carga:
    - k6 con un café lleno: 20 mesas de 4 personas, más el mesero y la cocina en vivo.
    - Después, subir la carga hasta encontrar el límite.
    - Medir p95, errores, memoria y conexiones a la base de datos, y documentar los resultados.
    - Repetir en la fase 5, en el servidor real.

## Fase 5 (despliegue)

- **Límite de ingresos a una mesa por IP.** Hoy, con una foto del QR, alguien puede ocupar los 10 lugares por confirmar de una mesa (el mesero los quita, y la sesión se abandona a los 30 minutos). Con la IP real del cliente en el despliegue, limitar también los ingresos por IP.
- **Demo pública: confirmar mesas.** Los comensales nacen sin confirmar y sus pedidos esperan al mesero. En la demo pública, confirmar las mesas automáticamente (solo en negocios demo) o darle al visitante un mesero de demostración para que vea los dos lados.

- **IP real del cliente para el límite de intentos.** El rewrite de Next reenvía `/api/*` al backend sin agregar `X-Forwarded-For`, así que el backend solo ve la IP de la web. Por eso el límite por IP ignora las IP privadas y de loopback (son de un proxy) y hoy, en local, solo aplica el límite por correo. En el despliegue, el proxy de borde (balanceador o CDN) tiene que poner la IP real del cliente en `X-Forwarded-For`, y Tomcat tiene que confiar en él: si su IP no es privada, configurar `server.tomcat.remoteip.trusted-proxies`. Sin proxy de borde, un cliente podría enviar su propio `X-Forwarded-For` y saltarse el límite por IP (no el de correo).

- **Tiempo real detrás del proxy de producción.** Las conexiones SSE necesitan: sin búfer (`X-Accel-Buffering: no` ya va en la respuesta; en otros proxies, desactivar el búfer de la ruta), un tiempo de lectura mayor que el latido (20 s) y HTTP/2 entre el navegador y el proxy (con HTTP/1.1 el navegador abre como máximo 6 conexiones por sitio, y cada pestaña abierta usa una).
- **Tiempo real con más de una instancia.** Hoy las conexiones viven en la memoria de la única instancia del backend. Con dos o más, un aviso tiene que llegar a todas (por ejemplo, con LISTEN/NOTIFY de PostgreSQL), o el balanceador tiene que mandar cada mesa siempre a la misma.

## Después del piloto

- **QR dinámico con monto.** Por ahora el negocio sube la imagen del QR que le dio su banco o escribe su llave. Generar un QR de Bre-B con el monto de cada comensal queda para después, cuando se pueda validar el formato con la especificación oficial.
- **Pedir después de pagar.** Hoy quien ya está cubierto por un pago no puede pedir más (cada persona se cubre con un solo pago). Si los negocios lo necesitan, permitir un segundo pago por persona para lo que pida después.

- **Índice duplicado en `comensal`.** V3 creó `ix_comensal_sesion (id_sesion)`, que ya cubre el índice único `(id_sesion, orden)` de V2. Quitarlo en una migración nueva (V3 ya está aplicada).

- **Cierre automático programado.** Hoy una sesión abandonada se cierra cuando alguien vuelve a escanear la mesa. Más adelante, una tarea programada que cierre las sesiones sin actividad aunque nadie escanee.

- **Estaciones en la cocina.** Separar los pedidos por estación (por ejemplo, barra para las bebidas y cocina para los platos), cada una con su pantalla, cuando un negocio lo necesite. Hoy toda la cocina ve todos los pedidos.

- **Platos compartidos.** Dividir un mismo ítem entre varios comensales (por ejemplo, una picada para tres).
