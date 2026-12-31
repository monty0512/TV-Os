# Navegador

Navegador para el TV, aparte de TV-Os, que bloquea anuncios y se maneja con el control. Pensado para Android 10 con poca memoria.

## Cómo está hecho
- **Motor:** el WebView de Android. Solo hay una página viva; las demás pestañas se guardan en disco (`NavegadorActivity`, `Pagina`).
- **Interfaz:** vistas de Android, sin Compose, para gastar menos memoria.
- **Bloqueo:** `Compilador` convierte las listas en un índice binario (`assets/bloqueo.bin`) y `Motor` lo consulta mapeado desde el disco. La app lo actualiza cada semana.
- **`assets/pagina.js`:** oculta huecos de anuncios, avisa de los videos y busca enlaces para el puntero. Con un WebView anterior a la versión 88 solo actúa en la página principal, no dentro de marcos.
- **Escribir:** `Teclado` es propio, así las sugerencias (`Sugerencias`) quedan a una flecha. Dictar abre el teclado del TV.
- **Celular:** `Telefono` sirve `assets/celular.html` en la red local, con una dirección secreta que dura hasta cerrar el navegador. Fuera de pantalla no escucha.
- **Video a pantalla completa:** se oculta el resto de la página, porque en TV con poca memoria el WebView se queda sin espacio para dibujar.
- **AV1:** en los TV con `OMX.MS.AV1.Decoder` no se ofrece, porque daña las primeras líneas de la imagen.
- **Logo:** se rehace con `marca/exportar.js`.

## Control
| Tecla | En una página |
|---|---|
| Flecha, un toque | Salta al enlace más cercano |
| Flecha, mantenida | Mueve el puntero; en el borde, desplaza |
| OK | Pulsa |
| Mantener OK | Abre la barra (también al subir hasta el tope) |
| Atrás | Página anterior; si no hay, Inicio |

Con un video a pantalla completa: OK pausa u omite el anuncio cuando YouTube lo permite, ◀ ▶ saltan 10 segundos y ▼ abre el menú (calidad, subtítulos, velocidad, siguiente, salir). Las opciones salen de la propia página (`opciones()` en `pagina.js`); la calidad y Siguiente, solo en YouTube.

En el control de Xiaomi, ≡ y SET los usa TV-Os, por eso la barra se abre con OK.

## Compilar
```
./gradlew :navegador:testDebugUnitTest :navegador:assembleRelease
```
Para rehacer el índice, con las tres listas en una carpeta:
```
LISTAS=<carpeta> ./gradlew :navegador:testDebugUnitTest --tests '*CrearIndice*'
```

## Límites
- YouTube viene sin bloqueo, porque corta el video cuando se bloquean sus anuncios. Se cambia en el escudo.
- No descarga ni sube archivos, y niega cámara, micrófono y ubicación.

## Licencias
Listas EasyList, EasyList Spanish y EasyPrivacy de The EasyList authors (https://easylist.to/), CC BY-SA 3.0. Iconos Tabler, MIT.
