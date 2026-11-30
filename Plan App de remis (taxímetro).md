# Plan: App de remis (taxímetro)

Nov 29, 2026 · @Gonzalo

## Resumen

Una APK de Android para que dos remiseros de Gualeguaychú calculen lo que cobran, como un taxímetro en el celular. No hay pedidos por la app, ni cuentas, ni servidor: todo queda en el teléfono.

Decisiones tomadas:

- Dos modos: **taxímetro** por GPS (botón Iniciar, sin direcciones) y **presupuesto** con origen y destino.
- Una cuadra se cobra recién cuando se completa (a los 100 m, 200 m…).
- Espera configurable: manual con botón o automática al quedar parado, con minutos gratis y cobro por bloques de tamaño configurable.
- Una sola tarifa, editable desde la app. Redondeo opcional.
- Terminar el viaje exige mantener apretado el botón 1,5 s.
- Historial de viajes con totales del día y del mes.
- Celulares: Samsung (mamá, y el de pruebas) y Motorola (padrastro).

## Pantallas y funciones

Cuatro pestañas abajo; la app abre en Taxímetro. Botones y números grandes en todas.

### 1. Taxímetro (principal)

- Botón grande **INICIAR**: desde ahí el GPS mide el recorrido y suma cuadras completas.
- En pantalla: total en grande, cuadras, tiempo de espera, tiempo total y precisión del GPS.
- Aviso visible cuando la espera está contando.
- Espera manual: botón **ESPERA / SEGUIR**. Espera automática: arranca sola a los N segundos parado y se corta al moverse.
- **TERMINAR**: mantener apretado 1,5 s. El botón se llena mientras se aprieta y vibra al completar; soltar antes no hace nada.
- Sigue midiendo con la pantalla apagada (servicio con notificación fija que muestra el total). Con la app abierta, la pantalla no se apaga.
- No necesita internet.
- Al terminar: resumen (bandera, cuadras, espera, total), se guarda en el historial y aparece **Nuevo viaje**.

### 2. Presupuesto

- Inicio y fin escribiendo la dirección (ej. "Molinari 1865") o tocando el mapa. Búsqueda limitada a Gualeguaychú.
- Si hay varios resultados, se elige de una lista. Al tocar el mapa se muestra la dirección más cercana.
- Dibuja la ruta por calles, respetando las manos, y muestra metros, cuadras y precio.
- Campo opcional de minutos de espera estimados.
- Necesita internet.

### 3. Historial

- Lista de viajes, el más nuevo arriba: fecha, hora, cuadras, espera y total.
- Totales del día y del mes.
- Borrar un viaje o todos, con confirmación.
- Se guarda en el teléfono; si se desinstala la app, se pierde.

### 4. Configuración

- Bajada de bandera y precio por cuadra, en pesos. Metros por cuadra: 100 por defecto.
- Minutos de espera gratis, tamaño del bloque de espera en minutos y precio por bloque.
- Modo de espera: manual o automático; segundos parado para que arranque la automática.
- Redondeo del total: exacto, o a 10, 50 o 100 pesos.
- Ejemplo en vivo ("10 cuadras + 8 min de espera = …") para comprobar la tarifa antes de guardar.
- Botón para quitar la app de la optimización de batería.

## Cálculo de la tarifa

El total es la bajada de bandera, más las cuadras completas, más la espera cobrable, y después se redondea si así está configurado.

```latex
\text{Total} = \text{Bandera} + \left\lfloor \frac{\text{metros}}{\text{metros por cuadra}} \right\rfloor \times \text{precio cuadra} + \text{Espera}
```

```latex
\text{Espera} = \left\lceil \frac{\max(0,\ \text{min de espera} - \text{min gratis})}{\text{min por bloque}} \right\rceil \times \text{precio bloque}
```

- Cuadras: se redondea para abajo. 350 m son 3 cuadras; la cuarta se suma al llegar a 400 m.
- Espera: un bloque empezado se cobra entero ("o fracción"). Con bloque de 1 minuto equivale a cobrar por minuto.
- La espera solo cuenta mientras está activa, ya sea con el botón o en modo automático.
- Redondeo: al múltiplo más cercano de 10, 50 o 100 pesos.

Ejemplo con valores de prueba (bandera 1000, cuadra 100, 5 min gratis, bloque de 1 min a 100):

| Concepto | Dato | Importe (pesos) |
| --- | --- | --- |
| Bajada de bandera | — | 1000 |
| Cuadras | 1250 m = 12 cuadras | 1200 |
| Espera | 8:20 min − 5 gratis = 3:20 → 4 bloques | 400 |
| **Total** |  | **2600** |

Cómo el GPS cuenta metros (valores iniciales, se ajustan con las pruebas):

- Se descartan lecturas con precisión peor que 30 m.
- Solo se suma un tramo cuando el auto se alejó al menos 10 m (o la precisión, si es mayor) del último punto aceptado. Así el "temblor" del GPS estando parado no suma.
- Se descartan saltos imposibles, de más de 150 km/h.
- "Parado" para la espera automática: menos de 5 km/h.

## Tecnología y estructura

Es un proyecto nativo de Android Studio en Kotlin, sin servidor ni claves pagas.

| Parte | Herramienta | Nota |
| --- | --- | --- |
| Lenguaje e interfaz | Kotlin + Jetpack Compose (Material 3) | minSdk 24 (Android 7), targetSdk 35 |
| Mapa | osmdroid (OpenStreetMap) | Gratis, sin clave |
| Buscar direcciones | Nominatim | Gratis, límite de 1 consulta por segundo |
| Ruta por calles | OSRM (servidor público) | Gratis, respeta las manos |
| GPS | LocationManager + servicio en primer plano | No depende de Google Play Services |
| Tarifa | DataStore | Guardado en el teléfono |
| Historial | Room (SQLite) | Guardado en el teléfono |
| Tests | JUnit | Corren en la PC con `./gradlew test` |

La idea central es que el cálculo del taxímetro sea una clase de Kotlin puro (`Taximetro`) que recibe puntos (posición, precisión, velocidad, hora) y no sabe de dónde vienen. La alimentan tres fuentes intercambiables: el GPS real, el simulador interno y el emulador. Así se prueba igual que en el auto.

```
Remis/
  app/src/main/java/com/remis/taximetro/
    MainActivity.kt          pestañas y permisos
    calculo/Tarifa.kt        datos de la tarifa + cálculo del total
    calculo/Taximetro.kt     filtro GPS, cuadras y espera (puro, testeable)
    gps/TaximetroService.kt  servicio en primer plano + notificación
    gps/FuenteUbicacion.kt   GPS real / simulado
    datos/TarifaRepo.kt      guardar configuración
    datos/Historial*.kt      Room: viajes guardados
    red/Geo.kt               Nominatim y OSRM
    ui/TaximetroScreen.kt
    ui/BotonMantener.kt      botón de 1,5 s con progreso y vibración
    ui/PresupuestoScreen.kt
    ui/HistorialScreen.kt
    ui/ConfigScreen.kt
    ui/MapaOsm.kt
  app/src/debug/             simulador y registro GPS (solo versión de prueba)
  app/src/test/              tests del cálculo y del filtro GPS
  tools/simular_viaje.py     script para el emulador
```

## Pruebas

Hay tres niveles, del más rápido al más real. Cada problema que aparezca en el auto se convierte en un test nuevo del nivel 1.

### 1. Tests automáticos (`./gradlew test`)

Corren en la PC en segundos, sin celular, pasándole a `Taximetro` recorridos inventados.

| Caso | Resultado esperado |
| --- | --- |
| 350 m en línea recta | 3 cuadras |
| 10 min parado con GPS temblando ±15 m | 0 cuadras |
| Parado N s en modo automático | La espera arranca a los N s y se corta al moverse |
| Espera de 8:20 con 5 gratis y bloque de 1 min | 4 bloques |
| Espera en bloques de 5 min | Un bloque empezado se cobra entero |
| Salto de 500 m en 1 s | Se descarta |
| Señal perdida 40 s y vuelve 300 m más adelante | Suma los 300 m, sin inventar |
| Lecturas con precisión de 50 m | Se ignoran |
| Redondeo a 100 pesos | 2640 da 2600; 2650 da 2700 |
| Botón Terminar soltado a 1,2 s | El viaje sigue |

### 2. Script para el emulador (`tools/simular_viaje.py`)

- Manda una posición por segundo al emulador de Android Studio con `adb emu geo fix`.
- Ruta por defecto: Molinari 1865 a Romero 914, con una parada de 6 minutos en el medio.
- Parámetros: archivo de ruta, velocidad (km/h), dónde y cuánto parar, y ruido de GPS para imitar uno real.
- Uso: abrir la app en el emulador, apretar Iniciar y correr el script.

### 3. En el celular (versión de prueba)

- Se instala por depuración inalámbrica desde Android Studio (*Pair Devices Using Wi-Fi*).
- Botón **Simular viaje**: recorre la misma ruta dentro de la app, sin moverse de casa.
- **Registro GPS**: guarda cada lectura (hora, posición, precisión, velocidad, si sumó o no) y se exporta como archivo después de una vuelta real en el auto.
- Prueba real: un recorrido conocido, comparando las cuadras de la app con las contadas a mano o en un mapa.
- Las dos herramientas solo existen en la versión de prueba; la que usan tus viejos no las trae.

## Orden de trabajo e instalación

Primero va lo que se usa en el auto: taxímetro y tarifa. El mapa queda para el final.

1. Proyecto base, pestañas, permisos y Configuración con el cálculo de la tarifa, con sus tests.
2. Clase `Taximetro` con el filtro GPS y la espera, con sus tests.
3. Pantalla Taxímetro, servicio en primer plano y botón de 1,5 s.
4. Simulador interno, registro GPS y `simular_viaje.py`.
5. Historial.
6. Presupuesto con mapa, búsqueda y ruta.
7. Prueba real en el auto con tu Samsung, ajuste del filtro y después instalación en los celulares de tus viejos.

### Instalación en los celulares de tus viejos

- En Android Studio: *Build > Build APK(s)*. Para uso familiar alcanza con la APK de debug; si querés, después se firma una release.
- Pasar la APK por WhatsApp o cable y habilitar "instalar apps desconocidas" la primera vez.
- Primera vez que se abre: permitir **ubicación precisa** (no la aproximada) y **notificaciones**.
- **Samsung**: Ajustes > Batería > Límites de uso en segundo plano, y poner Remis en "Apps que nunca se suspenden". La app tiene un botón que lleva ahí.
- **Motorola**: Ajustes > Batería > Uso de la app > Sin restricciones.
- Actualizar: instalar la APK nueva encima. La tarifa y el historial se mantienen.

### Riesgos

| Riesgo | Qué se hace |
| --- | --- |
| El GPS suma de más o de menos en calles con árboles o edificios | Ajustar el filtro con los registros de la prueba real |
| El teléfono corta la app con la pantalla apagada | Excepción de batería, servicio en primer plano y aviso en pantalla si se perdió señal |
| Una dirección no tiene número cargado en OpenStreetMap | La búsqueda devuelve la calle; se ajusta tocando el mapa |
| Los servidores públicos de Nominatim u OSRM no responden | Solo afecta a Presupuesto; el taxímetro sigue funcionando |
| Se borra la app y se pierde el historial | Opcional a futuro: exportar el historial a un archivo |
