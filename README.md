# xBloodMoon 1.1.0 — Paper 26.3 / Java 25

Mejora del plugin xBloodMoon v1.0.1.

## Que trae de nuevo

| Funcion | Descripcion |
|---|---|
| **Sin dormir** | Durante la Blood Moon nadie puede dormir (ni saltarse la noche). Permiso `xbloodmoon.bypass.sleep` para excepciones. |
| **Hordas por oleadas** | Zombies y esqueletos con mas vida, dano y equipo cada oleada (`waves.yml`). |
| **Boss** | Aparece en la oleada que elijas. BossBar, invoca siervos, golpe de area y furia (`boss.yml`). |
| **Altar de sangre** | Hay que defenderlo unos minutos mientras llegan hordas extra (`altar.yml`). |
| **Tienda de Blood Essence** | Se edita dentro del juego arrastrando items (`/bm shop edit`). |

Ademas: se adapto todo a la API de 26.3 (el jar 1.0.1 usaba nombres de la API antigua, como
`GENERIC_MOVEMENT_SPEED` o `Particle.REDSTONE`, que ya no existen) y la Blood Essence lleva una
marca interna para que nadie pueda falsificarla con un yunque.

## Comandos

| Comando | Permiso | Que hace |
|---|---|---|
| `/bm help` | — | Ayuda |
| `/bm shop` | `xbloodmoon.shop` (todos) | Abre la tienda |
| `/bm shop edit` | admin | Editor de la tienda |
| `/bm start` / `/bm stop` | admin | Inicia / detiene la Blood Moon |
| `/bm wave` | admin | Lanza la siguiente oleada ya |
| `/bm boss spawn` / `kill` / `rewards` | admin | Invoca, elimina o edita recompensas del boss |
| `/bm altar spawn` / `remove` / `rewards` | admin | Crea, elimina o edita recompensas del altar |
| `/bm reload` | admin | Recarga todos los archivos |

## Tienda editable

1. `/bm shop edit` abre un inventario vacio (o con lo que ya tengas).
2. Arrastra items desde tu inventario a los espacios y muevelos donde quieras.
3. **Q** sobre un item de la tienda → cierra el menu y te pide el precio en el chat
   (escribe un numero o `cancelar`).
4. Al cerrar el menu se guarda en `shop.yml`.
5. Opciones extra por item (`limit`, `cooldown`, `permission`, `commands`) se escriben a mano en
   `shop.yml`. Si pones `commands`, se ejecutan EN VEZ de dar el item (`%player%` = comprador).

## Como compilarlo (no lo pude compilar en mi entorno)

El plugin necesita **Java 25** y descargar la API de Paper 26.3 desde `repo.papermc.io`.

### Opcion A — GitHub Actions (la mas facil, sin instalar nada)
1. Crea un repositorio en GitHub y sube todo el contenido de esta carpeta.
2. Pestana **Actions** → ejecuta *Build xBloodMoon* (o se ejecuta solo al subir).
3. Descarga el artefacto `xBloodMoon` → dentro esta `xBloodMoon-v1.1.0.jar`.

### Opcion B — Local
Instala JDK 25 y Gradle 9.1 o superior, y en esta carpeta ejecuta:

    gradle build

El jar queda en `build/libs/xBloodMoon-v1.1.0.jar`.

## Instalacion / actualizacion

1. Apaga el servidor, borra `xBloodMoon-v1_0_1.jar` y pon el jar nuevo en `plugins/`.
2. **Borra la carpeta `plugins/xBloodMoon/`** (o al menos `items.yml` y `lang.yml`): el formato
   de sonidos y encantamientos cambio y los archivos viejos daran avisos.
3. Inicia el servidor y ajusta los `.yml` nuevos.

## Pruebas rapidas

    /bm start        → empieza la Blood Moon
    (intenta dormir) → debe rechazarte
    /bm wave         → lanza una oleada al instante
    /bm boss spawn   → invoca al boss
    /bm altar spawn  → crea el altar
    /bm shop edit    → monta la tienda
