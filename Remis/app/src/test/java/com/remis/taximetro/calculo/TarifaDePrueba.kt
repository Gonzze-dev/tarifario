package com.remis.taximetro.calculo

/**
 * Tarifa fija para los tests (la del ejemplo del plan: bandera 1000, cuadra de 100 m a 100, 5 min gratis,
 * bloque de 1 min a 100). Así los tests no dependen de los valores por defecto de la app, que cambian.
 */
val TARIFA_DE_PRUEBA = Tarifa(
    bandera = 1000,
    precioCuadra = 100,
    metrosPorCuadra = 100,
    minutosGratis = 5,
    minutosPorBloque = 1,
    precioBloque = 100,
)
