# Pendientes

Decisiones tomadas para bloques futuros. Cuando un punto se implemente, se borra de aquí.

## Fase 1

- **Bloque 4: pedidos remotos con una foto del QR.** El QR de una mesa se puede fotografiar y usar desde fuera del local. Agregar una protección, por ejemplo que el mesero confirme el primer pedido de cada sesión nueva antes de que llegue a la cocina.
- **Bloque 4 o 9: cierre de sesión.** El mesero puede cerrar a mano la sesión de una mesa. Más adelante, cierre automático por inactividad.
- **Bloques 5 y 9: textos de las acciones.** Separar "Pedir" (enviar a la cocina) de "Pagar mi parte" (la cuenta), para no confundir los dos momentos.
- **Bloque 9: cuándo está pagada la mesa.** Cuando todo comensal con consumo mayor que cero está cubierto por un pago. Quien no pidió nada (o solo productos de $0) no necesita pago y no bloquea el cierre; no se registran pagos de $0.
- **Bloque 9: propina.** Mostrar el 10 % como sugerido y voluntario. Nunca se suma sin que el cliente lo elija. La columna `pago.propina` ya existe (V2).
- **Bloque 9: Bre-B en la demo.** Café La Ceiba no tiene llave ni QR de Bre-B (`NULL`): la cuenta muestra un ejemplo marcado "Demo: no es una llave real", sin botón de copiar.
- **Bloque 9: QR dinámico con monto.** Por ahora el negocio sube la imagen del QR que le dio su banco o escribe su llave. Generar un QR de Bre-B con el monto de cada comensal queda para después, cuando se pueda validar el formato con la especificación oficial.

## Fase 5 (despliegue)

- **IP real del cliente para el límite de intentos.** El rewrite de Next reenvía `/api/*` al backend sin agregar `X-Forwarded-For`, así que el backend solo ve la IP de la web. Por eso el límite por IP ignora las IP privadas y de loopback (son de un proxy) y hoy, en local, solo aplica el límite por correo. En el despliegue, el proxy de borde (balanceador o CDN) tiene que poner la IP real del cliente en `X-Forwarded-For`, y Tomcat tiene que confiar en él: si su IP no es privada, configurar `server.tomcat.remoteip.trusted-proxies`. Sin proxy de borde, un cliente podría enviar su propio `X-Forwarded-For` y saltarse el límite por IP (no el de correo).

## Después del piloto

- **Platos compartidos.** Dividir un mismo ítem entre varios comensales (por ejemplo, una picada para tres).
