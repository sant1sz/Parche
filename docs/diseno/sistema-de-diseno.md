# Parche

Parche es la plataforma para pedir desde la mesa en restaurantes y cafeterías de Medellín: cada persona del grupo pide desde su celular, la mesa ve quién pidió qué y cada uno paga su parte. La identidad nace de esa idea: **la mesa pide en parche**. Es una interfaz oscura, de alto contraste, con un naranja cálido como única acción principal y un color por comensal.

Este es un primer sistema, pequeño a propósito: colores en dos temas, tipografía, espaciado y radios, sin componentes todavía. Se construyó a partir de la dirección "C · Noche de parche" elegida para el menú del cliente.

## Voz y textos

- Español de Colombia, tuteo y cercano, sin jerga forzada. "¿Qué pide el parche?", "Pedir", "Llamar al mesero".
- Frases cortas y verbos de acción en los botones: "Agregar", "Ver pedido", "Pedir la cuenta".
- **"Pedir"** es enviar el carrito a la cocina; **"Pagar mi parte"** es solo para la cuenta. Nunca se usa uno por el otro.
- Precios en pesos con punto de miles y sin decimales: `$14.000`.
- Sin emoji en la interfaz.
- Todo dato de ejemplo se marca como **Demo**.

## Temas

- **Noche** (`noche`) es el tema por defecto del menú del cliente y de la pantalla de cocina.
- **Día** (`dia`) es para locales con luz natural o terraza, donde una pantalla oscura se lee mal. El negocio elige el tema en su panel; el cliente no tiene que hacer nada.
- Los dos usan los mismos nombres de token. Nunca escribas un color fijo en el código: usa siempre el token.

## Color

- `ground` es el fondo; `surface` separa controles secundarios del fondo; `line` solo divide.
- `ink` es el texto principal; `ink-muted` el secundario (precios en lista, descripciones). Los dos pasan 4.5:1 en ambos temas.
- `accent` es **la única acción principal** de cada pantalla (por ejemplo, "Pedir" en el menú o "Pagar mi parte" en la cuenta). Siempre lleva `on-accent` encima. No lo uses en dos botones de la misma pantalla.
- `accent-text` es el naranja cuando va como texto sobre el fondo (el logotipo, la palabra "tú"). En Día es más oscuro para que se lea.
- `danger` es solo para errores (un formulario mal llenado, un pedido rechazado): texto o ícono sobre el fondo, siempre con un ícono y un mensaje que diga qué pasó y qué hacer. Nunca como relleno de botones ni para avisos que no son errores. Única excepción: la opción peligrosa de una confirmación de algo que no se deshace ("Cerrar de todos modos"), que va como texto `danger` con ícono, sin relleno, junto a la opción segura destacada.
- **Colores de comensal:** cada persona de la mesa tiene un color. "Tú" siempre es `accent`; el segundo, `comensal-2`; el tercero, `comensal-3`. Se usan como relleno de avatares y de las cantidades, con texto `on-accent`. Como texto de color solo en Noche. Para más de tres personas, repite la secuencia y apóyate en las iniciales: el color nunca es la única pista.
- **Color y nombre van siempre juntos.** En el celular de cada comensal, él se ve en `accent` ("Tú") y ve a los demás, en su orden de llegada, en `comensal-2`, `comensal-3`, `comensal-2`… Como cada uno se ve a sí mismo en `accent`, el color de una persona cambia según quién mire: por eso nunca la identifica solo, y siempre va junto a su nombre o sus iniciales.
- **En las vistas del personal** (mesero, cocina) los colores son fijos por orden de llegada a la mesa: el primero `accent`, el segundo `comensal-2`, el tercero `comensal-3`, y se repite. También van siempre con el nombre o las iniciales.
- **Colores de estado** (solo en la cocina): `estado-nuevo` (amarillo, el pedido que nadie empezó) y `estado-listo` (verde, listo para llevar). Van como relleno de una franja, con el texto en `on-accent`. "Preparando" no tiene color propio: va en `surface`. `estado-nuevo` es el mismo en los dos temas y en Día lleva un borde `ink` de 2 px. No se usan fuera de la cocina ni para acciones.
- **Códigos QR** que genera Parche (el Wi-Fi): módulos `qr-oscuro` sobre `qr-claro`, con un margen claro de 4 módulos alrededor, en los dos temas. Nunca invertidos ni de color: algunas cámaras no leen un QR claro sobre oscuro. El QR del banco para Bre-B es una imagen que sube el dueño y se muestra tal cual.
- **El estado siempre se escribe** ("Nuevo", "Preparando", "Listo", "Cancelado"). Nunca se comunica solo con el color, igual que el nombre siempre acompaña al color del comensal.

## Tipografía

- **Bricolage Grotesque** (Google Fonts) para el logotipo y los títulos (`display`, `title`). Pesada y con carácter: es la voz de la marca.
- **Inter** (Google Fonts) para todo lo demás (`heading`, `body`, `label`, `small`).
- El logotipo es la palabra `parche` en minúsculas, Bricolage Grotesque 800, color `accent-text`. Todavía no hay un logo gráfico.

## Forma y espacio

- Móvil primero: la pantalla de referencia mide 390 px de ancho, con margen lateral `space-5`.
- Todo lo que se toca mide al menos 44 × 44 px.
- `radius-md` para chips y botones pequeños, `radius-lg` para los botones grandes del pie, `radius-pill` para avatares.
- Sin sombras ni degradados: la jerarquía sale del contraste entre `ground`, `surface` y `accent`.

## Íconos

- Trazo de 2 px, esquinas redondeadas, estilo Lucide (por ejemplo, `lucide-react`). Tamaño 18 a 22 px.
- Un botón que solo tiene ícono lleva `aria-label` (por ejemplo, la campana de "Llamar al mesero").

## Patrones del menú del cliente

- **Encabezado:** logotipo a la izquierda; a la derecha, negocio, mesa y "Demo" en `small` `ink-muted`.
- **Saludo:** "¿Qué pide el parche?" en `title`, en una línea. Debajo, en fila, los avatares de quienes están pidiendo en la mesa (36 px, que no se tocan) con el nombre al lado en `small` `ink-muted`. El propio también lleva su inicial (en `accent`), y su nombre dice "(tú)". "Tú" dentro del avatar queda para los indicadores pequeños de las filas de productos.
- **Primer vistazo:** en un iPhone (390 × 844, y también con las barras de Safari) el primer producto se ve completo sin hacer scroll. Encabezado, saludo, avatares y avisos van con poco espacio vertical entre sí.
- **Categorías:** chips de 44 px de alto, fijos arriba al hacer scroll. La fila empieza y termina con el mismo margen lateral que los productos (`space-5`), también al desplazarla o al quedar fija. El menú es una sola lista con una sección por categoría: tocar un chip lleva a su sección, y el seleccionado cambia solo al bajar. Al llegar al final de la página, el seleccionado es la última categoría, y si las últimas secciones son cortas, se recorren en orden sin saltarse ninguna. El seleccionado tiene fondo `ink` y texto `on-ink`; los demás, fondo `surface`.
- **Producto:** nombre en `heading`; debajo, precio y quién lo pidió en `small` `ink-muted`. A la derecha, el botón de agregar (`surface`) o la cantidad con el color de quien lo pidió.
- **Producto agotado:** nombre en `ink-muted` y "Agotado", sin botón.
- **Pie:** total de la mesa en `small`; botón "La mesa" (`surface`); botón de ícono para llamar al mesero (la campana, `surface`, 56 px; ver "Llamar al mesero"); y "Pedir" en `accent` con el total del carrito propio. Respeta el área segura del iPhone (`env(safe-area-inset-bottom)`).

## La cuenta y el pago

- **Entrada.** "La cuenta" se abre desde "La mesa" ("Ver la cuenta"). Con la cuenta pedida, el pie cambia "Pedir" por "Pagar mi parte" en `accent`. Si un pago ya cubre la parte propia, el pie no ofrece pagar: muestra el estado en `small` con ícono ("Tu parte está paga" o "Tu pago está por confirmar") y "Ver la cuenta" en `surface`; desde la cuenta se pueden cubrir partes de otros.
- **Arriba, el aviso de la propia parte** en `body` con ícono: "Beto pagó tu parte.", "Pagaste tu parte." o "Falta que el mesero lo confirme.". En un negocio demo, antes de todo: "Demo: ningún pago es real.".
- **"Tu parte".** Las líneas en `small` (cantidad × producto a la izquierda, lo que cuesta a la derecha) y el total en `heading`.
- **"La mesa".** Cada persona con su avatar, su nombre, el estado escrito en `small` `ink-muted` ("Sin pagar", "Pago por confirmar", "Pagado, pagó Beto") y su monto a la derecha. Quien el mesero quitó dice "(ya no está)". Abajo: total de la mesa, pagado, por confirmar y lo que falta.
- **Acciones.** Quien el mesero no ha confirmado ve la cuenta pero no las acciones: en su lugar, con ícono, "Cuando el mesero te confirme en la mesa, podrás pedir la cuenta y pagar." "Pagar mi parte" en `accent` es la acción principal. "Pedir la cuenta" va en `surface`, con segunda confirmación ("Nadie en la mesa podrá pedir más. El mesero puede reabrirla.").
- **Pagar.** Una casilla de 44 px por cada parte sin pagar (la propia, marcada). La propina en tres opciones: "Sin propina" (por defecto), "10 % sugerido ($1.800)" y "Otro valor"; nunca se suma sin elegirla. Cómo pagar: "Bre-B" o "Efectivo o datáfono con el mesero". El total a pagar en `heading` y el botón en `accent`: "Ya transferí $19.800" o "Pagaré con el mesero".
- **Bre-B.** La llave en `heading` con "Copiar" (`surface`) y el titular en `small`; la imagen del QR, de hasta 240 px, con `radius-md`. En la demo, un ejemplo con "Demo: no es una llave real." y sin "Copiar".
- **Mesero.** En cada mesa, "Cuenta": lo que falta y, en `small` `ink-muted`, el consumo separado de las propinas ("Consumo $43.000. Pagado $25.000. Por confirmar $18.000. Propinas $2.500, más $1.800 por confirmar." o "Propinas por confirmar $1.800."); cada pago muestra lo que recibió el mesero con la propina aparte ("$27.500, incluye $2.500 de propina"); cada parte con su estado escrito; cada pago por confirmar con quién avisó, el método, el monto, la propina y a quiénes cubre, con "Confirmar" (`ink`) y "No llegó" (`surface`, con segunda confirmación). "Registrar pago" en `surface`, y con la cuenta pedida, "Reabrir la cuenta". Los pagos rechazados quedan a la vista en `small` `ink-muted`.
- **Cerrar con pendientes.** Si la vista ya sabe que hay algo pendiente, el primer toque en "Cerrar mesa" muestra la lista (quién falta por pagar y cuánto, pagos por confirmar, pedidos sin entregar); si no, la confirmación de siempre, y si el servidor encuentra pendientes al cerrar, la lista aparece entonces. La opción segura, "Cancelar", es la destacada (`ink` con `on-ink`) y va primero; "Cerrar de todos modos" va como texto `danger` con ícono, sin relleno y en una sola línea.

## Llamar al mesero

- **Comensal.** La campana del pie (`surface`, `aria-label="Llamar al mesero"`) abre una hoja corta: "¿Qué necesitas?" con tres opciones opcionales, ninguna marcada ("Una pregunta", "Cubiertos o servilletas", "Otro"), y "Llamar al mesero" en `ink` con `on-ink`. Nunca `accent`: no compite con "Pedir" ni con "Pagar mi parte".
- **Estado en el pie**, en la misma línea de estado de la parte propia, en `small` con ícono: "Llamaste al mesero" → "El mesero viene en camino" → "Atendido" (este último, durante 2 minutos). Con un llamado activo, la campana lleva un punto `ink` y su `aria-label` dice el estado.
- **Tocar otra vez** abre la hoja con el estado: "Ya no lo necesito" (`surface`) y, después de 3 minutos sin respuesta, "Recordar al mesero" (`ink`).
- **Después de "Ya no lo necesito"** hay que esperar 30 s para volver a llamar (después de "Atendido", no). La hoja lo muestra antes de tocar: "Llamar al mesero" desactivado y, encima, "Podrás llamar de nuevo en 25 s" con cuenta regresiva, en `small` `ink-muted`, sin ícono: la espera no es un error. Al llegar a 0, el botón se activa solo.
- **Los errores al llamar** (un límite, la red, el servidor) se ven dentro de la hoja, encima del botón, en `danger` con ícono; nunca en el pie, que queda detrás de la hoja.
- **Mesero.** "Llamados" va arriba de las mesas, solo si hay alguno activo, del más antiguo al más nuevo. Cada llamado: "Mesa 6" en `heading`, quién llama y el motivo en `body` ("Ana: Una pregunta", con "(sin confirmar)" en `ink-muted` si aplica) y cuánto lleva en `small` ("ahora", "3 min"). "Voy" en `ink` es la acción principal del llamado; "Atendido" en `surface`. Después de "Voy": "Va Carlos" en `small` y solo "Atendido".
- **Esperando.** Un llamado que lleva 2 minutos o más sin "Voy" muestra arriba la franja `estado-nuevo` de la cocina, con el texto escrito encima en `on-accent`: "Esperando 3 min". Nunca el color solo.
- **Sonido.** Mientras el audio no esté activo, arriba de la vista: "Activa el sonido para oír los llamados. Solo suena con esta vista abierta y la pantalla encendida." con "Activar sonido" (`ink`). El título de la pestaña lleva la cuenta: "(2) Llamados · Mesas abiertas".
- En la tarjeta de la mesa, quien llamó aparece en `small`: "Ana llamó".

## Modo mesero

- Para quien no tiene celular, no tiene datos o prefiere pedirle al mesero. El mesero hace lo mismo que haría la persona desde su celular, con las mismas reglas. Parche no reemplaza al mesero: le quita trabajo cuando se puede.
- **Abrir mesa.** "Abrir mesa" (`surface`, con ícono) va al lado del título de "Mesas abiertas". Abre una hoja con los números de las mesas en una cuadrícula de 4 columnas: botones de 56 px de alto, en `surface`, con el número en `heading`. Una mesa ocupada no tiene fondo, lleva el número en `ink-muted` con "Abierta" escrito debajo, y no se puede tocar. Tocar una libre la abre, y la hoja pasa a "Agregar a la mesa 5".
- **Agregar persona.** Cada mesa tiene "Agregar persona" (`surface`). Abre una hoja con quienes ya están y, abajo, junto al pulgar, el campo "Nombre" y "Agregar" (`ink`). Después de agregar a alguien, el campo queda vacío y con el foco, listo para la siguiente persona. Quien agrega el mesero nace confirmada: en la lista del mesero dice "Sin celular" en vez de "Confirmado".
- **Pedir por alguien.** Cada persona confirmada tiene "Pedir" (`surface`) en su fila; quien no está confirmada no lo tiene (primero se confirma). "Pedir" abre la página "Pedir para Doña Marta", con "Mesa 5" debajo en `small` `ink-muted`.
  - Los chips de categorías van fijos arriba, como en el menú del cliente.
  - Cada producto es una fila: el nombre en `heading`, el precio en `small` `ink-muted` y, a la derecha, "+" (`surface`, 48 px).
  - Con cantidad, el control pasa a "− 2 +": los botones en `surface` de 48 px y la cantidad en el color fijo de la persona, con `on-accent`. Así se alcanza con el pulgar y se ve de un vistazo qué lleva.
  - Tocar el nombre abre una hoja corta para escribir la nota.
  - Un producto agotado lleva el nombre en `ink-muted` y "Agotado", sin botón.
- **Revisar.** Abajo, fijo, va "Revisar el pedido" en `accent`, con cuántos productos lleva y el total: es la única acción principal de la página. Abre la hoja "Revisar el pedido", con cada línea ("2 × Tinto", la nota debajo y lo que cuesta a la derecha), el total en `heading` y "Enviar a la cocina" en `accent`. Nada se envía sin pasar por este paso: un toque equivocado no llega a la cocina.
- **Enviado.** La página dice "Listo. El pedido de Doña Marta va para la cocina." con "Volver a las mesas" (`ink`) y "Pedir algo más para Doña Marta" (`surface`).
- **Parte paga.** Si la parte de la persona ya tiene un pago, la página lo dice arriba, en `body` con ícono: "La parte de Ana ya está paga. Lo que pidas irá a una parte aparte: Ana (2)." Si el pago está por confirmar: "La parte de Ana tiene un pago por confirmar. …". Mientras "Ana (2)" siga sin pagar, lo que se pida después para Ana suma a esa misma parte; cuando se paga, lo siguiente va a "Ana (3)". Esa parte se cobra con "Registrar pago", como cualquier otra.
- **Errores** (un producto agotado, la cuenta pedida, la red) van dentro de la hoja de revisión, encima de "Enviar a la cocina", en `danger` con ícono.
- **En el celular de la persona.** En "La mesa", un pedido que hizo el mesero lleva debajo de su estado "Lo pidió Andrés" (el primer nombre, en `small` `ink-muted`). Su carrito no cambia.
- **Quien ya pagó su parte** no ve botones para agregar productos en el menú. Arriba, con ícono: "Ya pagaste tu parte. Para pedir algo más, llama al mesero." La campana está en el pie.

- **Pendientes de antes.** Si el mesero va a confirmar a alguien en una mesa que lleva más de 2 horas sin actividad y tiene algo pendiente (consumo sin pagar, pagos por confirmar o pedidos sin entregar), puede que el grupo que se fue la haya dejado así y que quien escaneó sea de otro grupo. Antes de confirmar, se abre la hoja "Pendientes de antes":
  - "La mesa 4 tiene pendientes de antes. Revísala antes de confirmar a Ana." en `body`, y la lista como en "Cerrar con pendientes" ("Beto no ha pagado $18.000.", "1 pago por confirmar.", "1 pedido sin entregar.").
  - "Es el mismo grupo: confirmar" (`ink`, el caso más común), "Es un grupo nuevo: cerrar la anterior" (`surface`) y "Cancelar" (texto `ink-muted`). Cerrar la anterior no pierde nada: su saldo pasa a "Saldos pendientes".
  - Después de cerrar la anterior, arriba de la vista, como `role="status"` y con "Entendido" (`surface`): "Cerramos la sesión anterior de la mesa 4. Su saldo quedó en Saldos pendientes. Quienes llegaron deben escanear el código otra vez."
  - En "Abrir mesa", una mesa en ese estado sí se puede tocar: va en `surface` con "Revisar" escrito debajo del número. Abre la misma hoja, con "Es el mismo grupo: ir a la mesa" (`ink`, cierra la hoja y lleva a su tarjeta) y "Es un grupo nuevo: cerrar la anterior y abrirla" (`surface`).
- **Saldos pendientes.** Debajo de las mesas abiertas, solo si hay alguno: "Saldos pendientes" en `title` y, en `small` `ink-muted`, "Mesas cerradas con plata pendiente, de los últimos 30 días." Los saldos son una lista de filas que se abren (ver "Filas que se abren"): cerrada, cada fila es una línea, "Mesa 1 · jueves · Falta $59.500" ("Mesa 1" y lo que falta en `label` `ink`; el día en `body` `ink-muted`: "hace 2 h" en las últimas 24 h, el día de la semana en la última semana y "20 nov" antes). Abierta, primero "Se cerró el jueves a las 11:02 p. m." en `small` `ink-muted` (en las últimas 24 h, "Se cerró hace 2 h 10 min"; pasada una semana, la fecha: "Se cerró el 20 de noviembre a las 11:02 p. m."), y debajo la misma "Cuenta" de una mesa abierta: cada parte con su estado, los pagos por confirmar con "Confirmar" y "No llegó", y "Registrar pago" (`surface`). Cuando no queda nada por cobrar, el saldo sale de la lista.
- **Dar por perdido** (solo el dueño; el mesero no ve el botón). "Dar por perdido" en `surface`, con segunda confirmación en el mismo lugar, en un recuadro con borde `line`: "¿Dar por perdidos $18.000 de la mesa 4? Sale de esta lista y queda registrado que lo hiciste tú." "Cancelar" es la destacada (`ink`) y va primero; "Dar por perdido" va como texto `danger` con ícono, sin relleno: no se deshace. Con pagos por confirmar no se ofrece: en su lugar, en `small` `ink-muted`, "Primero confirma o marca \"No llegó\" en los pagos por confirmar."

## Wi-Fi

- Para quien tiene celular pero no tiene datos: no puede abrir el QR de la mesa, porque es una página web. La red le llega antes, por la tarjeta impresa o desde el celular de alguien que ya está conectado.
- **El dueño** la configura en "Pagos y Wi-Fi" (antes "Bre-B"), en la sección "Wi-Fi para tus clientes": "Nombre de la red" y "Clave" (con "Déjala vacía si la red no tiene clave." en `small` `ink-muted`), "Guardar el Wi-Fi" (`ink`), "Imprimir la tarjeta" (`surface`) y "Quitar el Wi-Fi" (texto `ink-muted`). Arriba, una línea en `small` con ícono: "Solo la ven tus clientes confirmados en una mesa, tu personal y quien lea la tarjeta impresa."
- **"Compartir el Wi-Fi"** es una hoja con el QR (240 px, `radius-md`, ver "Códigos QR"), "Que la otra persona lo escanee con la cámara: se conecta sin escribir la clave." en `body`, y debajo "Red" y "Clave" (`small` `ink-muted`) con su valor en `heading`; sin clave, "Red abierta, sin clave." Se abre desde:
  - "La mesa", en el celular de quien ya está confirmado: "Compartir el Wi-Fi" (`surface`, con ícono), junto a "Ver la cuenta". Quien no está confirmado no lo ve.
  - La vista del mesero: botón de ícono (`surface`, 44 px, `aria-label="Compartir el Wi-Fi"`) junto a "Abrir mesa".
- **La tarjeta para imprimir** (`/personal/pagos/wifi`) es lo único de esta parte con carácter propio: va siempre en el tema `dia`, sobre papel. El nombre del negocio en `display`, "Wi-Fi" en `title`, el QR grande (6 cm), y la red y la clave en `title`, para leerlas desde la mesa. Abajo, en `body`: "Escanea con la cámara para conectarte. Después, escanea el código de tu mesa para pedir." En la pantalla, encima de la tarjeta, "Imprimir" en `accent` y "Volver" (`surface`); al imprimir solo sale la tarjeta, con un borde `line` para recortarla.

## App instalable

- Solo el personal la instala (mesero, cocina y dueño): la usan todos los días. Al comensal nunca se le invita a instalar nada; usa Parche una vez por visita.
- **Ícono.** La "p" del logotipo, en Bricolage 800 y `accent-text` (`noche`) sobre `ground` (`noche`). La letra ocupa el 62 % del alto (lo que se ve, del tope del ojo al final del trazo) y su tinta va centrada: el ojo cae un poco arriba del centro y el trazo baja, con aire arriba y abajo para que no toque los bordes ni las esquinas que redondea el celular. Es lo único de esta parte con carácter propio: entre los íconos del celular se reconoce por la letra, no por un dibujo. Sin bordes, sombras ni degradados.
  - 192 y 512 px; 512 "maskable" con la letra un poco más chica (60 %), para que las esquinas de su caja queden dentro del círculo central del 80 % (Android recorta el resto); 180 px para el iPhone (`apple-touch-icon`, que iOS redondea solo).
  - Los PNG salen de `web/scripts/iconos.mjs`, que los dibuja en canvas con estos tokens midiendo la tinta de la letra. No se editan a mano.
- **Manifest:** "Parche", `standalone` (sin barra del navegador, con la hora y la batería), `theme_color` y `background_color` en `ground` (`noche`), y empieza en `/personal`.
- **"Parche en tu celular"** es una tarjeta en el inicio del personal, debajo del saludo, con borde `line` y `radius-lg`. No se abre sola ni tapa nada; desaparece con la app instalada.
  - En Android o Chrome: "Instálala para abrirla desde el inicio, como cualquier app." con "Instalar Parche" (`surface`, con ícono). La acción principal de la pantalla sigue siendo la del pie.
  - En el iPhone (Safari no tiene botón para instalar): los pasos, numerados porque son una secuencia. 1. Toca Compartir (con su ícono). 2. Elige "Agregar a inicio". 3. Abre Parche desde el ícono e ingresa otra vez: la app no comparte la sesión con Safari.
  - "Ahora no" (texto `ink-muted`) la oculta en ese navegador por 7 días; después vuelve a aparecer.
  - Mientras está oculta, en su lugar queda un enlace discreto, "Instalar en el celular" (`small` `ink-muted`, subrayado, con el ícono de descarga y 44 px de alto), que la vuelve a mostrar. Con la app instalada, o en un navegador que no la puede instalar, no aparece ni la tarjeta ni el enlace.
- **Sin conexión.** Si una pantalla del personal no carga por falta de internet, el service worker muestra una página mínima en `noche`: el logotipo, "Sin conexión" en `title`, "Parche necesita internet para mostrar las mesas y la cocina. Revisa el Wi-Fi o los datos del celular." en `body` y "Intentar de nuevo" en `accent`, la única acción.

## Notificaciones

- Para que el personal se entere con el celular bloqueado. Cada persona las activa en su dispositivo; nadie las recibe sin activarlas. El mesero recibe lo de las mesas, la cocina los pedidos y el dueño ambos.
- **Lo que dice una notificación:** el título es la mesa ("Mesa 4") y el texto, qué pasó: "Llamado al mesero", "Siguen esperando al mesero", "Alguien espera confirmación", "Pago por confirmar" o "Pedido nuevo". Nunca nombres ni montos: se ve en la pantalla bloqueada. Con el ícono de la app. Una nueva de la misma mesa y el mismo tipo reemplaza a la anterior (el recordatorio reemplaza al llamado), salvo en el iPhone, que todavía no lo soporta y las apila. La de "Probar" se titula "Prueba": iOS ya agrega "from Parche" debajo del título. Al tocarla se abre "Mesas abiertas" o la cocina.
- **"Notificaciones"** es una tarjeta en el inicio del personal, debajo de "Parche en tu celular" (o en su lugar), con borde `line` y `radius-lg`, como ella. "Notificaciones" en `heading` y, en `body` `ink-muted`, lo que le llega a esa persona:
  - mesero: "Te avisamos los llamados, quién espera confirmación y los pagos por confirmar, aunque tengas el celular bloqueado."
  - cocina: "Te avisamos cada pedido nuevo, aunque la pantalla esté apagada."
  - dueño: "Recibes en este celular lo del mesero y lo de la cocina. Actívalas solo si las quieres."
- **Estados de la tarjeta:**
  - Sin activar: "Activar notificaciones" (`surface`, con el ícono de la campana). El navegador pide permiso solo después de ese toque, nunca al abrir la pantalla.
  - En el iPhone sin la app instalada (Safari no las permite en una pestaña): "En el iPhone llegan con Parche instalada. Agrégala a inicio y actívalas desde ahí." Sin botón.
  - Bloqueadas: con el ícono de la campana tachada, "Las notificaciones están bloqueadas para Parche." y cómo desbloquearlas: en el iPhone, "Actívalas en Ajustes > Notificaciones > Parche."; en Android, "Actívalas en los ajustes del sitio, en el candado junto a la dirección, o en Ajustes > Apps > Parche > Notificaciones."
  - Activas: con el ícono de la campana, "Activas en este celular." en `body` `ink`, "Probar" (`surface`) y "Desactivar" (texto `ink-muted`). Después de "Probar", en `small` `ink-muted` y como `role="status"`: "Enviamos una de prueba. Debe llegar en unos segundos."
  - Un error al activar va debajo, en `small` `danger` con ícono.
- Si el servidor no tiene las notificaciones configuradas, o el navegador no las soporta, la tarjeta no aparece.
- **Al salir** de la app en un dispositivo, sus notificaciones se desactivan: el celular de otra persona no sigue recibiendo los avisos de quien salió.

## Acciones en listas del personal

- En las vistas del personal con varios elementos en la misma pantalla (por ejemplo, las mesas abiertas), `accent` no alcanza: es una sola acción principal por pantalla.
- La **acción principal de cada elemento** (por ejemplo, "Confirmar a los 3") usa relleno `ink` con texto `on-ink`, `radius-lg` y al menos 44 px de alto.
- Las **acciones secundarias o destructivas** del elemento ("Cerrar mesa", "Quitar") van en `surface` con texto `ink` y piden una **segunda confirmación en el mismo lugar**: "¿Cerrar la mesa 4?", con "Sí, cerrar" y "Cancelar". Si confirmar puede perder algo (cerrar con consumo sin pagar), la opción segura pasa a ser la destacada y la peligrosa va en `danger` (ver `danger` en Color).
- Si la acción tiene consecuencias de dinero, la segunda confirmación las dice con el monto, en un recuadro con borde `line` debajo del elemento. Por ejemplo, al quitar a alguien que ya pidió: "Juan tiene $23.000 en pedidos. Seguirán en la cuenta de la mesa."
- **Mesa lista para cerrar.** Con la mesa pagada, sin pagos por confirmar, sin pedidos por entregar y sin nadie por confirmar, lo que sigue es cerrarla: "Cerrar mesa" pasa a ser la acción principal de la tarjeta (`ink` con `on-ink`), y "Sí, cerrar" también.
- **"Pagada" va una sola vez**, junto al número de la mesa. La sección "Cuenta" de la tarjeta solo dice lo que falta ("Falta $25.000").
- `accent` sigue reservado para la única acción principal de la pantalla, si la hay.
- **Estado de la actualización:** bajo el título de una vista del personal que se actualiza sola, en `small` `ink-muted` y como `role="status"`: "En vivo: los cambios llegan al instante." o "Reconectando. Mientras tanto, se actualiza cada 15 segundos." Sin colores ni íconos: no es un error. El menú del cliente no muestra este estado.

## Filas que se abren

- Para listas que se revisan de vez en cuando y donde cada elemento tiene mucho adentro (por ejemplo, "Saldos pendientes"): cerradas, se lee la lista entera de un vistazo; se abre solo la que se va a trabajar.
- La lista va en un solo recuadro con borde `line` y `radius-lg`, con las filas separadas por `line`; en pantallas anchas no pasa de 672 px (`max-w-2xl`).
- **Fila cerrada:** una línea con lo que identifica al elemento y lo que pide atención, separados por " · " (por ejemplo, "Mesa 1 · jueves · Falta $59.500"). Lo que identifica y el monto en `label` `ink`; el resto en `body` `ink-muted`. A la derecha, una flecha hacia abajo en `ink-muted`. Toda la fila es el botón (al menos 56 px de alto) y lleva `aria-expanded`.
- **Fila abierta:** la flecha gira hacia arriba (sin animación con movimiento reducido) y el contenido aparece debajo, dentro del mismo recuadro, con el mismo relleno lateral. Varias pueden estar abiertas a la vez; tocar la fila otra vez la cierra.
- Las acciones van dentro de la fila abierta, nunca en la línea cerrada: así no se toca "Registrar pago" o "Dar por perdido" por error al pasar por la lista.
- Las fechas se leen días después: en las últimas 24 h, "hace 2 h"; en la última semana, el día ("el jueves a las 11:02 p. m."); antes, la fecha ("el 20 de noviembre a las 11:02 p. m."). Siempre en la hora de Colombia, "a la 1:05" y "a las 11:02". En la línea cerrada, la forma corta: "hace 2 h", "jueves", "20 nov".

## Pantalla de cocina

- Se usa en una tablet o un computador en horizontal (1024–1366 px), mirada a 2–3 m, a veces con las manos mojadas. Tema `noche` por defecto.
- Tipografía propia: `cocina-mesa` (56 px, Bricolage) para el número de mesa, `cocina-linea` (28 px) para "2 × Tinto", `cocina-nota` (22 px, `ink-muted`) para la nota y `cocina-etiqueta` (20 px) para el estado, la hora y los botones.
- Los botones miden al menos 64 px de alto, con `radius-lg`. La acción principal de cada pedido ("Empezar", "Listo", "Entregado", "Entendido") va en `ink` con `on-ink`; la secundaria ("Ya está listo"), en `surface`. "Listo", "Ya está listo" y "Entregado" esperan 5 s antes de enviarse, con "Deshacer" (en `ink`) y la cuenta regresiva escrita. No hay `accent` en esta pantalla.
- Una tarjeta por mesa, con sus pedidos en orden de llegada a la cocina. Las tarjetas van en columnas de al menos 27rem (432 px) que crecen para llenar el ancho: dos columnas a 1366 px (aun con una barra de desplazamiento de 15 px) y tres a 1920 px. Ver todas las mesas sin tocar la pantalla importa más que un nombre largo en una sola línea. Si un nombre se parte ("12 × Arepa de chócolo con quesito" mide 466 px), su segunda línea y la nota empiezan donde empieza el nombre, no debajo de la cantidad (sangría colgante), para que se lea como un solo producto. "Listos para llevar" queda fija a la derecha. Cada pedido empieza con una franja de estado: el estado escrito a la izquierda y cuánto lleva a la derecha, corto para leerse de lejos ("ahora", "6 min", "1 h 5 min"). Los listos pasan a la columna "Listos para llevar", a la derecha.
- Un pedido cancelado queda en su tarjeta hasta que alguien toque "Entendido": la franja dice "Cancelado" (con un ícono), debajo "El mesero lo canceló." y las líneas tachadas.
- Sin nombres de comensales ni montos: la cocina solo necesita la mesa, qué hacer y la nota.

## Implementación

Mapea estos tokens a variables CSS y a la configuración de Tailwind (`colors`, `fontFamily`, `spacing`, `borderRadius`) con los mismos nombres, y cambia de tema con un atributo `data-theme="noche"` o `data-theme="dia"` en la raíz.
