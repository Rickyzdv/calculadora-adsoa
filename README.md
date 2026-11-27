# Distributed Calculator: ADSOA version

> 🇬🇧 **English summary.** Final iteration of my distributed calculator, built in **Java** for the Distributed Computing course at Universidad Panamericana (2026). It extends the [ADS mesh version](https://github.com/Rickyzdv/calculadora-ads) into an **Autonomous Decentralized Service Oriented Architecture (ADSOA)**, still with no central component.
>
> - **Folio protocol:** every operation is an event with a unique folio. Servers confirm with ACKs, the client confirms the event once a configurable **minimum number of ACKs** arrives, and every message carries a **fingerprint** of where it came from and which nodes it crossed.
> - **Dynamically loaded microservices ("genes"):** server cells start empty. Each operation is a separate `.jar` that a cell loads into memory at runtime with a `URLClassLoader`, after checking its **SHA-256** hash.
> - **Self-healing:** cells send heartbeats; when a service drops below its required level, the surviving cell with the lowest id **clones** itself, one clone at a time, so the system recovers without growing out of control.
> - **Service Manager (JavaFX):** draws the live topology and installs, removes or replaces genes in any cell. The system keeps working if it is closed.
> - **Control Panel:** an operator tool that starts, stops and shows the console of every process in one window, outside the Data Field.
>
> *The detailed documentation below is in Spanish.*

---

## Calculadora distribuida ADSOA (documentación)

Proyecto del tercer parcial de Cómputo Distribuido (UP, agosto-noviembre 2026). Es la calculadora ADS del segundo parcial con cuatro mecanismos nuevos: **foliado**, **carga dinámica de microservicios**, **autorrecuperación** y **Gestor de Servicios**. Sigue sin haber nodo maestro ni componente central.

Versiones anteriores:
- Primer parcial (cliente / middleware / servidor): https://github.com/Rickyzdv/calculadora-distribuida
- Segundo parcial (ADS: malla, broadcast y Códigos de Contenido): https://github.com/Rickyzdv/calculadora-ads

## Programas

| Programa | Clase principal | Qué hace |
|---|---|---|
| Nodo del Campo de Datos | `nodo.NodoMain` | Forma la malla, retransmite por broadcast, descarta lo ya visto, firma la huella y late |
| Célula servidor | `servidor.CelulaServidor` | Programa base **sin operaciones**: filtra por Código de Contenido y folio, carga genes desde disco, late y se clona si hace falta |
| Célula cliente (GUI) | `cliente.ClienteMain` | Calculadora en JavaFX: genera eventos con folio, junta ACK y muestra solo sus propias respuestas |
| Gestor de Servicios | `gestor.GestorMain` | Dibuja la topología y da de alta, baja o modifica genes en las células |
| Panel de Control | `panel.PanelMain` | Herramienta de operación: levanta, detiene y muestra las consolas de todos los procesos en una ventana. No participa en el Campo de Datos |
| Genes (microservicios) | `genes/*.jar` | La lógica de cada operación. Cada gen es un archivo aparte |

```
src/
  nodo/      NodoMain, ManejadorConexion
  servidor/  CelulaServidor (programa base), CargadorGenes (carga dinámica)
  cliente/   ClienteMain (red y foliado), Evento, VentanaGUI (JavaFX)
  gestor/    GestorMain (red y órdenes), VentanaGestor (JavaFX)
  panel/     PanelMain (Panel de Control: lanza y observa procesos, fuera del Campo de Datos)
  comun/     Protocolo, Topologia, Gen (interfaz de los genes), Sha, Config, Historial, RegistroProcesos
genes-src/   código fuente de cada gen: SUM-v1, SUM-v2, SUB-v1, MUL-v1, DIV-v1, POW-v1, MALO-v1
genes/       los genes ya empaquetados (.jar). Los genera compilar.ps1
adsoa.properties   valores configurables (mínimo de ACK, tiempos, límite de clones)
```

En términos de ADS, el programa base de la célula es el **ACP** (filtra contenido y se comunica con el Campo de Datos) y cada gen cargado es un **ASM** (la lógica de negocio).

## Requisitos

- JDK 25 (Temurin)
- JavaFX SDK 25 o más reciente (probado con 27.0.1) para Windows x64, descomprimido junto al proyecto (`C:\dev\javafx-sdk-27.0.1`). Los scripts lo buscan solos.

## Cómo correrlo

La forma recomendada es el **Panel de Control**: una sola ventana desde la que se levanta, se detiene y se observa todo.

```powershell
.\compilar.ps1           # programas base a out\ y genes a genes\*.jar
.\panel.ps1              # abre el Panel de Control
```

En el panel:

- **Iniciar sistema** levanta 4 nodos, 16 células, 4 GUIs y el gestor (el número de nodos se elige al lado). Con "Células vacías" el gestor no hace el despliegue inicial.
- A la izquierda están todos los procesos agrupados por nodo, con un punto verde si siguen vivos. Al hacer clic en "Nodo N" se ven juntas las consolas del nodo, sus células y sus clones; al hacer clic en un proceso, solo la suya.
- **+ Célula**, **+ GUI**, **+ Nodo** y **Abrir gestor** agregan procesos con el sistema en marcha. **Terminar** y **Reiniciar** actúan sobre el proceso seleccionado. **Detener todo** cierra todo.

El panel no forma parte del Campo de Datos: no se conecta a ningún nodo ni envía mensajes. Cada proceso escribe su consola en `logs/<id>.log` y se registra en `logs/<id>.proc` (PID, tipo, nodo y comando); el panel solo lee esos archivos y le pregunta al sistema operativo qué procesos siguen vivos. Los clones también se registran ahí, así que aparecen solos en su nodo. Cerrar el panel no detiene nada, y al volver a abrirlo encuentra todos los procesos que siguen corriendo.

También se puede correr con una consola de PowerShell por proceso, como en el segundo parcial:

```powershell
.\iniciar.ps1             # 4 nodos + 16 células + 4 GUIs + gestor; el gestor despliega los 4 servicios
.\iniciar.ps1 -Vacias     # igual, pero las células se quedan vacías: todo se instala a mano
.\iniciar.ps1 -Nodos 6    # cualquier otra cantidad de nodos
.\detener.ps1             # cierra todo
```

A mano:

```powershell
java -cp out nodo.NodoMain nodo1 5001                 # primer nodo
java -cp out nodo.NodoMain nodo2 5002 5001            # conoce a nodo1; al resto lo descubre
java -cp out servidor.CelulaServidor cel1-1 5001      # célula vacía
java --module-path C:\dev\javafx-sdk-27.0.1\lib --add-modules javafx.controls -cp out cliente.ClienteMain gui1 5001
java --module-path C:\dev\javafx-sdk-27.0.1\lib --add-modules javafx.controls -cp out gestor.GestorMain gestor1 5003
```

## Formato de los mensajes

```
CODIGO | ID_MENSAJE | ORIGEN | FOLIO | HUELLA | DATOS...
```

| Campo | Para qué sirve |
|---|---|
| CODIGO | Código de Contenido: qué es el mensaje |
| ID_MENSAJE | Identificador único del mensaje (`origen-sesión-contador`). Los nodos lo usan para no ciclar |
| ORIGEN | Quién lo generó |
| FOLIO | Identificador del **evento**. Es el ID_MENSAJE de la solicitud, y lo repiten todos los mensajes de esa operación |
| HUELLA | Empieza con la instancia que generó el mensaje (`gui1#3fa2`) y cada nodo que lo retransmite se agrega al final (`gui1#3fa2>nodo1>nodo3`) |

### Códigos de Contenido

| Código | Quién lo emite | Significado |
|---|---|---|
| `X_REQ` | GUI | Solicitud del servicio X (inicio del evento) |
| `X_ACK` | Célula con el gen X | "La recibí y puedo atenderla" |
| `X_CNF` | GUI | Se juntó el mínimo de ACK: el evento queda confirmado |
| `X_RES` | Célula con el gen X | Resultado (fin del evento) |
| `CEL_LATIDO` | Toda célula, cada segundo | "Sigo viva": tipo, genes activos, estado y niveles requeridos que conoce |
| `NOD_LATIDO` | Todo nodo, cada segundo | "Sigo vivo": dirección, vecinos y número de células |
| `GEN_ALTA` / `GEN_BAJA` / `GEN_MOD` | Gestor | Instalar, retirar o sustituir un gen en la célula indicada |
| `GEN_RES` | Célula | Resultado de la orden del gestor |
| `SRV_NIVEL` | Gestor | Nivel requerido de un servicio |
| `CEL_CTRL` | Gestor | Pruebas de falla: silenciar, reanudar o terminar una célula |

X es el código del gen: `SUM`, `SUB`, `MUL`, `DIV`, `POW` o cualquiera que se agregue después.

## 1. Protocolo de foliado

Un **evento** es una operación completa, identificada por su folio:

```
SUM_REQ|gui1-3fa2-1|gui1|gui1-3fa2-1|gui1#3fa2|5.0|3.0          INICIADO
SUM_ACK|cel2-1-91bc-4|cel2-1|gui1-3fa2-1|cel2-1#91bc            una por cada célula con el gen SUM
SUM_CNF|gui1-3fa2-2|gui1|gui1-3fa2-1|gui1#3fa2|2                CONFIRMADO (se alcanzó el mínimo)
SUM_RES|cel2-1-91bc-5|cel2-1|gui1-3fa2-1|cel2-1#91bc|8.0|v1     FINALIZADO
```

1. **Inicio.** La GUI genera el folio y difunde `X_REQ`. Con su copia de la topología sabe cuántas células tienen ese gen, es decir, cuántos ACK espera.
2. **Confirmación.** Cada célula que tiene activo el gen X guarda la solicitud como pendiente y contesta `X_ACK` con el mismo folio. En cuanto la GUI junta el **Mín. # de ACK** difunde `X_CNF`. No espera a todas.
3. **Procesamiento.** Solo las células que tenían ese folio pendiente ejecutan su gen al ver el `X_CNF`.
4. **Finalización.** La primera `X_RES` con ese folio es el resultado. Las respuestas de las otras réplicas se comparan con la primera ("3 coinciden, 0 difieren").

**Tolerancia a fallas.** La GUI espera los ACK durante 600 ms. Si para entonces no llegó el mínimo, el evento queda **RECHAZADO** y ninguna célula lo procesa (lo descartan a los 10 s). Si llegó el mínimo pero faltaron células, el evento continúa y la GUI reporta las **ausentes** por nombre.

**Qué atiende y qué ignora cada quien.** Una célula servidor ignora toda solicitud de un servicio cuyo gen no tiene, y toda confirmación de un folio que no tenía pendiente. Una GUI ignora todo mensaje cuyo folio no generó ella; solo lleva la cuenta ("mensajes ajenos ignorados").

**Cambio respecto al segundo parcial.** Antes un solo servidor respondía (el que ganaba una espera al azar) y los demás se callaban. Ahora todas las réplicas confirman y responden, y la GUI correlaciona todo por folio. Las respuestas repetidas dejaron de ser un problema: son redundancia que permite verificar el resultado.

## 2. Carga dinámica de microservicios

El programa base de la célula no contiene ninguna operación. Cada gen es un `.jar` en `genes/` con una clase que implementa `comun.Gen`:

```java
public interface Gen {
    String codigo();                       // SUM, SUB, MUL...
    String version();                      // v1, v2...
    double ejecutar(double a, double b);
}
```

| Paso | Qué hace la célula (`CargadorGenes`) |
|---|---|
| Localizar | Busca el archivo en `genes/` |
| Validar | Compara su hash SHA-256 con el que ordenó el gestor, lee `Gen-Clase` del manifiesto y revisa que la clase implemente `Gen` |
| Cargar | Un `URLClassLoader` lee el jar del disco y mete la clase a memoria |
| Activar | La anota en su tabla de genes activos; desde ese momento atiende `X_REQ` |
| Descargar | Cierra el `URLClassLoader` y quita el gen de la tabla |

Genes incluidos: los cuatro básicos en v1, `SUM-v2` (suma con decimales exactos: 0.1 + 0.2 = 0.3 en vez de 0.30000000000000004), `POW-v1` (una operación que no existía, para demostrar funcionalidad nueva sin tocar el programa base) y `MALO-v1` (no implementa `Gen`: sirve para ver que la validación lo rechaza).

## 3. Autorrecuperación

**Detección.** Cada célula late cada segundo. Quien pasa 4 s sin latir se da por caído. Cada proceso lleva su propia copia de la topología (`comun.Topologia`), armada solo con los latidos que ve pasar.

**Nivel requerido.** Cada servicio tiene un nivel requerido: cuántas células deben tenerlo activo. Lo fija el gestor (`SRV_NIVEL`) y después viaja dentro de los latidos, así que las células nuevas lo aprenden solas y sobrevive aunque el gestor se cierre. Si hay dos valores distintos gana el más reciente.

**Clonación.** Una célula clona lanzando un proceso nuevo con el mismo programa base y heredándole su gen (archivo y hash). El clon nace en el nodo vivo que menos células de ese servicio tenga.

**Reglas contra el "cáncer":**

1. Solo clona la célula viva con el **id menor** de ese servicio. Todas ven la misma lista, así que todas saben a quién le toca sin ponerse de acuerdo. Si esa célula muere, le toca a la siguiente.
2. El déficit debe verse en dos revisiones seguidas.
3. Un clon a la vez: no se lanza otro hasta ver latir al anterior.
4. Una célula recién nacida observa 6 s antes de decidir.
5. Cada célula puede generar como máximo 5 clones en toda su vida.
6. En cuanto las células vivas igualan el nivel requerido, nadie clona.

Si se cae un nodo, sus células terminan solas (sin Campo de Datos no pueden cooperar) y las de los otros nodos reponen cada servicio.

## 4. Gestor de Servicios

Es una célula más: se conecta a cualquier nodo y habla por broadcast. Arma la topología con los mismos latidos que todos, y la dibuja: nodos, enlaces de la malla, células de cada nodo y genes activos de cada célula. Con una célula seleccionada permite **Alta**, **Baja** y **Modificar**, además de fijar el nivel requerido de un servicio. El botón de despliegue estándar usa la topología para dejar una célula de cada servicio básico en cada nodo.

Las órdenes llevan el nombre de la célula destino y su propio folio; la célula contesta `GEN_RES` con ese folio. Si el gestor se cierra, el sistema sigue igual: las operaciones, los latidos y la autorrecuperación no pasan por él.

## Descentralización

- No hay nodo maestro, registro de servicios ni coordinador. Topología, niveles requeridos, folios y huellas viajan dentro de los mensajes.
- Probado: sin gestor, con dos células de suma terminadas a la fuerza y después un nodo completo apagado, el sistema volvió solo a 4 células por servicio y se quedó en 16 células en total.

## Pruebas

Los ocho escenarios que pide el proyecto se ejecutaron en Windows desde el Panel de Control, con 4 nodos, 16 células, 4 GUIs y el gestor, y funcionaron como se esperaba: operación normal con foliado, solicitudes simultáneas, mínimo de ACK con una célula silenciada, carga de un servicio nuevo (POW) y rechazo de un gen inválido, baja y modificación (SUM v1 a v2), falla con clonación automática y sin crecimiento de más, y un quinto nodo agregado en caliente con el gestor cerrado y reabierto.

## Limitaciones conocidas

- La recuperación es **por servicio**: si se cae una célula con varios genes, nace un clon por cada servicio que quedó por debajo de su nivel, no una copia idéntica de la célula.
- Una célula que pierde a su nodo termina en lugar de reconectarse a otro, para no convivir con el clon que ya la sustituyó. Un nodo que vuelve regresa sin células; los servicios no se reacomodan de vuelta.
- Un evento rechazado por no juntar el mínimo de ACK no se reintenta: hay que volver a mandar la operación.

- Si mueren **todas** las células de un servicio al mismo tiempo, nadie puede clonarlo (solo clona quien tiene el gen). Hay que volver a darlo de alta desde el gestor.
- Si el mínimo de ACK es mayor que las células que tienen el gen, el evento se rechaza. Es lo esperado: no hay la redundancia que se pidió.
- Los clones se crean en la máquina de la célula que clona, aunque se conecten a un nodo de otra máquina.
- Los genes deben existir en la carpeta `genes/` de la máquina donde corre la célula; el gestor no los transfiere, solo valida su hash.
- Mientras conviven dos versiones de un gen, las réplicas pueden responder distinto. La GUI muestra la primera respuesta y avisa de la diferencia.

## Persistencia

- `datos/resultados_<celula>.csv`: lo que atendió cada célula, con el gen y la versión que usó
- `datos/historial_<gui>.csv`: eventos enviados, recibidos y rechazados por cada GUI
