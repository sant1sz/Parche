package com.sant1sz.parche.dto;

/**
 * La clave pública VAPID del servidor, para suscribirse ({@code applicationServerKey}). null: el push no
 * está configurado en este servidor y la web no ofrece activarlo.
 */
public record ClavePushResponse(String clavePublica) {
}
