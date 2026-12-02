package com.sant1sz.parche.model;

/** Por qué se cerró una sesión de mesa. Los valores coinciden con el CHECK de la tabla. */
public enum MotivoCierre {
    /** La cerró una persona del personal. */
    MESERO,
    /** Se cerró sola al escanear la mesa, después de mucho tiempo sin actividad. */
    INACTIVIDAD
}
