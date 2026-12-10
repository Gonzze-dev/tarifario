# Plan: App de remis (taxímetro)

Nov 29, 2026 · @Gonzalo · actualizado Nov 30, 2026

## Resumen

Una APK de Android para que dos remiseros de Gualeguaychú calculen lo que cobran, como un taxímetro en el celular. No hay pedidos por la app, ni cuentas, ni servidor: todo queda en el teléfono.

Decisiones tomadas:

- Dos modos: **taxímetro** por GPS (botón Iniciar, sin direcciones) y **presupuesto** con origen y destino. El presupuesto está oculto por ahora (3/12).
- Una cuadra se cobra recién cuando se completa (a los 100 m, 200 m…).
- Espera configurable: manual con botón o automática al quedar parado, con minutos gratis y cobro por bloques de tamaño configurable.
- Una sola tarifa, igual a toda hora y todos los días (sin nocturna ni recargos); solo cambia si se edita en Configuración. Redondeo opcional.
- Terminar el viaje exige mantener apretado el botón 0,7 s, y por 30 s se puede reanudar.
- Si la app se cierra o el celular se reinicia en pleno viaje, se puede continuar sin perder lo medido.
- Historial de viajes con totales del día y del mes; cada viaje guarda la tarifa con la que se cobró.
- Celulares de uso: **Samsung** (mamá) y **Motorola** (padrastro).
- Celular de desarrollo y pruebas: **tu Samsung**, conectado por depuración inalámbrica. No se usa emulador.

## Pantallas y funciones

Tres pestañas abajo (Taxímetro, Historial y Ajustes); la app abre en Taxímetro. Botones y números grandes en todas. La cuarta, Presupuesto, está oculta.

Aspecto: tema claro u oscuro, igual que el celular salvo que se elija otro en Configuración. Claro: fondo blanco, tarjetas gris clarito y un solo color de acento, verde (`Acento` en `ui/tema/Tema.kt`: cambiarlo ahí cambia toda la app). Oscuro: fondo casi negro, tarjetas gris oscuro y el mismo verde más claro (`AcentoOscuro`). TERMINAR es negro en el claro y gris en el oscuro, siempre con letra blanca. Los botones secundarios llevan un borde visible para que no se vean apagados.

### 1. Taxímetro (principal)

- Botón **INICIAR**: un círculo grande en el medio de la pantalla, del color del fondo con borde verde. Hay que mantenerlo apretado 0,3 s: mientras tanto se llena de verde claro desde abajo, y al completarse vibra y arranca el viaje (así no se inicia con un roce). Desde ahí el GPS mide el recorrido y suma cuadras completas.
- En pantalla: total en grande, cuadras, tiempo de espera y tiempo total. La tarjeta de la espera se pone verde mientras cuenta. Cuando el total sube, los dígitos que cambian ruedan hacia arriba (como un cuentakilómetros).
- Del GPS solo se avisa si hay un problema: **Sin señal GPS**, ubicación apagada o sin permiso.
- Espera manual: botón **ESPERA / SEGUIR**, al lado de TERMINAR. Si está activado (viene así), la espera también se corta sola al volver a andar. Espera automática: arranca sola a los N segundos parado y se corta al moverse (ahí TERMINAR ocupa todo el ancho).
- **Salir sin guardar** (arriba a la derecha): cierra el viaje sin pasarlo al historial, por si se inició sin querer. Pide confirmación.
- **TERMINAR**: mantener apretado 0,7 s. El botón se llena mientras se aprieta y vibra al completar; soltar antes no hace nada. Cuenta el tiempo con el reloj, no con una animación, así funciona igual con las animaciones del teléfono apagadas.
- Sigue midiendo con la pantalla apagada (servicio con notificación fija que muestra el total). Con la app abierta, la pantalla no se apaga.
- El viaje en curso se guarda cada pocos segundos. Si el sistema cierra la app, el servicio vuelve a arrancar solo y el viaje sigue sin tocar nada (lo andado mientras tanto se suma en línea recta). Si el celular se reinicia o el sistema no lo vuelve a arrancar, al abrir la app aparece **Continuar viaje** con lo medido hasta ese momento.
- No necesita internet.
- Al terminar: resumen (bandera, cuadras, espera, total), se guarda en el historial y aparece **Nuevo viaje**. Durante 30 s también aparece **Reanudar**, por si se terminó sin querer.

### 2. Presupuesto

**Oculta por ahora (3/12).** Anda a medias: en Gualeguaychú casi ninguna dirección tiene el número cargado en OpenStreetMap, y el pase a Google Maps quedó descartado. El código sigue en la app; para volver a mostrarla, `visible = true` en `Pestana.PRESUPUESTO` (`ui/AppRemis.kt`).

- Inicio y fin escribiendo la dirección (ej. "Molinari 1865") o tocando el mapa. Búsqueda limitada a Gualeguaychú.
- Si hay varios resultados, se elige de una lista. Al tocar el mapa se muestra la dirección más cercana.
- Dibuja la ruta por calles, respetando las manos, y muestra metros, cuadras y precio.
- Campo opcional de minutos de espera estimados.
- Necesita internet.

### 3. Historial

- Lista de viajes, el más nuevo arriba: fecha, hora, cuadras, espera y total.
- Totales del día y del mes.
- Cada viaje guarda la tarifa con la que se cobró: si después se cambia la tarifa, los viajes viejos no se alteran.
- Borrar un viaje o todos, con confirmación.
- **Exportar** a un archivo CSV, para guardarlo o mandarlo por WhatsApp.
- Se guarda en el teléfono y entra en la copia de seguridad de Google del celular, así que se puede recuperar si se reinstala la app. El viaje en curso queda fuera de la copia, para que no aparezca un viaje viejo "sin terminar" al restaurar.

### 4. Configuración

- Bajada de bandera y precio por cuadra, en pesos.
- Valores con los que arranca la app (desde la 1.1; la cuadra pasó de 75 a 96 m en la 1.3): bandera $800, cuadras de 96 m a $200, 6 min de espera gratis y después bloques de 1 min a $180. Una tarifa guardada en Configuración no se toca.
- Minutos de espera gratis, tamaño del bloque de espera en minutos y precio por bloque.
- Modo de espera: manual o automático; segundos parado para que arranque la automática. Con la manual, **Quitar la espera sola al seguir el viaje** (activado por defecto).
- Redondeo del total: exacto, o a 10, 50 o 100 pesos.
- Si se cambia de pestaña (o se toca Atrás) con la tarifa cambiada y sin guardar, pregunta: **Guardar / Volver / No guardar** (con campos en rojo: **Corregir / No guardar**). Atrás, desde cualquier pestaña, vuelve a Taxímetro.
- La tarifa nueva vale para los viajes que se inician después de guardarla; el viaje en curso sigue con la suya.
- **Tema**: igual que el celular (por defecto), claro u oscuro. Se aplica al elegirlo, sin el botón de guardar, y se guarda aparte de la tarifa.
- **Actualizaciones**: versión instalada y **Buscar actualización** (si hay una nueva, la baja e instala de una).
- Botón para quitar la app de la optimización de batería (lleva a la pantalla correcta en Samsung y en Motorola).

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
- Redondeo: al múltiplo más cercano de 10, 50 o 100 pesos; la mitad redondea para arriba.

Ejemplo con valores de prueba (bandera 1000, cuadra 100, 5 min gratis, bloque de 1 min a 100):

| Concepto | Dato | Importe (pesos) |
| --- | --- | --- |
| Bajada de bandera | — | 1000 |
| Cuadras | 1250 m = 12 cuadras | 1200 |
| Espera | 8:20 min − 5 gratis = 3:20 → 4 bloques | 400 |
| **Total** |  | **2600** |

Cómo el GPS cuenta metros (valores iniciales, se ajustan con las pruebas):

- Se descartan lecturas con precisión peor que 30 m.
- Se mide desde un **ancla**, el último punto aceptado. Solo se suma un tramo cuando el auto se alejó del ancla al menos 10 m o **3 veces la precisión** que informa el GPS, lo que sea mayor. Así el "temblor" del GPS no suma, y lo que se avanza despacio no se pierde: se suma en línea recta cuando el tramo completa el umbral. (Con ×1, el simulador mostró que andando con un GPS que tiembla 8–12 m se sumaba +18 % a +55 % por el zigzag; con ×3 el error queda en ±2 %, en recta y con esquinas.)
- Si el GPS informa que va a menos de 5 km/h, no se suma aunque la posición se haya corrido (la velocidad del GPS es más confiable que la posición estando quieto). El ancla queda quieta. Este freno vale **solo con señal continua**: si hubo un hueco de más de 3 s, una posición lejana con velocidad 0 quiere decir que el auto se movió durante el corte (por ejemplo, entró a un garaje y estacionó), y se suma.
- Si el GPS no informa velocidad: el tramo tiene que superar la suma de las precisiones del ancla y del punto nuevo, y la velocidad se calcula con distancia y tiempo. Si no hubo movimiento en 3 s, cuenta como parado.
- Se descartan saltos imposibles, de más de 150 km/h. Si llegan 3 saltos seguidos y coherentes entre sí, el equivocado era el ancla (pasa con la primera lectura al prender el GPS): se mide desde ahí, sin sumar.
- "Parado" para la espera automática: menos de 5 km/h. La espera arranca a los N segundos parado; esos N segundos no se cobran.
- Espera manual que se corta sola: se corta cuando se suma un tramo yendo a 5 km/h o más. Los primeros 10 s después de tocar ESPERA no la cortan (el auto puede estar terminando de frenar), y una posición corrida con el GPS diciendo "parado" (por ejemplo, al volver la señal) tampoco.
- "Sin señal": 10 s sin lecturas buenas. La espera mantiene el estado que tenía: si estaba contando, sigue; si no, no arranca, y cuando vuelve la señal la cuenta de "parado" empieza de nuevo. Al volver se suma la distancia en línea recta desde el ancla, sin inventar recorrido.
- Los valores son los iniciales; se ajustan con la prueba real (están todos juntos en `ParametrosGps`).

## Tecnología y estructura

Es un proyecto nativo de Android Studio en Kotlin, sin servidor ni claves pagas.

| Parte | Herramienta | Nota |
| --- | --- | --- |
| Lenguaje e interfaz | Kotlin + Jetpack Compose (Material 3) | minSdk 24 (Android 7), compileSdk 37, targetSdk 36 |
| Mapa | osmdroid (OpenStreetMap) | Gratis, sin clave |
| Buscar direcciones | Photon (sugerencias mientras se escribe) + "Mis lugares" | Gratis, tolera errores de tipeo, limitado a Gualeguaychú; consultas espaciadas y con caché. Nominatim solo para la dirección de un punto tocado en el mapa (1 consulta por segundo) |
| Ruta por calles | OSRM (servidor público) | Gratis, respeta las manos |
| GPS | LocationManager + servicio en primer plano de tipo `location` | No depende de Google Play Services |
| Permisos | Ubicación precisa, notificaciones (Android 13+), `FOREGROUND_SERVICE_LOCATION` (Android 14+), vibración, excepción de batería | Se piden la primera vez que se abre |
| Tarifa y viaje en curso | DataStore | Guardado en el teléfono; el viaje en curso cada 5 s |
| Historial | SQLite directo (`SQLiteOpenHelper`) | Guardado en el teléfono, con la tarifa de cada viaje. Sin Room: es una sola tabla y así no hace falta el procesador de anotaciones (KSP), que con AGP 9 / Kotlin 2.4 complica la compilación |
| Respaldo | Copia de seguridad automática de Android + exportar CSV | Sin servidor propio. Todo menos el viaje en curso. Si un archivo guardado se daña, se empieza de cero en lugar de cerrar la app |
| Firma | Keystore propio en `C:\Users\Gonzalo\keystores\remis.jks`; contraseña en `Remis/keystore.properties` (fuera de Git) | Guardar copia de los dos archivos fuera de la PC (ver Riesgos) |
| Tests | JUnit | Corren en la PC con `./gradlew test` |

La idea central es que el cálculo del taxímetro sea una clase de Kotlin puro (`Taximetro`) que recibe puntos (posición, precisión, velocidad, hora) y no sabe de dónde vienen. La alimentan dos fuentes intercambiables: el GPS real y el simulador (desde un botón de la app o por una orden desde la PC). Así se prueba igual que en el auto.

```
Remis/
  app/src/main/java/com/remis/taximetro/
    MainActivity.kt          arranque de la pantalla
    RemisApp.kt              objetos compartidos (repositorios)
    calculo/Tarifa.kt        datos de la tarifa + cálculo del total
    calculo/LimitesTarifa.kt rangos válidos de cada campo
    calculo/Punto.kt         lectura de ubicación + distancia entre dos puntos
    calculo/Taximetro.kt     filtro GPS, cuadras y espera (puro, testeable)
    gps/ControlViaje.kt      viaje actual: iniciar, espera, terminar, reanudar, guardar cada 5 s
    gps/TaximetroService.kt  servicio en primer plano + notificación
    gps/Notificacion.kt      notificación fija con el total
    gps/FuenteUbicacion.kt   GPS real / simulado
    datos/ViajeRepo.kt       viaje en curso guardado (para "Continuar viaje")
    datos/TarifaRepo.kt      guardar configuración
    calculo/Historial.kt     viaje guardado, totales del día y del mes, exportar a CSV (puro, testeable)
    datos/HistorialRepo.kt   SQLite: viajes guardados (con la tarifa usada)
    datos/LugaresRepo.kt     "Mis lugares" (puntos guardados con nombre)
    datos/ArchivoDanado.kt   si un archivo guardado se daña, se empieza de cero
    datos/AjustesRepo.kt     preferencias que no son la tarifa (el tema)
    red/Actualizacion.kt     versión publicada en GitHub y comparación de versiones
    red/ControlActualizacion.kt  buscar, bajar e instalar la versión nueva
    ui/ActualizacionUi.kt    popup de versión nueva y sección Actualizaciones de Configuración
    red/Geo.kt               Nominatim y OSRM (análisis de respuestas testeable, límite 1/s, caché)
    red/ControlPresupuesto.kt estado de la pestaña Presupuesto (sobrevive al cambio de pestaña)
    ui/AppRemis.kt           pestañas y pedido de permisos
    ui/Sistema.kt            permisos, batería y ajustes del teléfono
    ui/Componentes.kt        tarjetas, campos y opciones reutilizables
    ui/Formato.kt            "$ 2.600", "8:20"
    ui/tema/Tema.kt          colores (claro y oscuro, acento verde) y letra grande
    ui/TaximetroScreen.kt
    ui/BotonMantener.kt      botón de 0,7 s con progreso y vibración
    ui/PresupuestoScreen.kt
    ui/HistorialScreen.kt    lista por día, totales, detalle, borrar y compartir el CSV
    ui/ConfigScreen.kt
    ui/MapaOsm.kt
  app/src/debug/             solo versión de prueba:
    java/.../prueba/         Prueba (enganches y órdenes por adb), Simulacion, FuenteSimulada, RegistroGps
    assets/rutas/centro.json ruta por defecto del simulador
  app/src/release/           Prueba vacío: la versión del auto no trae herramientas de prueba
  app/src/test/              tests del cálculo y del filtro GPS
  app/src/testDebug/         tests del simulador contra el taxímetro
  tools/rutas/               recorridos de prueba (JSON)
  tools/simular_viaje.py     manda un recorrido al celular y arranca la simulación
```

### Entorno de desarrollo (ya instalado en la PC)

- Android Studio (build 262) con su Java incluido, y JDK 17 en `~\.jdks`.
- Android SDK en `%LOCALAPPDATA%\Android\Sdk`: plataformas 34 y 37, build-tools 34, 36 y 37.
- Versiones del proyecto (las de la plantilla de Android Studio, ya en caché): Gradle 9.9.1, AGP 9.5.1, Kotlin 2.4.21, Compose BOM 2026.09.00.
- Compilar desde la terminal: `JAVA_HOME` apuntando al Java de Android Studio (`...\Android Studio\jbr`) y `./gradlew test assembleDebug` dentro de `Remis/`.
- adb en `platform-tools` del SDK (no está en el PATH; se usa con la ruta completa).
- Python 3.13 para `simular_viaje.py`.
- Sin emulador: no hace falta, se prueba en tu Samsung.

## Pruebas

Hay tres niveles, del más rápido al más real. Cada problema que aparezca en el auto se convierte en un test nuevo del nivel 1.

### 1. Tests automáticos (`./gradlew test`)

Corren en la PC en segundos, sin celular, pasándole a `Taximetro` recorridos inventados.

| Caso | Resultado esperado |
| --- | --- |
| 350 m en línea recta | 3 cuadras |
| 10 min parado con GPS temblando ±15 m (con y sin velocidad del GPS) | 0 cuadras |
| Andando a 4 km/h y después acelerando | No se pierden los metros lentos |
| Primera lectura corrida 400 m | Se reubica sin sumar |
| Parado 15 s, se corta la señal y vuelve | La cuenta de parado empieza de nuevo |
| Parado N s en modo automático | La espera arranca a los N s y se corta al moverse |
| Espera manual y el auto vuelve a andar | Se corta sola (o no, si la opción está apagada) |
| ESPERA apretado terminando de frenar | No se corta por esos últimos metros |
| Espera de 8:20 con 5 gratis y bloque de 1 min | 4 bloques |
| Espera en bloques de 5 min | Un bloque empezado se cobra entero |
| Salto de 500 m en 1 s | Se descarta |
| Señal perdida 40 s y vuelve 300 m más adelante | Suma los 300 m, sin inventar |
| Señal perdida estando en espera automática | La espera sigue contando |
| Señal perdida en movimiento | La espera no arranca |
| Señal perdida y vuelve con el auto ya parado | Suma lo andado durante el corte |
| Lecturas sin velocidad | La velocidad se calcula con distancia y tiempo |
| Lecturas con precisión de 50 m | Se ignoran |
| Redondeo a 100 pesos | 2640 da 2600; 2650 da 2700 |
| Viaje guardado a mitad y recuperado | Sigue con los mismos metros, espera y total |
| Cambio de tarifa después de un viaje | El total guardado no cambia |
| Totales con viajes de ayer a las 23:59, del mes pasado y del año pasado | Hoy y el mes cuentan solo los suyos (hora argentina) |
| Exportar dos viajes a CSV | Separador ";", acentos, del más viejo al más nuevo |
| Respuestas de Nominatim y OSRM (búsqueda, dirección de un punto, ruta, sin ruta) | Nombres cortos ("San Martín 650"), descarta lo que queda fuera de Gualeguaychú, ruta en metros |
| Varias búsquedas seguidas | Consultas espaciadas; las repetidas salen de la caché |
| "Molinari 1865" sin el número en el mapa | Propone la calle Molinari (y Juan B. Molinari) para tocar la cuadra; descarta direcciones de otras calles |
| Mis lugares guardados y leídos | Iguales; datos rotos no rompen la app |
| INICIAR soltado antes de 0,3 s | No arranca el viaje (probado con 120 y 260 ms; 600 ms sí arranca) |
| Salir sin guardar, confirmado | Vuelve a INICIAR, se apaga el servicio, el viaje no va al historial y no aparece como "sin terminar" al volver a abrir la app |
| Botón Terminar soltado a 0,4 s | El viaje sigue (es un gesto: se prueba en el celular, con `adb shell input swipe` de 400 ms), también con las animaciones del teléfono apagadas (`settings put global animator_duration_scale 0`) |
| El sistema cierra la app en pleno viaje | El servicio vuelve solo y el viaje sigue (se prueba en el celular matando el proceso con `run-as … kill -9`) |
| Viaje en curso guardado en el teléfono y leído de nuevo | Igual, sin restos del anterior |

### 2. Simulación en tu Samsung (versión de prueba)

- Desde la PC, por depuración inalámbrica (o cable): se instala la app, se leen los logs, se sacan capturas de pantalla y se bajan archivos.
- Sin botón en la app (se sacó el 3/12): la simulación se arranca desde la PC con `tools/simular_viaje.py`; sin `--ruta` recorre la ruta por defecto, sin moverse de casa.
- `tools/simular_viaje.py`: le manda un recorrido al celular dentro de la orden (`adb shell am start ... --es ruta64 <JSON en base64>`) y lo arranca, sin tocar el celular. No se copia un archivo con `adb push`: la app no puede leer archivos que adb deja en su carpeta.
  - Parámetros: archivo de ruta, velocidad (km/h), paradas y cortes de señal (`METROS:SEGUNDOS`), ruido y precisión del GPS, y `--terminar` para que el viaje termine solo al llegar.
  - También: `--terminar-ahora` y `--bajar-registros CARPETA` (trae los CSV del registro GPS).
  - Ruta por defecto: una ruta **inventada** por el centro de Gualeguaychú (2,6 km en 5 tramos, parada de 6 min a mitad). No se usó Molinari 1865 → Romero 914 para no mandar esas direcciones a un servicio externo; se puede armar después como archivo en `tools/rutas/`.
  - `tools/rutas/recta-600.json`: 600 m derecho, para pruebas rápidas.
- La simulación entra por la misma `FuenteUbicacion` que el GPS real, con la hora real del teléfono, así que prueba exactamente el mismo cálculo. En pantalla dice "SIMULACIÓN «nombre»".
- El simulador también corre en la PC contra el taxímetro (tests de `src/testDebug`): rutas rectas y con esquinas, con ruido, paradas y cortes.

### 3. En el auto

- **Registro GPS**: guarda cada lectura (hora, posición, precisión, velocidad, si sumó o no) y se exporta como archivo después de una vuelta real.
- Prueba real con tu Samsung: un recorrido conocido, comparando las cuadras de la app con las contadas a mano o en un mapa. Incluir una vuelta con la pantalla apagada.
- Antes de entregar, una vuelta corta con el **Motorola**: es el único celular que no se prueba en el día a día y su ahorro de batería funciona distinto que el de Samsung.
- Las herramientas de prueba (simulador, órdenes por adb, registro GPS) solo existen en la versión de prueba; la que usan tus viejos no las trae.

### Conexión inalámbrica con tu Samsung

1. Activar Opciones de desarrollador: Ajustes > Acerca del teléfono > Información de software > tocar 7 veces **Número de compilación**.
2. Ajustes > Opciones de desarrollador > **Depuración inalámbrica**: activarla, con el celular y la PC en el mismo Wi-Fi.
3. **Vincular dispositivo con código de vinculación**: pasar la IP:puerto y el código de 6 dígitos de esa ventana. Se hace una sola vez.
4. Para conectar: la IP:puerto que aparece en la pantalla principal de Depuración inalámbrica. Es distinto del puerto de vinculación y cambia cada vez que se reactiva.

## Orden de trabajo e instalación

Primero va lo que se usa en el auto: taxímetro y tarifa. El mapa queda para el final.

1. ✅ Proyecto base, keystore propio, pestañas, permisos y Configuración con el cálculo de la tarifa, con sus tests (26 tests). En la barra de abajo la pestaña se llama **Ajustes** para que entre el nombre.
2. ✅ Clase `Taximetro` con el filtro GPS, la espera, la velocidad calculada y el manejo sin señal, con sus tests (21 tests; se verificó que romper cualquiera de las reglas del filtro hace fallar al menos uno). También guarda y recupera el viaje en curso (`Instantanea`) y permite terminar y reanudar.
3. ✅ Pantalla Taxímetro, servicio en primer plano, botón de 1,5 s, **Reanudar** y **Continuar viaje**. Probado en tu Samsung: GPS y servicio de ubicación andando, espera manual, TERMINAR soltado a 1,2 s no cierra y a 1,8 s sí, la app cerrada a la fuerza ofrece continuar, Reanudar y Nuevo viaje. Detalles:
   - La pantalla no se apaga sola mientras hay un viaje en curso (en cualquier pestaña).
   - Al continuar un viaje cortado, si la espera estaba activa, el tiempo con la app cerrada cuenta como espera.
   - Las lecturas se marcan con la hora del teléfono al recibirlas, así toda la cuenta usa un solo reloj.
   - Falta probar con la pantalla apagada y en movimiento: queda para el simulador (paso 4) y la prueba en el auto (paso 7).
4. ✅ Simulador interno, órdenes por adb, registro GPS y `simular_viaje.py`. Probado en tu Samsung: 600 m con parada de 45 s y corte de 15 s, mandado desde la PC, midió 610 m (6 cuadras) y terminó solo; el registro GPS se bajó a la PC. El simulador encontró y se corrigieron dos problemas del filtro: el zigzag del temblor andando (umbral ×3 la precisión) y los metros perdidos cuando la señal vuelve con el auto ya parado. La versión release no trae nada de esto (verificado en la APK).
5. ✅ Historial, con la tarifa de cada viaje y exportar CSV. Probado en tu Samsung: el viaje aparece al terminar, sale si se reanuda y vuelve al terminar de nuevo; detalle, borrar con confirmación y compartir el CSV (menú del teléfono: WhatsApp, Drive, Gmail…). Detalles:
   - El viaje se guarda en el historial al **terminar**; si se reanuda, se saca hasta que se vuelva a terminar.
   - Un viaje que quedó cortado ahora tiene tres opciones: **Continuar viaje**, **Terminar y guardar** (se cierra donde se guardó por última vez y va al historial) o **Descartar**.
   - Lista agrupada por día ("Hoy", "Ayer", "Sábado 28/11"), totales de hoy y del mes, tocar un viaje muestra la cuenta completa y la tarifa con que se cobró.
   - CSV con ";" y acentos para que lo abra bien Excel en español; en la versión de prueba marca los viajes simulados.
6. ✅ Presupuesto con mapa, búsqueda y ruta. Probado en tu Samsung con direcciones genéricas: buscar "Urquiza 1000", tocar el mapa (encontró "Rosario del Tala 485"), ruta por calles respetando las manos (ida 1.982 m / 19 cuadras / $2.900; con **Invertir A ⇄ B** la vuelta da 1.797 m / 17 cuadras / $2.700). Detalles:
   - El precio queda en una **franja fija abajo** (no hace falta bajar más allá del mapa); tocándola baja al detalle y al campo de minutos de espera.
   - Tocar el mapa marca A o B (después de poner A, pasa solo a B) y busca la dirección más cercana.
   - Nominatim: una consulta por segundo como máximo, caché, User-Agent `RemisTaximetro/<versión> (app familiar; Android)`, búsqueda limitada a la zona de Gualeguaychú. OSRM: servidor público. Mosaicos del mapa en la caché de la app.
   - Sin internet: avisa que el presupuesto necesita conexión y que el taxímetro funciona igual.
   - **Cambio después de probarlo** ("Molinari 1865" no aparecía): en Gualeguaychú casi ninguna casa tiene el número cargado, ni en OpenStreetMap ni en el callejero oficial (API Georef de datos.gob.ar: calles con numeración en 0). Por eso:
     - Un solo campo por dirección con **sugerencias mientras se escribe** (Photon, tolera errores: "Molinary" encuentra Molinari). Sin botones "Buscar".
     - Si se escribe calle y número y el número no está en el mapa, propone la calle ("No está el 1865 en el mapa: elegila y tocá la cuadra"); al elegirla el mapa se acerca a esa calle y el punto queda con el nombre escrito.
     - **Mis lugares**: cualquier punto se guarda con un nombre ("Casa", "Molinari 1865") y aparece primero al escribir. Se borran desde la lista al final de la pantalla.
     - Probado en tu Samsung con "Molinari 500" (no con tu número, para no mandarlo a un servicio externo).
7. Prueba real en el auto con tu Samsung, ajuste del filtro, vuelta corta con el Motorola y después instalación en los celulares de tus viejos. Las pruebas en la calle quedaron de lado por ahora (3/12).

Repaso del código (3/12/2026), arreglado y probado en tu Samsung:
- **TERMINAR** con las animaciones del teléfono apagadas se cerraba apretando 300 ms. Ahora cuenta 1,5 s de reloj: probado con animaciones apagadas y normales (300 ms y 1,2 s no cierran; 1,8 s sí).
- **La app cerrada por el sistema**: antes el taxímetro quedaba frenado hasta abrir la app. Ahora el servicio vuelve solo: con la app en segundo plano y el proceso matado, volvió en ~1 s, con permiso de ubicación y el GPS midiendo, y al abrir la app el viaje seguía en curso.
- **Historial**: la actualización de la tabla está armada por pasos; si un cambio futuro se olvida su paso, falla en la versión de prueba en lugar de dejar de guardar viajes sin avisar.
- **Archivos dañados** (tarifa, viaje en curso, Mis lugares): se empieza de cero en lugar de cerrar la app.
- **Copia de seguridad** sin el viaje en curso.
- Después, a pedido tuyo: TERMINAR pasó de 1,5 s a **0,7 s** (probado: 400 ms no cierra, 1 s sí, con animaciones normales y apagadas) y se sacó el resumen de la tarifa de la pantalla de inicio del taxímetro.
- Interfaz nueva (3/12): toda blanca, con acento verde, INICIAR redondo en el medio y TERMINAR rojo. Se sacó el modo oscuro.
- Pantalla del viaje (3/12): sin el cartel "ESPERA CONTANDO" (ahora se pone verde la tarjeta), sin la línea de precisión del GPS ni la ayuda de TERMINAR, ESPERA y TERMINAR en fila, y **Salir sin guardar**.
- Configuración (3/12): se sacó el ejemplo "10 cuadras + 8 min de espera".
- Tema oscuro (3/12), elegible en Configuración (por defecto, igual que el celular). INICIAR se mantiene apretado 0,3 s y se llena de verde; TERMINAR pasó de rojo a negro (gris en el oscuro).
- Versión 1.0 publicada en GitHub Releases (3/12). 1.1: valores por defecto de la tarifa nuevos. Los tests usan una tarifa fija (`TARIFA_DE_PRUEBA`) para no depender de esos valores. 1.2: el aviso de versión nueva pasa a ser un popup al abrir la app, y Configuración tiene Buscar actualización. 1.3 (10/12): la espera manual se corta sola al seguir el viaje (opción activada por defecto), el total rueda cuando sube y la cuadra por defecto pasa a 96 m.

### Instalación en los celulares de tus viejos

- Se publica en **GitHub Releases** (no va a Play Store). Enlace fijo que siempre da la última versión: https://github.com/Gonzze-dev/tarifario/releases/latest/download/Remis.apk
- **Publicar una versión nueva**: subir `versionCode` y `versionName` en `Remis/app/build.gradle.kts`, escribir las novedades en `Remis/novedades/<versión>.md`, commitear y subir la etiqueta (`git tag v1.1 && git push origin v1.1`). GitHub Actions (`.github/workflows/publicar.yml`) corre los tests, arma el APK firmado, revisa que la firma sea la de `remis.jks` y crea la versión con `Remis.apk` adjunto. La llave y sus contraseñas están en los secretos del repositorio (`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`); GitHub no deja volver a leerlos, así que la copia de `remis.jks` fuera de la PC sigue haciendo falta.
- Para armarla a mano en la PC: `./gradlew assembleRelease` dentro de `Remis/` (firma con `keystore.properties`).
- **Primera instalación**: abrir el enlace desde el celular, abrir el APK y, si Android lo pide, activar "Permitir desde esta fuente".
- **Actualizaciones**: la app busca en GitHub si hay una versión nueva al abrirse (como mucho cada 6 horas; sin internet no pasa nada). Si hay, sale un **popup** "Hay una versión nueva" con **Actualizar** y **Más tarde** (nunca durante un viaje; si se eligió Más tarde, vuelve a preguntar la próxima vez que se abre la app). Actualizar la baja (el avance se ve en el popup), la primera vez lleva a dar el permiso "Permitir desde esta fuente" a Remis y sigue sola al volver, y abre el instalador de Android, que pregunta antes de instalar. Si se arranca un viaje mientras baja, no abre el instalador hasta terminarlo. En **Configuración > Actualizaciones** está la versión instalada y **Buscar actualización**, que busca en el momento y, si hay una nueva, actualiza de una. La versión de prueba no se actualiza así.
- Primera vez que se abre: permitir **ubicación precisa** (no la aproximada) y **notificaciones**.
- **Samsung**: Ajustes > Batería > Límites de uso en segundo plano, y poner Remis en "Apps que nunca se suspenden". La app tiene un botón que lleva ahí.
- **Motorola**: Ajustes > Batería > Uso de la app > Sin restricciones (en algunos modelos: Ajustes > Apps > Remis > Batería > Sin restricciones).
- Verificar que la copia de seguridad de Google esté activa (Samsung: Ajustes > Cuentas y copia de seguridad; Motorola: Ajustes > Sistema > Copia de seguridad).
- Actualizar también se puede a mano: instalar la APK nueva encima (misma firma). La tarifa y el historial se mantienen.

### Riesgos

| Riesgo | Qué se hace |
| --- | --- |
| El GPS suma de más o de menos en calles con árboles o edificios | Ajustar el filtro con los registros de la prueba real |
| El teléfono corta la app con la pantalla apagada | Excepción de batería, servicio en primer plano que vuelve a arrancar solo, aviso si se perdió señal y **Continuar viaje** al volver a abrir |
| El Motorola se comporta distinto que el Samsung de pruebas | Vuelta corta de prueba con el Motorola antes de entregar |
| Se pierde el keystore (`remis.jks`) | No se podría actualizar sin desinstalar (y se perdería el historial). Guardar copia del archivo y sus contraseñas fuera de la PC |
| Una dirección no tiene número cargado en OpenStreetMap (pasa con casi todas en Gualeguaychú) | La sugerencia propone la calle y se toca la cuadra en el mapa; las direcciones frecuentes se guardan en "Mis lugares" |
| Los servidores públicos de Nominatim u OSRM no responden | Solo afecta a Presupuesto; el taxímetro sigue funcionando |
| Se borra la app y se pierde el historial | Copia de seguridad de Google y exportar a CSV |

## Pendientes (paso 7 y después)

Estado al 3/12/2026: pasos 1 a 6 hechos y probados en tu Samsung, más los arreglos del repaso. Las pruebas en la calle (1 a 3) quedaron de lado por ahora. Presupuesto está oculto y el pase a Google Maps, descartado.

1. **Vuelta real en el auto con tu Samsung** (la hacés vos, con "Remis (prueba)" y **INICIAR**):
   - Recorrido conocido; anotar dónde empezó y terminó y las cuadras contadas a mano.
   - Una parte con la **pantalla apagada** (también queda pendiente desde el paso 3) y una **parada larga** para la espera.
   - Si se puede, pasar por un lugar con mala señal (árboles, garaje).
   - El registro GPS queda guardado en el celular (`Android/data/com.remis.taximetro.debug/files/registros/`, un CSV por viaje) aunque se cierre la app o se reinicie el celular; solo se pierde si se desinstala "Remis (prueba)" o se le borran los datos.
2. **Revisar la vuelta**: prender la depuración inalámbrica, bajar los registros (`python tools/simular_viaje.py --bajar-registros <carpeta>`), comparar metros medidos contra los reales y ajustar `ParametrosGps` si hace falta (`factorPrecision` = 3, `segundosSenalContinua` = 3, `precisionMaximaM` = 30, etc.). Confirmar también la regla de la espera sin señal (ver Preguntas abiertas).
3. **Vuelta corta con el Motorola** de tu padrastro (su ahorro de batería funciona distinto).
4. **Copia de la firma fuera de la PC**: `C:\Users\Gonzalo\keystores\remis.jks` y `Remis/keystore.properties` (Drive o pendrive). Sin eso no se puede actualizar la app de tus viejos sin desinstalarla.
5. **Instalar en los celulares de tus viejos**: APK release firmada (`./gradlew assembleRelease`), permisos de ubicación precisa y notificaciones, batería sin restricciones (Samsung: "Apps que nunca se suspenden"; Motorola: "Sin restricciones"), copia de seguridad de Google activa, y **cargar la tarifa real** (hoy trae los valores de prueba: bandera $1.000, cuadra $100). Conviene guardar en "Mis lugares" de cada celular la casa y las direcciones frecuentes.

6. ~~Pasar el Presupuesto a Google Maps~~: **descartado (3/12)**, no se va a crear la cuenta de Google Cloud. Presupuesto queda oculto (ver la sección 2 de Pantallas).

Menores, cuando haya ganas:
- Si vuelve Presupuesto: decidir si se agrega un email de contacto al User-Agent de Nominatim (lo recomiendan; no se puso el tuyo sin preguntarte).
- Ruta Molinari 1865 → Romero 914 como archivo en `tools/rutas/`, si la querés para el simulador.
- Actualizar versiones que marca lint (AGP 9.5.3, Gradle 9.9.3, Compose BOM 2026.11.01).
- Versión de prueba: si se reanuda un viaje simulado, sigue con el GPS real y en el historial deja de figurar como "simulado" (solo cosmético).

## Preguntas abiertas

- Cómo se comporta la espera cuando se pierde la señal: confirmar con la prueba real.
