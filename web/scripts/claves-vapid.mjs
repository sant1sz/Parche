// Genera un par de claves VAPID (RFC 8292) para las notificaciones push: una clave P-256 de ECDSA.
// Uso, desde web/:  node scripts/claves-vapid.mjs
// Imprime las tres líneas para el .env de la raíz. La privada no se guarda en ningún archivo: cópiala tú
// y no la subas al repositorio. Cambiar las claves obliga a activar otra vez las notificaciones en cada
// dispositivo.
import { webcrypto } from "node:crypto";

const { subtle } = webcrypto;
const par = await subtle.generateKey({ name: "ECDSA", namedCurve: "P-256" }, true, ["sign", "verify"]);
// La pública, sin comprimir (65 bytes, empieza por 0x04): la que usa el navegador al suscribirse.
const publica = Buffer.from(await subtle.exportKey("raw", par.publicKey)).toString("base64url");
// La privada: el escalar d de 32 bytes, en base64url (ya viene así en el JWK).
const { d: privada } = await subtle.exportKey("jwk", par.privateKey);

console.log("# Notificaciones push (VAPID). Pega estas líneas en el .env de la raíz y reinicia el backend.");
console.log(`VAPID_CLAVE_PUBLICA=${publica}`);
console.log(`VAPID_CLAVE_PRIVADA=${privada}`);
console.log("# Un correo o una página donde el servicio de push pueda contactarte si algo falla.");
console.log("VAPID_CONTACTO=mailto:tu-correo@example.com");
