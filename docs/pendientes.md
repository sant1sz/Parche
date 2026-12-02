# Pendientes

Decisiones tomadas para bloques futuros. Cuando un punto se implemente, se borra de aquí.

## Fase 1

- **Bloques 5 y 7: pedidos de comensales sin confirmar.** Desde V3 cada comensal nace sin confirmar (`comensal.confirmado_en`) y el mesero lo confirma en `/personal/mesas`. Falta aplicarlo a los pedidos: se guardan, pero la cocina no los ve hasta que su comensal esté confirmado, y la web le avisa al cliente que su pedido espera al mesero.
- **Bloque 5: actividad de la sesión.** Cada cambio en el carrito o en un pedido debe actualizar `sesion_mesa.ultima_actividad_en` (hoy solo la actualiza el ingreso de un comensal), para que una mesa que está pidiendo no se cierre por inactividad.
- **Bloque 9: reabrir la cuenta.** Con la cuenta pedida no se puede pedir más; el mesero podrá volver la sesión a abierta.
- **Bloque 9: cerrar con consumo sin pagar.** Al cerrar una mesa, advertir si hay comensales con consumo que no está cubierto por un pago.
- **Bloques 5 y 9: textos de las acciones.** Separar "Pedir" (enviar a la cocina) de "Pagar mi parte" (la cuenta), para no confundir los dos momentos.
- **Bloque 9: cuándo está pagada la mesa.** Cuando todo comensal con consumo mayor que cero está cubierto por un pago. Quien no pidió nada (o solo productos de $0) no necesita pago y no bloquea el cierre; no se registran pagos de $0.
- **Bloque 9: propina.** Mostrar el 10 % como sugerido y voluntario. Nunca se suma sin que el cliente lo elija. La columna `pago.propina` ya existe (V2).
- **Bloque 9: Bre-B en la demo.** Café La Ceiba no tiene llave ni QR de Bre-B (`NULL`): la cuenta muestra un ejemplo marcado "Demo: no es una llave real", sin botón de copiar.
- **Bloque 9: QR dinámico con monto.** Por ahora el negocio sube la imagen del QR que le dio su banco o escribe su llave. Generar un QR de Bre-B con el monto de cada comensal queda para después, cuando se pueda validar el formato con la especificación oficial.

## Fase 5 (despliegue)

- **Límite de ingresos a una mesa por IP.** Hoy, con una foto del QR, alguien puede ocupar los 10 lugares por confirmar de una mesa (el mesero los quita, y la sesión se abandona a los 30 minutos). Con la IP real del cliente en el despliegue, limitar también los ingresos por IP.
- **Demo pública: confirmar mesas.** Los comensales nacen sin confirmar y sus pedidos esperan al mesero. En la demo pública, confirmar las mesas automáticamente (solo en negocios demo) o darle al visitante un mesero de demostración para que vea los dos lados.

- **IP real del cliente para el límite de intentos.** El rewrite de Next reenvía `/api/*` al backend sin agregar `X-Forwarded-For`, así que el backend solo ve la IP de la web. Por eso el límite por IP ignora las IP privadas y de loopback (son de un proxy) y hoy, en local, solo aplica el límite por correo. En el despliegue, el proxy de borde (balanceador o CDN) tiene que poner la IP real del cliente en `X-Forwarded-For`, y Tomcat tiene que confiar en él: si su IP no es privada, configurar `server.tomcat.remoteip.trusted-proxies`. Sin proxy de borde, un cliente podría enviar su propio `X-Forwarded-For` y saltarse el límite por IP (no el de correo).

## Después del piloto

- **Índice duplicado en `comensal`.** V3 creó `ix_comensal_sesion (id_sesion)`, que ya cubre el índice único `(id_sesion, orden)` de V2. Quitarlo en una migración nueva (V3 ya está aplicada).

- **Cierre automático programado.** Hoy una sesión abandonada se cierra cuando alguien vuelve a escanear la mesa. Más adelante, una tarea programada que cierre las sesiones sin actividad aunque nadie escanee.

- **Platos compartidos.** Dividir un mismo ítem entre varios comensales (por ejemplo, una picada para tres).
