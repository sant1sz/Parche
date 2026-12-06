package com.sant1sz.parche.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * La suscripción del navegador, tal como la da {@code PushSubscription.toJSON()}: el endpoint del
 * servicio de push y las claves del dispositivo (base64url). {@code expirationTime} se ignora.
 */
public record SuscripcionPushRequest(
        @NotBlank @Size(max = 1000) String endpoint,
        @NotNull @Valid Claves keys) {

    public record Claves(
            @NotBlank @Size(max = 100) String p256dh,
            @NotBlank @Size(max = 50) String auth) {
    }
}
