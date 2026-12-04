package com.sant1sz.parche.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Un pedido que hace el mesero por una persona de la mesa. Se envía completo, sin pasar por el carrito
 * de la persona: si tiene celular, lo que esté eligiendo no cambia.
 *
 * @param items       lo que pide; las líneas del mismo producto con la misma nota se juntan
 * @param nuevaParte  pedir como una parte aparte ("Ana (2)"): para quien ya pagó su parte y quiere algo más
 */
public record PedidoMeseroRequest(
        @NotNull(message = "Falta lo que se pide.")
        @NotEmpty(message = "Agrega al menos un producto.")
        // El tope real (30 líneas distintas) se aplica después de juntar las iguales.
        @Size(max = 100, message = "Un pedido puede tener hasta 30 productos distintos.")
        List<@Valid @NotNull(message = "Falta un producto.") ItemCarritoRequest> items,
        Boolean nuevaParte) {
}
