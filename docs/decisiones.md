# TV-Os · Decisiones aprobadas

Diseño de muestra aprobado (10 pantallas): https://claude.ai/artifact/CbV4gxiAQKc1BHbkJLMdrh

## Dispositivo objetivo (confirmado con el diagnóstico de la Fase 0)
| Dato | Valor | Impacto |
|---|---|---|
| Modelo | Xiaomi `MiTV-MOOQ0` (nombre interno `croods`) | — |
| Android | **10 (API 29)**, parche 2022-01-05 | `minSdk 29` |
| SoC / ABI | MediaTek `m7632`, 4 núcleos, **solo 32 bits** (`armeabi-v7a`) | Sin librerías nativas de 64 bits |
| RAM | 1,8 GB, **`low_ram=true`**, ~550 MB libres, swap casi lleno | Modo adaptativo arranca en "reducido"; presupuesto de memoria estricto |
| Pantalla | 1920×1080, densidad 320 (xhdpi) | Diseño a 960×540 dp |
| Almacenamiento | 8,3 GB libres en `/data` | Sin problema |
| Launcher actual | `com.jhonatan.milauncher` (Google tvlauncher y leanback ya desactivados) | TV-Os lo reemplaza |
| Fallback HOME | `com.duokan.factorytest/.FactoryLauncher` | Nunca debe quedar como Inicio |
| Backdrop | Instalado y activo como salvapantallas | Salvapantallas cubierto |
| `READ_TV_LISTINGS` | Definido, `prot=dangerous` (se puede conceder por ADB) | Top Shelf viable; probar en Fase 3 |

## Producto
| Tema | Decisión |
|---|---|
| Enfoque | Launcher propio + kit ADB sin root (sin ROM) |
| Estilo | Apple TV clásico: Top Shelf + primera fila de favoritas; al bajar, cajón de apps en cuadrícula |
| Top Shelf | Contenido de la app enfocada; si no publica nada, fondo con el color del icono y nombre grande |
| Personalización | Ordenar/ocultar apps (4 direcciones), tema (oscuro/claro/automático) + acento, tamaño (5, 6 o 7 columnas) |
| Perfiles | Selector al encender; cada perfil con su fila de apps y su fondo |
| Fondos | Solo desde el móvil: QR + página web local en la red Wi-Fi de casa |
| Salvapantallas | Google Backdrop del sistema (el reloj encima se quitó del alcance en la v1.0: no se puede dibujar sobre Backdrop) |
| Centro de control | Pulsación larga en Inicio: perfil, entrada, Wi-Fi, temporizador, modo de imagen, volumen |
| Rendimiento | Adaptativo según memoria disponible |
| Bienvenida | Crear perfiles → apps favoritas → tema y tamaño |
| Accesibilidad | Español/inglés, texto grande, alto contraste |
| Clima | Ubicación automática por IP (Open-Meteo); ciudad manual en Apariencia (v1.0) |
| Voz | Se mantiene el Asistente de Google |
| Continuar viendo | Contenido publicado por las apps, en el carrusel de cada app (apps recientes quitadas del alcance en la v1.0) |
| Limpieza | Equilibrada: PatchWall, anuncios, telemetría y apps de Xiaomi; se conservan Play Store, Chromecast y Asistente |
| Instalación y actualización | Solo con el script de PC: `install` (APK + permisos) ofrece aplicar `cleanup` al final |
| Nombre | TV-Os |

## Decisiones de la v1.6.0 (reemplazan a las de abajo)
| Tema | Decisión |
|---|---|
| Panel | Uno solo (`ControlCenter`): en el Inicio y encima de cualquier app. Lo que abre una pantalla de TV-Os desde otra app va por `MainActivity.goIntent` |
| Memoria | Al limpiar dice cuánto se liberó y cuánto sigue en uso del total |
| Apps | Una caja en el Inicio (`AppsBox`): cerrada, la barra de favoritas; con ▼ crece y enseña las demás. Sin "Continuar viendo" debajo, sin favoritas repetidas y sin HDMI, que está en el panel |
| Ocultar | Al mover una app aparece una zona debajo de la caja. Se devuelven desde Ajustes, "Apps ocultas" |
| Buscar | Lo que quedó a medias solo sale al escribir su título |
| Volumen del mando | Mientras el servicio de accesibilidad lee las teclas (para ≡), Android 10 da un solo paso de volumen y descarta la tecla (`KeyboardInterceptor.getEventDelay`). Desde la v1.6.1, al cambiar el volumen se dejan de leer 5 s: la pulsación siguiente repite |
| Volumen a la primera (v1.6.2) | Solo con `READ_LOGS` (`pm grant`, por ADB): `VolumeHold` lee de logcat las líneas `interceptKeyTi` de WindowManager, que dicen cuándo se pulsa y se suelta. Sin el permiso, la pausa de 5 s |
| Desinstalar (v1.6.2) | Segunda zona al mover una app. `ACTION_DELETE`: la confirmación es la de Android. Las del sistema (`FLAG_SYSTEM`) no se pueden |
| Inicio en el panel (v1.6.2) | Quitado: a él se va con ≡ |

## Decisiones de la v1.5.0 (reemplazan a las de abajo)
| Tema | Decisión |
|---|---|
| App del móvil | Abandonada: se quitan el enlace HTTPS, la vinculación y el puntero |
| Personas | Se crean y editan en la TV, en una sola ventana: nombre, foto y tema, sin elegir color. Las de la 1.4 se conservan; quien tenía un tema enviado por el móvil lo mantiene hasta elegir otro |
| Temas | Los 19 de Phone Deck, editor propio y uno de día y otro de noche |
| Fotos | Página web local con clave aleatoria, solo con la ventana abierta (QR), o una USB |
| Organizar apps | Mantener OK toma la app, las flechas la mueven y OK la suelta. Primera fila = barra del Inicio; última = ocultas. Sin menú ni estrellas |
| Panel sobre otra app | Ventana `TYPE_ACCESSIBILITY_OVERLAY` del servicio: no se abre ninguna actividad, la app no pasa a segundo plano |
| Accesibilidad | Solo escucha cambios de ventana para saber qué app está abierta; ya no puede leer la pantalla ni hacer gestos |
| Vídeo en los sugeridos | Comprobado en la TV: ninguna app de streaming publica `preview_video_uri`. Desde la v1.5.1, imágenes con movimiento (`MovingBackdrop`): uno de cada dos cuadros, solo en el Inicio, y se apaga si en los primeros 5 s no llega a 24 cuadros/s |

## Decisiones de la v1.3.0 (reemplazan a las de arriba)
| Tema | Decisión |
|---|---|
| Inicio | Imagen a pantalla completa de lo que se estaba viendo, barra de seis favoritas y, con ▼, "Continuar viendo" y todas las apps |
| Menú lateral | Con ◀ desde el borde; sin apps |
| Perfiles | El TV no los crea ni los elige: manda el último móvil que abrió TV Deck. Los que ya existían se conservan y se recuperan por nombre |
| Temas | Solo se eligen, crean y editan en el móvil; el TV pinta colores ya calculados |
| Favoritas | Compartidas con el móvil; gana el último cambio |
| Fondos y foto | Llegan por el enlace; se quitó la página web local |
| Primer arranque | Vincular un móvil o usar sin él |

## Decisiones tras el diagnóstico
| Tema | Decisión |
|---|---|
| MiLauncher (`com.jhonatan.milauncher`) | Se conserva instalado como Inicio de respaldo |
| Interfaz | Compose for TV con presupuesto de memoria medido en la Fase 1; si no lo cumple, Views |
| Limpieza | Grupo seguro + actualizaciones Xiaomi + multimedia USB Xiaomi + compartir pantalla Xiaomi (`tools/adb-kit/debloat-list.txt`) |
| Liberar memoria | Botón en el Centro de control (`killBackgroundProcesses`) |

## Arquitectura
- Kotlin + Jetpack Compose (foundation, sin tv-material), `minSdk 29` (Android 10), solo `armeabi-v7a`/sin código nativo. Presupuesto de memoria: < 70 MB PSS en Inicio (medido 78 MB antes de optimizar; ~20 MB son búferes de pantalla 1080p, fijos). Banners RGB_565, liberados solo cuando Android pide memoria (onTrimMemory) con TV-Os en segundo plano.
- DataStore (ajustes y perfiles en JSON). Sin servicios en la nube.
- Módulos: `home`, `controlcenter`, `scenes`, `settings`, `link`, `weather`, `perf`.
- `tools/adb-kit/`: diagnóstico, instalación, limpieza y restauración.

## Riesgos conocidos
- `READ_TV_LISTINGS` se concede por ADB (`pm grant`); su suficiencia para leer canales de otras apps está probada por la comunidad, no documentada por Google. Se verifica en la TV real.
- Sin root no se pueden usar `ACCESS_ALL_EPG_DATA` ni `ACCESS_WATCHED_PROGRAMS` (signature|privileged).
- Desde el 31/03/2025 Google Fotos no permite leer la biblioteca a apps de terceros; por eso el salvapantallas usa Backdrop.

## Fases
0. Diagnóstico de solo lectura ✅
1. Inicio, ordenar/ocultar apps, apariencia ✅
2. Perfiles, bienvenida, Centro de control ✅ (v0.2.3, verificado en el MiTV)
3. Top Shelf + Continuar viendo, fondo desde el móvil, clima ✅
4. Kit ADB de limpieza completa con opción de deshacer ✅ (verificado tras reiniciar)
5. Cierre v1.0: ciudad manual, clave propia, instalación en un paso ✅ **v1.0.0 verificada en el MiTV** (clima manual, foto de perfil, temporizador, entradas HDMI, apertura de Netflix y Disney+)

## Fase 2 (decisiones)
| Tema | Decisión |
|---|---|
| Abrir Centro de control | **Mantener ≡** (el mando no tiene botón de casa: ≡ envía `KEY_HOMEPAGE` → `KEYCODE_HOME`; corto = Inicio) o **SET** (`KEY_TASKMANAGER` → `KEYCODE_SETTINGS`), desde cualquier app vía accesibilidad. También el botón junto al reloj. Verificado con `getevent` |
| Perfil guarda | Fila de apps (orden y favoritas), apps ocultas, tema, acento, tamaño y accesibilidad. El fondo llega en la Fase 3 |
| Selector de perfiles | Al encender la TV (salir del reposo) si hay más de un perfil |
| Centro de control | Perfil, liberar memoria, temporizador (15/30/60/90), entradas, Wi-Fi, imagen, volumen y apagar |
| Apagar / temporizador | Servicio de accesibilidad (`GLOBAL_ACTION_LOCK_SCREEN`), activado por `install`. El firmware de Xiaomi descarta el administrador de dispositivo (verificado) |
| Entradas HDMI | `TvInputManager` + Live TV del fabricante. Por verificar en el MiTV |
| Primera apertura lenta tras encender | Carga de arranque del sistema (verificado en logcat), no TV-Os. Fase 4: bloquear arranque automático de apps (AnyDesk, Twitch, Amazon…) |

## Fase 3A (v0.3.0)
| Tema | Decisión |
|---|---|
| Saludo | "Buenos días / Buenas tardes / Buenas noches, [perfil]" en el Top Shelf (5–11 h, 12–18 h, resto) |
| Bienvenida | Al elegir perfil o terminar la bienvenida: avatar + "¡Hola, [perfil]!" durante 1,8 s |
| Top Shelf con contenido | Canales de vista previa (TvProvider, `READ_TV_LISTINGS` por `pm grant`, verificado); rota cada 7 s; sin contenido → color + nombre |
| Contenido por app | Carrusel a pantalla completa con la fila de favoritas encima (abajo): Watch Next de la app enfocada + sus recomendaciones; ▲ entra, ◀ ▶ navega, OK abre |
| Clima | ipapi.co (respaldo ipwho.is) + Open-Meteo, sin clave; cada 30 min con TV-Os en pantalla |
| Imagen | Acción `com.mitv.settings.PICTURE_SETTINGS` (encontrada con dumpsys) |
| Fase 3B | Fondo del perfil desde el móvil (QR + servidor local) ✅ v0.4.0 |
| Internet tras añadir el permiso | `EPERM` hasta reiniciar la TV: el permiso se añadió en una actualización (verificado) |
| YouTube | No publica canales ni Watch Next para launchers de terceros en el MiTV (verificado): muestra color y nombre |

## Fase 3B (v0.4.0)
| Tema | Decisión |
|---|---|
| Envío | Personalizar › Apariencia › "Fondo desde el móvil": QR + dirección + código de 4 dígitos |
| Servidor | HTTP propio en el puerto 8080 (o 8081/8082/8090), solo mientras la pantalla está abierta; exige el código; máx. 15 MB |
| Foto | Rotación EXIF corregida, recorte centrado 16:9, 1280×720 JPG por perfil en el almacenamiento interno |
| Dónde se ve | Inicio cuando la app enfocada no publica contenido, y detrás del cajón con velo |
| QR | ZXing core 3.5.3 (solo generación) |
| Carrusel | Sin recuadro azul al enfocarlo: indicadores + texto de ayuda |
| Foto de perfil | Mismo flujo QR: "Foto de perfil desde el móvil", recorte cuadrado 320×320; sustituye a la inicial en todos los avatares (v0.4.1) |

## Fase 4 (limpieza)
| Tema | Decisión |
|---|---|
| Apps desactivadas | `debloat-list.txt` (incluye Play Películas, Play Juegos y AnyDesk entera) |
| Arranque automático | Sin root no se puede bloquear el receptor de arranque (`pm disable` de componentes da "Shell cannot change component state"). Twitch, Apple TV, Viki y Mercado Libre Play: `RUN_ANY_IN_BACKGROUND ignore` + grupo `rare`. Sin tocar: Prime Video (decisión del usuario) y Netflix, YouTube, Max, Pluto TV y Plex (publican contenido para el carrusel) |
| Verificado tras reiniciar | AnyDesk y las apps de Xiaomi desactivadas ya no arrancan solas (logcat `-b system`) |
| Animaciones | 0.5 en las tres escalas |
| Deshacer | Cada ejecución guarda un respaldo en `reports/`; `cleanup-restore` los aplica todos y gana el más antiguo (estado original) |

## Fase 5 (v1.0.0)
| Tema | Decisión |
|---|---|
| Salvapantallas propio | Quitado del alcance; se mantiene Backdrop |
| Apps recientes | Quitadas del alcance; el carrusel por app cubre "Continuar viendo" |
| Ciudad manual | Apariencia › Clima: búsqueda con la geocodificación de Open-Meteo, confirmar y guardar; "Automática" vuelve a la IP. Común a todos los perfiles |
| Firma | Clave propia con `keystore.properties` (fuera de git). Sin él, clave de depuración. El primer cambio de clave obliga a desinstalar: se pierden perfiles y fotos; `install` lo detecta y pide confirmación |
| Instalación | `install` pregunta al final si aplica la limpieza |
| Actualizar | Extraer cada ZIP en una carpeta nueva y copiar `tools/adb-kit/reports` (respaldos de la limpieza) |

## Variante Kalley (Google TV)
| Tema | Decisión |
|---|---|
| Forma | Variante de Gradle aparte (`kalley`, paquete `com.jhonatan.tvos.kalley`); la `mitv` conserva su paquete y se actualiza igual que antes |
| Diferencias en el código | `BuildConfig.PICTURE_SETTINGS_ACTION` (vacía en Kalley → Ajustes generales) y `BuildConfig.HOME_KEY_OPENS_TVOS` (Inicio corto abre TV-Os por accesibilidad) |
| Launcher de Google TV | No se desactiva: `set-home-activity` + accesibilidad, reversible con `kalley/restore-home` (que restablece el Inicio guardado al instalar) |
| Limpieza | Pendiente del diagnóstico del Kalley |
| Dispositivo | Kalley `R4G` (`R4_GTV`), Android 14, Realtek rtd2851m 32 bits, 2 GB RAM (~480 MB libres). Detalle en `tools/adb-kit/kalley/README.md` |
| Liberar memoria | No funciona con otras apps en Android 14 (`killBackgroundProcesses` solo afecta a la propia app) |
| Estado | Diagnóstico hecho; instalación sin verificar |

## Enlace con la app TV Deck del móvil (retirado en la v1.5.0)
| Tema | Decisión |
|---|---|
| Transporte | HTTPS propio en el puerto 8791 (8792 y 8793 de respaldo), anunciado como `_tvdeck._tcp`. Certificado creado en la TV; el móvil guarda su huella al vincular |
| Vincular | Ajustes › Vincular celular (o el estado de arriba a la derecha): QR (incluye la huella) o código de 6 cifras, válido 5 minutos, un solo uso y anulado a los 5 fallos |
| Límite del código escrito | Sin QR, el móvil confía en la huella que ve la primera vez: alguien dentro de la misma Wi-Fi podría suplantar la TV justo en ese momento. Con QR no |
| Claves | Una por móvil; la TV solo guarda su SHA-256. Máximo 12 móviles |
| Cuándo escucha | Solo con algún móvil vinculado o con la pantalla de vincular abierta |
| Dónde vive | En el proceso del servicio de accesibilidad, que Android mantiene activo; por eso puede abrir apps sin otro servicio en primer plano |
| Qué no puede dar | Título, minuto ni pausa en vivo: exigen acceso a notificaciones, bloqueado en Android 10 con poca RAM. Solo si suena algo |
| Continuar viendo | Es de toda la TV, no de cada persona |
| Pruebas | `./gradlew :app:testMitvDebugUnitTest`: el servidor HTTPS real con una TV simulada. Sin probar aún en una TV |

## Diseño de Phone Deck (v1.1.0)
Sustituye al estilo Apple TV de la v1.0. Bocetos aprobados por el usuario.

| Tema | Decisión |
|---|---|
| Disposición | Barra superior, tarjetas y secciones abajo con la activa al centro (Control, Inicio, Apps, Escenas, Ajustes). Al bajar desde el contenido el foco llega siempre a la sección activa |
| Inicio | Tarjeta grande con lo que quedó a medias (o sugerencias de las favoritas), hora, clima con el paisaje de Phone Deck y grupo con pestañas. ◀ en la tarjeta pasa a la siguiente pendiente |
| Favoritas | Las ocho primeras del orden del perfil |
| Películas | Apps que se declaran de vídeo o que publican programas en la TV |
| Iconos | El real de cada app, cuadrado con radio del 23 %, 168 px en RGB_565 (antes, banners de 320 × 180) |
| Escenas | Propias de cada perfil y manuales. Brillo y calidez son una capa `TYPE_ACCESSIBILITY_OVERLAY`: solo oscurece y tiñe, no sube el brillo real. El brillo no baja de 20 |
| Volumen de la escena | No se toca hasta que se ajusta una vez |
| Luces | No están en la TV: no tiene conexión con Home Assistant. Se manejan desde el móvil |
| Kira | Sin sección en la TV hasta que funcione en ella |
| Pruebas | `DeckTest` maneja las pantallas con las flechas y deja capturas en `app/build/capturas`; `AppTest` arranca la app entera (Android 10 y 14 simulados). Si Maven Central falla: `-Probolectric.repo=<espejo>` |
| Sin verificar en la TV real | Rendimiento de la capa de color sobre vídeo, memoria, entradas HDMI y enlace con el móvil |

## Puntero del móvil (v1.2.0, retirado en la v1.5.0)
| Tema | Decisión |
|---|---|
| Por qué | El mouse Bluetooth no se vinculó con el Xiaomi del usuario |
| Dibujo | Ventana pequeña `TYPE_ACCESSIBILITY_OVERLAY` que se mueve, no una capa a pantalla completa: menos trabajo para la TV. Se oculta a los 5 s |
| Clic | 1) en TV-Os, directo a su ventana; 2) en otras apps, `ACTION_CLICK` en el elemento más pequeño bajo el cursor; 3) toque con `dispatchGesture`. La respuesta dice la vía usada |
| Límite | Varias TV ignoran `dispatchGesture` (https://github.com/virresh/matvt/issues/28). Las apps que dibujan su propia interfaz pueden no exponer elementos, y ahí solo queda el toque |
| Privacidad | Exige `canRetrieveWindowContent`. Solo se consulta al pulsar o desplazar: posición y si es pulsable. No se leen textos ni se guarda ni envía nada |
| Cerrar app | Volver al Inicio y `killBackgroundProcesses`. Android no deja cerrar la app que está en pantalla, y una con servicio activo puede seguir |
| Subtítulos | Sin vía desde TV-Os: no puede enviar teclas a otras apps |
| Apps técnicas | Se ocultan solo si venían con la TV y son de `com.mstar.`, `com.mediatek.`, `com.realtek.`, o su nombre es un nombre de paquete |
