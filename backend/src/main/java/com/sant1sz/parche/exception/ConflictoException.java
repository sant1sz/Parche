package com.sant1sz.parche.exception;

/** La operación no se puede hacer en el estado actual de los datos. Responde 409 con su código. */
public class ConflictoException extends RuntimeException {

    private final String codigo;

    public ConflictoException(String codigo, String mensaje) {
        super(mensaje);
        this.codigo = codigo;
    }

    public static ConflictoException mesaLlena(int maximo) {
        return new ConflictoException("MESA_LLENA", "La mesa ya tiene " + maximo + " personas. Pide ayuda al personal.");
    }

    public static ConflictoException listaDesactualizada() {
        return new ConflictoException("LISTA_DESACTUALIZADA",
                "La mesa cambió mientras la mirabas. Revisa la lista y vuelve a confirmar.");
    }

    public static ConflictoException mesaCerrada() {
        return new ConflictoException("MESA_CERRADA", "La mesa ya está cerrada.");
    }

    public String getCodigo() {
        return codigo;
    }
}
