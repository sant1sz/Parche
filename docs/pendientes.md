# Pendientes

Decisiones tomadas para bloques futuros. Cuando un punto se implemente, se borra de aquí.

## Fase 1

- **Bloque 7: pedidos de comensales sin confirmar.** La cocina solo ve los pedidos de comensales confirmados (el criterio ya está en `ServicioPedidos.visibleParaLaCocina`, bloque 5). Ordenarlos por "visible desde" (cuando se confirmó al comensal), no por la hora de creación: si no, un pedido retenido aparecería como el más antiguo.
- **Bloque 7: canal de la cocina.** `GET /api/personal/eventos` responde 403 al rol de cocina. En el bloque 7, un canal para la cocina del negocio con un aviso `pedidos` cuando un pedido se vuelve visible (se envía o se confirma a su comensal), cambia de estado o se cancela. Mismo patrón: el aviso no lleva datos y la cocina recarga.
- **Bloque 7: agrupar por mesa.** La cocina agrupa los pedidos por mesa, para que se vea que una mesa tiene varios pedidos y se puedan servir juntos.
- **Bloque 9: reabrir la cuenta.** Con la cuenta pedida no se puede pedir más; el mesero podrá volver la sesión a abierta.
- **Bloque 9: cerrar con consumo sin pagar.** Al cerrar una mesa, advertir si hay comensales con consumo que no está cubierto por un pago.
- **Bloque 9: "Pagar mi parte".** Es el texto de la acción de la cuenta; "Pedir" quedó para enviar el carrito a la cocina (docs/diseno, "Voz y textos").
- **Bloque 9: cuándo está pagada la mesa.** Cuando todo comensal con consumo mayor que cero está cubierto por un pago. Quien no pidió nada (o solo productos de $0) no necesita pago y no bloquea el cierre; no se registran pagos de $0.
- **Bloque 9: quien se fue sin pagar.** Si el mesero quita a alguien ya confirmado, sus pedidos siguen en la mesa (se cocinan y cuentan en el total, con `retirado: true`). La cuenta tiene que incluirlos: que alguien de la mesa los cubra o que el mesero los registre.
- **Bloque 9: propina.** Mostrar el 10 % como sugerido y voluntario. Nunca se suma sin que el cliente lo elija. La columna `pago.propina` ya existe (V2).
- **Bloque 9: Bre-B en la demo.** Café La Ceiba no tiene llave ni QR de Bre-B (`NULL`): la cuenta muestra un ejemplo marcado "Demo: no es una llave real", sin botón de copiar.
- **Bloque 9: QR dinámico con monto.** Por ahora el negocio sube la imagen del QR que le dio su banco o escribe su llave. Generar un QR de Bre-B con el monto de cada comensal queda para después, cuando se pueda validar el formato con la especificación oficial.

## Fase 5 (despliegue)

- **Límite de ingresos a una mesa por IP.** Hoy, con una foto del QR, alguien puede ocupar los 10 lugares por confirmar de una mesa (el mesero los quita, y la sesión se abandona a los 30 minutos). Con la IP real del cliente en el despliegue, limitar también los ingresos por IP.
- **Demo pública: confirmar mesas.** Los comensales nacen sin confirmar y sus pedidos esperan al mesero. En la demo pública, confirmar las mesas automáticamente (solo en negocios demo) o darle al visitante un mesero de demostración para que vea los dos lados.

- **IP real del cliente para el límite de intentos.** El rewrite de Next reenvía `/api/*` al backend sin agregar `X-Forwarded-For`, así que el backend solo ve la IP de la web. Por eso el límite por IP ignora las IP privadas y de loopback (son de un proxy) y hoy, en local, solo aplica el límite por correo. En el despliegue, el proxy de borde (balanceador o CDN) tiene que poner la IP real del cliente en `X-Forwarded-For`, y Tomcat tiene que confiar en él: si su IP no es privada, configurar `server.tomcat.remoteip.trusted-proxies`. Sin proxy de borde, un cliente podría enviar su propio `X-Forwarded-For` y saltarse el límite por IP (no el de correo).

- **Tiempo real detrás del proxy de producción.** Las conexiones SSE necesitan: sin búfer (`X-Accel-Buffering: no` ya va en la respuesta; en otros proxies, desactivar el búfer de la ruta), un tiempo de lectura mayor que el latido (20 s) y HTTP/2 entre el navegador y el proxy (con HTTP/1.1 el navegador abre como máximo 6 conexiones por sitio, y cada pestaña abierta usa una).
- **Tiempo real con más de una instancia.** Hoy las conexiones viven en la memoria de la única instancia del backend. Con dos o más, un aviso tiene que llegar a todas (por ejemplo, con LISTEN/NOTIFY de PostgreSQL), o el balanceador tiene que mandar cada mesa siempre a la misma.

## Después del piloto

- **Índice duplicado en `comensal`.** V3 creó `ix_comensal_sesion (id_sesion)`, que ya cubre el índice único `(id_sesion, orden)` de V2. Quitarlo en una migración nueva (V3 ya está aplicada).

- **Cierre automático programado.** Hoy una sesión abandonada se cierra cuando alguien vuelve a escanear la mesa. Más adelante, una tarea programada que cierre las sesiones sin actividad aunque nadie escanee.

- **Platos compartidos.** Dividir un mismo ítem entre varios comensales (por ejemplo, una picada para tres).
