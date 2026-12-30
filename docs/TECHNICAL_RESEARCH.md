# Investigación técnica — Fase 0

## Acceso e importación 6C.4 — Consulta 2026-12-30

Fuentes primarias actuales, documentos web mutables; no equivalen a pruebas del dispositivo:

| Fuente | Conclusión aplicada |
| --- | --- |
| [Scoped Storage/SAF](https://developer.android.com/training/data-storage/shared/documents-files) | OPEN_DOCUMENT para archivos y OPEN_DOCUMENT_TREE para árboles elegidos. Restricciones API30 sobre raíces/data/obb; no se generalizan a toda Android/media. Persistencia solo si se concede; archivo movido/revocado puede perder acceso. |
| [DocumentsContract](https://developer.android.com/reference/android/provider/DocumentsContract) | IDs opacos, árboles/documentos distintos, navegación por metadatos del proveedor. EXTRA_INITIAL_URI es sugerencia, no autorización. |
| [MediaStore](https://developer.android.com/training/data-storage/shared/media) | Colecciones indexadas y permisos por tipo; RELATIVE_PATH y URI de contenido. Una consulta no garantiza cubrir archivos no indexados. No DATA como fundamento ni rastreo global. |
| [Acceso parcial Android14](https://developer.android.com/about/versions/14/changes/partial-photo-video-access) | Distinguir completo/parcial/denegado y reevaluar acceso. La selección parcial no acredita permiso permanente de carpeta ni galería completa. |
| [Photo Picker](https://developer.android.com/training/data-storage/shared/photo-picker) | Alternativa privada para medios elegidos; no autoriza una carpeta ni resuelve archivos ausentes del índice. Se conserva OPEN_DOCUMENT para la alternativa puntual ya implementada. |
| [Permisos contextuales](https://developer.android.com/training/permissions/requesting) | Solicitar solo al usar la función y mantener alternativas al denegar. Búsqueda recurrente usa imágenes opcionales; no pide audio/video/escritura/acceso total. |
| [Recepción de datos](https://developer.android.com/training/sharing/receive) | SEND/MULTIPLE, ClipData/EXTRA_STREAM y revisión de contenido; filtros MIME no sustituyen validación. No se procesan enlaces como archivos ni se ejecutan intents anidados. |
| [Visibilidad específica](https://developer.android.com/training/package-visibility/declaring) | Consultas concretas Consumer/Business existentes, sin QUERY_ALL_PACKAGES. |
| [WorkManager](https://developer.android.com/develop/background-work/background-tasks/persistent/getting-started/define-work) | Mínimo periódico15min, ejecución diferible según restricciones/sistema; se conserva programación opcional y no se promete tiempo real. |
| [WhatsApp Android](https://github.com/WhatsApp/stickers/blob/main/Android/README.md), [proveedor oficial](https://github.com/WhatsApp/stickers/blob/main/Android/app/src/main/java/com/example/samplestickerapp/StickerContentProvider.java), [sonidos](https://github.com/WhatsApp/stickers/wiki/Sticker-Sounds) | Contrato de paquetes propios hacia WhatsApp. No documenta una API general para importar favoritos, chats, paquetes privados o asociaciones sonoras recibidas. No se deduce acceso privado por disponer del endpoint de exportación. |

Referencia funcional pública: [Sticker.ly](https://sticker.ly/), sección How to use, describe elegir imágenes, editar y exportar/compartir paquetes. Permite tomar como referencia pocos pasos y organización por paquete; no acredita qué API interna utiliza para detección/importación, permisos o sonidos de conversaciones. No se inspeccionó su aplicación instalada, copiaron recursos/código o asumieron protocolos. También se consultó la [ficha oficial de Sticker maker, Viko & Co](https://play.google.com/store/apps/details?id=com.marsvard.stickermakerforwhatsapp&hl=en): propone nombrar un paquete, añadir/recortar fotos o memes y publicar en WhatsApp. Ambas referencias favorecen pasos cortos y revisión del paquete; las fichas no acreditan sus APIs internas, permisos efectivos, importación de conversaciones o selección múltiple concreta. Su anuncio de sonidos no prueba recuperación de asociaciones privadas. El repositorio oficial WhatsApp sirve de referencia abierta de integración; no se inventa una equivalencia con esas aplicaciones.

Decisión: accesos válidos primero; MediaStore acotado por rutas candidatas exactas y lectura efectiva, con imágenes opcionales segúnAPI; SAF guiado y documentos/Compartir como alternativas. Las rutas públicas modernas/heredadas son candidatas históricas, no ubicación oficial universal. Principal/secundarios se consultan solo mediante volúmenes/proveedores disponibles. .nomedia, OEM, índices y permisos parciales impiden prometer cobertura total.

READ_EXTERNAL_STORAGE soloAPI29–32, READ_MEDIA_IMAGES en33+, READ_MEDIA_VISUAL_USER_SELECTED en34+; no permisos de audio/video/escritura. El caso de uso es detección recurrente en fuentes elegidas; su eventual distribución en una tienda requiere justificar elegibilidad y conservar alternativas privadas. No se publicó la app. No se añade permiso de galería para usar Shared/SAF.

No existe en las fuentes revisadas una asociación de importación de audio/visual recibidos que se pueda utilizar legítimamente. Se mantiene visual y se permite asociación manual explícita de archivos accesibles en el editor. No inferencias por nombres/fechas ni acceso a DB/chats/cifrados. Reproducir sonido o recuperar esa asociación sigue pendiente del usuario y de la disponibilidad real de los archivos.

Evaluación incremental: tamaños/fechas orientan TTL24h, nunca sustituyen SHA256. Checkpoints y lotes existentes evitan releer bytes recientes; consultas pueden enumerar metadatos otra vez. No se adopta una generación global como evidencia de identidad ni un monitor permanente. Copias por64KiB y límites reales protegen contra tamaño declarado falso; inspección por contenido y revisión previa a Biblioteca. Ninguna interacción física o benchmark Android ejecutado.

## Fluidez y coste de conversión — 30/12

Fuentes oficiales reconsultadas: [WhatsApp Android](https://github.com/WhatsApp/stickers/blob/main/Android/README.md), [contenedor WebP/ANMF](https://developers.google.com/speed/webp/docs/riff_container), [API libwebp](https://developers.google.com/speed/webp/docs/api), [WebPAnimEncoderOptions](https://chromium.googlesource.com/webm/libwebp/+/refs/heads/main/src/webp/mux.h) y [gif2webp](https://developers.google.com/speed/webp/docs/gif2webp). Mantienen animado512×512,500KiB/512000bytes,10s y mínimo8ms por cuadro. Ocho milisegundos no exigen reducir un video de60FPS: la agrupación50/84ms es nuestra alternativa de compresión, no requisito deWhatsApp. Imagen/audio tienen presupuestos separados.

Evidencia del usuario:227→68cuadros en3934ms, de≈57.7a17.3FPS medios, tras intentos a calidad90/80/70 con tiempos originales y después60 con agrupación50ms. El problema no es obligatorio por añadir sonido. Writer actual comprime cada imagen completa conBitmap.compress y encapsulaANMF; no usa el optimizador animado avanzado de libwebp. Conservar cualquier contenido/fotograma/calidad sin superar500KiB no es garantizable; los videos con movimiento/detalle en todo el lienzo son más difíciles que ilustraciones con zonas inmóviles.

| Alternativa investigada | Beneficio posible | Coste o condición |
| --- | --- | --- |
| Calidad60/50 con todos los tiempos antes de agrupar | Conservar FPS a cambio de más pérdida espacial | Más intentos/CPU y evaluar calidad; no adoptada automáticamente en esta tarea |
| RectángulosANMF de regiones cambiantes | Mantener imágenes/tiempos evitando repetir zonas iguales | Exige composición/blend/disposal/alfa correctos y comparación con cuadros reconstruidos; movimiento completo puede ahorrar poco |
| Fusionar solo cuadros realmente idénticos | Conservar toda la evolución visual y duración con menos datos | Comparación exacta, no descartar cuadros similares por umbral; aún no implementado |
| WebPAnimEncoder con optimización dekeyframes/mixed/minimize_size | Mejor selección de codificación/rectángulos | API nativa/NDK/JNI, licencias/ABI/tamaño/mantenimiento y evaluación propia; sin dependencia nueva ni herramienta de escritorio enAPK |
| Fragmento más corto elegido explícitamente | Más presupuesto por fotograma sin cambiar velocidad | Decisión del usuario, nunca recorte silencioso |

Se mantiene la política temporal existente en esta revisión. No se promete cero pérdidaFPS ni se presenta investigación como implementación. La prioridad futura para fluidez es medir60/50 sin agrupar y regionesANMF sobre fixtures representativos antes de cambiar el fallback; bibliotecas de escritorio no se distribuyen enAndroid.

Optimizaciones realizadas ahora: exportación sin renderer/crop personalizado decodifica512px, evitando producir1024 y reducir de nuevo; LOCAL/renderers/máscaras conservan1024. Audio con ganancia efectiva1 no hace pasada de reescritura, y guardar/exportar no calculan waveform que nadie consume; herramientaSonido/previews conservan cálculo real. Se omite comprobación de copia directa cuando tamaño/dimensiones ya la descartan. No se suprimen validaciones del resultado, hashes o decodificación. Concurrencia simultánea de codecs y cachés grandes se dejan fuera para evitar elevar presión de recursos sin mediciones endispositivo. No hay benchmarkAndroid ni porcentaje de aceleración acreditado.

Progreso: unidades realmente procesadas por etapa/intento, estadoindeterminado cuando no existe total fiable y tiempo transcurridoSystemClock. El número de intentos depende de la compresión y la latencia del codec varía, por lo que no se anuncia un tiempo restante inventado. Modal bloqueaAtrás/fuera, conserva cancelación explícita durante procesamiento y la oculta enSAVING. No inicia pruebas físicas: nuevas instrumentadas solo compiladas.

## Finalización Ogg29/12 — EOS observado

Logcat23:01 sitúa rechazoOpus enEOS páginas195/98. [OggWriter AOSP](https://android.googlesource.com/platform/frameworks/av/+/refs/heads/main/media/libstagefright/OggWriter.cpp) reconsultado muestra limitación relevante de cierre; no se asume versión idéntica en dispositivo. [RFC7845](https://www.rfc-editor.org/rfc/rfc7845.html) y [RFC6716](https://www.rfc-editor.org/rfc/rfc6716.html) respaldan finalización por muestras de paquetesTOC, preSkip y end-trimming. Se mantiene codec/muxer nativo y se finaliza solo salida temporal propia trasEOS/liberación; no validación permisiva ni modificación de originales. Dos pasadas verifican antes de escribir, corrigen cabeceras/CRC/granules y dejan payloads intactos. Hostoffline conOpus real propio+defectoEOS simulado pasa opusinfo/opusdec y produce PCM48000 muestras idénticas; evidencia phase-6c3-opus-finalization.txt. Android/clientes pendientes. Informe PHASE_6C3_VALIDATION.md.

## Reconsulta29/12 — Intentos con menos de tres y falloOpus

README/validador/proveedor oficiales reconsultados: mínimo3/máximo30,1–10 paquetes publicados, sonido256KiB/10s, AAC sin editlists y Opus sin gaps. Fuentes de secciones anteriores siguen vigentes. Por instrucción explícita posterior, la app permite intentos con1/2 miembros sin modificar el protocolo oficial ni fabricar relleno. Aviso contextual y aceptación externa pendiente; Sticker.ly observado por el usuario no prueba identidad de integración. Tope10 conservado tras aclaración. Selección del paso1 limitada al paquete de origen.

Logcat29/12 confirma fallbackOpus→AAC por IllegalArgumentException de validación; AAC devuelve duraciones3861/1920ms conMediaMetadataRetriever y cliente rechaza tras abrir sonido. No causa física confirmada. Se añade motivo estructuralOpus y subetapa, conservando controles. [OggWriter AOSP](https://android.googlesource.com/platform/frameworks/av/+/refs/heads/main/media/libstagefright/OggWriter.cpp) consultado como referencia, sin asumir que el dispositivo ejecute esa revisión ni modificar encoder/salidas nativas. Informe PHASE_6C3_VALIDATION.md.

## Compatibilidad de lectura AAC — 19/12, segundo intento

Logcat13:50 demuestraAAC_MP4/3861ms/32641bytes y descriptor abierto antes de rechazoConsumer; no se deduce causa por ese formato. Se reconsultó [validador oficial](https://github.com/WhatsApp/stickers/blob/main/Android/app/src/main/java/com/example/samplestickerapp/StickerPackValidator.java): mediaDurationMs utilizaMediaMetadataRetriever. Nuestra comprobación previaMediaExtractor/fullDecode no sustituía esa lectura. Se añade metadata AAC legible/>0/<=10s al perfil externo, sin tocarencoder/bytes, sin igualdad adicional entrelectores ni relajar editlists/estructura. [Android documenta](https://developer.android.com/media/platform/supported-formats) encoderOpus desdeAPI29, pero disponibilidad/formato se comprueban en el dispositivo; no se fuerza un encoder desconocido por versión. El formato finalAAC no distingue reutilización de fallback: ahora se registra esa decisión con enums yfallo real. Falta prueba manual sin sonido y versionescliente/Android. Rechazo físico no resuelto.


## Diagnóstico por evidencia del usuario — 2026-12-19

README, validador y alta oficiales reconsultados sin modificar contrato de15/12. Logcat del usuario llega a publicación y solicitudSOUND32641bytes, luegoREJECTED/NOT_ADDED y mensaje genérico; ningún codec concreto ni causa se deducen solo del tamaño. PROVIDER_OPEN anterior era previo a hash/apertura, por lo que se añade marca de descriptor completado y formato/duración de metadata validada. validation_error se leeString no nulo según muestra de alta; categorías de prefijos conocidos son heurística segura, no códigos privados ni prueba de contenido. No texto externo crudo enlogs. Inferir fallo de encoder/gaps/editlist o una incompatibilidad universalConsumer antes de ver evidencia adicional sería prematuro. No se cambian encoders/bytes históricos ni se recorta/elimina audio automáticamente.


## Reconsulta 6C.3 — 2026-12-15

Fuentes primarias main mutable: [repositorio](https://github.com/WhatsApp/stickers), [README Android](https://github.com/WhatsApp/stickers/blob/main/Android/README.md), [validador](https://github.com/WhatsApp/stickers/blob/main/Android/app/src/main/java/com/example/samplestickerapp/StickerPackValidator.java), [proveedor](https://github.com/WhatsApp/stickers/blob/main/Android/app/src/main/java/com/example/samplestickerapp/StickerContentProvider.java), [alta](https://github.com/WhatsApp/stickers/blob/main/Android/app/src/main/java/com/example/samplestickerapp/AddStickerPackActivity.java) y [wiki sonido](https://github.com/WhatsApp/stickers/wiki/Sticker-Sounds). Consulta no identifica el código del cliente instalado.

Se confirman3–30 miembros homogéneos visualmente,512², estático102400bytes/animado512000bytes,8ms porframe/10s total. Transparencia y margen de adaptación no exigen segmentación; borde blanco8px es recomendación. Icono estático96²/51200bytes (validador admite dimensiones24–512; se conserva objetivoREADME). README conserva1–10 paquetes, por eso se mantiene límite10 activos; identificadores/nombres generados más restringidos son política segura de rutas, no formato general impuesto a Biblioteca. El loopinfinito sigue política conservadora de preparación, documentada, no supuesto requisito validado por el código oficial.

Cambio frente6A/6B/6C.1: sonido ahora256KiB/262144bytes según README y SOUND_FILE_SIZE_MAX_BYTES=256*1024,10s; recomendación100KB. Opus/Ogg preferido y AAC/MP4 sin edit lists; README advierte granules sin gaps. Columna opcional/null, MIME, endpoint y versionado se conservan. Límites locales8MiB/30s no cambian. Nuevo techo solo para nuevas validaciones/publicaciones; bytes históricos preservados y lectura limitada al techo anterior. No se reescribe evidencia histórica para aparentar que antes se investigó otro valor.

Alta conserva acción/extras oficiales y cliente explícito; validation_error solo indica rechazo, sin registrar texto no confiable. Android mínimo anunciado2.26.48.10 sigue orientativo y no prueba disponibilidad/sonido por cliente. Contrato consultado no confirma envío/reproducción propia ni compatibilidadConsumer/Business. Evaluación host6C.3 usa herramientaslibwebp1.6.0 existentes y gráficos propios; no Android/WhatsApp.

## Decisión 6C.2 — Segmentación offline (2026-12-14)

Se retiene U2NETP y LiteRT2.1.0 CPU existentes. Pesos TFLite4.575.464bytes, SHA256 558136589a47e97f53944ac3f65ba56f4efb5f6bae8e92b573e7c463d20fdb58, entrada FLOAT32 NHWC1×320×320×3 y salida fusionada1959 de siete salidas; el índice crudo3 no se sustituye por el primer tensor. Resolución320 es de inferencia y no fija la salida del sticker. Artefacto y operadores inspeccionados por PrepareDebugModel, no reconvertidos ni reemplazados.

Fuentes primarias reconsultadas: [U-2-Net Apache2](https://github.com/xuebinqin/U-2-Net/blob/master/LICENSE), [confirmación del autor sobre código/modelos y datasets](https://github.com/xuebinqin/U-2-Net/issues/208), [tarjeta del artefacto Apache2](https://huggingface.co/wasi-master/u2netp-tflite), [onnx2tf MIT](https://github.com/PINTO0309/onnx2tf/blob/main/LICENSE) y [LiteRT2.1.0](https://github.com/google-ai-edge/LiteRT/releases/tag/v2.1.0). Avisos Apache y procedencia incluidos; onnx2tf no se distribuye, aviso MIT conservado. La licencia de datasets es independiente; no se incorporan imágenes privadas ni datasets al APK. La paridad numérica declarada por el conversor no es una medición propia.

Alternativas: [MODNet](https://github.com/ZHKKKe/MODNet) Apache2 se especializa en retrato; [RobustVideoMatting](https://github.com/PeterL1n/RobustVideoMatting) es matting humano recurrente y código GPL3; [DIS/IS-Net](https://github.com/xuebinqin/DIS) ofrece segmentación general pero no se dispone de un artefacto ligero compatible verificado que justifique sustituir el actual. No se adoptan por ámbito, licencia/complejidad o falta de evidencia de ventaja móvil. No se anuncian sus pesos como aptos por extensión automática de licencias de código.

Runtime2.1.0 ya compatible con la cadena existente; no se repite actualización a2.3.0 que anteriormente exigía metadata Kotlin incompatible. Es una versión beta existente, riesgo documentado, no una nueva dependencia elegida como estable. Bundled conserva offline desde instalación frente a Play services. Nativas arm64-v8a/x86_64; 32bits conserva el resto de la aplicación. OpenCL llega transitivamente en AAR, pero no se activa GPU/NPU.

Animación: inferencia independiente en cada fotograma fuente elegido, máximo120, alfa suave, sin máscara fija/propagación/suavizado que produzca estelas o atraviese escenas. Evita esos riesgos por diseño pero no garantiza ausencia de parpadeo. Presupuesto de máscaras16MiB, buffers y sesiones acotados. Calidad con cabello/pelaje/objetos/memes, rendimiento y memoria Android todavía no medidos; opción animada experimental.

Evaluación host acotada :app:evaluateSegmentationModel --offline falló antes de crear sesión ONNX por UnsatisfiedLinkError al inicializar onnxruntime.dll en Windows. No hubo inferencia, tensor ni métricas. No se instalaron componentes del sistema ni se alteró modelo/runtime para ocultarlo. Evidencia phase-6c2-host-evidence.txt; no permite inferir incompatibilidad de LiteRT Android. Inferencia real instrumentada preparada y solo compilada. Detalles y tamaños finales en PHASE_6C2_VALIDATION.md.

## Revalidación 6C.1 — 2026-12-13

Wiki Sticker-Sounds, issue1163, README Android, StickerContentProvider y StickerPackValidator oficiales reconsultados: se conserva el contrato sonoro 6A/6B, 10s/1.000.000bytes, Opus/Ogg preferido o AAC/MP4 sin edit lists, nombre/columna/endpoint/MIME/versionado. Límites exactos contrastados con constantes SOUND_FILE_SIZE_MAX_BYTES y SOUND_DURATION_MAX_MS. Referencias completas en PHASE_6C1_VALIDATION.md y apartado 6A inferior.

El [issue1163](https://github.com/WhatsApp/stickers/issues/1163) contiene reportes de Consumer2.26.48.74 y Business2.26.48.77 con resultados distintos y un colaborador de WhatsApp reconoce despliegue gradual el11/12. Son reportes ajenos y no equivalen a reproducción propia o incompatibilidad universal por versión. Mínimo anunciado Android2.26.48.10 es orientativo; versiones mayores no garantizan disponibilidad por cliente. Se informa sin bloquear un intento autorizado y se ofrece copia explícita sin audio.

La autorización6C.1 habilita la integración sin esperar prueba física; no cambia el contrato ni el estado de evidencia. physicalCompatibilityVerified permanecefalse. Opus/AAC nativos, reproducción y Consumer/Business siguen pendientes; no se añade FFmpeg/JNI/NDK ni se repite host sin necesidad.

## Corrección posterior 6B — Duración y origen AAC/MP4 (2026-12-13)

Logcat del usuario demuestra una pista que comienza en 128.208us y termina en 3.865.541us, con KEY_DURATION=3.865.520us y EOS real. No es un span desde la primera muestra en ese archivo. No se generaliza a todo MP4: el [extractor AOSP](https://android.googlesource.com/platform/frameworks/av/+/refs/heads/main/media/module/extractors/mp4/MPEG4Extractor.cpp), consultado el 13/12/2026 (blob 0695ceb6747b215d8c2490825b00179ff6d5af44), obtiene KEY_DURATION de cabeceras y trata offsets/edit lists por separado; esa consulta no identifica la implementación del teléfono. Se corrobora el final mediante consulta acotada de timestamps antes de convertir a duración relativa. Metadata ya relativa y casos no corroborados permanecen intactos. No se repite investigación WhatsApp ni se habilita exportación. Cálculo/regresión JVM y limitaciones en PHASE_6B_VALIDATION.md; reproducción física del resultado aún pendiente.

## Fase 6B — Reconsulta e integración preparada

Se reconsultaron wiki Sticker-Sounds, issue 1163, README Android, StickerContentProvider y StickerPackValidator oficiales (enlaces en 6A), sin cambiar el contrato documentado el 13/12/2026: sonido opcional, Opus/Ogg preferido o AAC/M4A sin edit lists, hasta 10 segundos/1.000.000 bytes, nombres hasta 128 caracteres, columna sticker_sound_file_name y endpoint stickers_asset, image_data_version superior por cambios y clientes anteriores que pueden ignorar audio. No acredita Consumer/Business físicamente.

Reutilización de 6A sin repetir evaluación host: AudioRecord en main, AudioWorkspace/Inspector/Decoder/Engine/Playback, PCM y onda reales. Guardado local WAV para no exigir encoder Opus; conversión oficial separada y privada. M4A reutilizable solo si pasa estructura y decodificación; nunca renombrado ficticio. Sin FFmpeg/JNI/NDK, dependencias nuevas o cambios de versiones/licencias.

La precisión audiovisual, grabación/reproducción y salida de MediaMuxer permanecen pendientes de Android. Política local de duraciones/PTS/repetición en ARCHITECTURE.md; no se extrapola a WhatsApp. La disponibilidad central bloquea publicación/exposición sonora; suites nativas solo compiladas. Evidencia host 6A conservada. Verificación final de 6B e inventario en PHASE_6B_VALIDATION.md.

## Decisión vigente 6A — Sonido oficial (consulta 2026-12-12, revalidada 2026-12-13)

La conclusión histórica de Fase 0 sobre inexistencia de API sonora queda sustituida. [Wiki Sticker Sounds](https://github.com/WhatsApp/stickers/wiki/Sticker-Sounds), revisada el 11/12, anuncia disponibilidad desde el 10/12/2026; [issue 1163](https://github.com/WhatsApp/stickers/issues/1163), [README Android](https://github.com/WhatsApp/stickers/blob/main/Android/README.md), [validador](https://github.com/WhatsApp/stickers/blob/main/Android/app/src/main/java/com/example/samplestickerapp/StickerPackValidator.java) y [proveedor oficial](https://github.com/WhatsApp/stickers/blob/main/Android/app/src/main/java/com/example/samplestickerapp/StickerContentProvider.java) consultados en sus versiones actuales. HEAD anunciado por git ls-remote: fc6d9376639b8a49fa9c847c77083a127e0a0588; las lecturas web son de main y no se presenta ese SHA como verificación independiente de cada página de wiki.

Contrato comprobado: Android 2.26.48.10+, un sonido opcional por sticker estático o animado; miembros con/sin sonido pueden coexistir, nunca visuales estáticos/animados en un mismo paquete. Ogg Opus .opus preferido o AAC/MP4 .m4a sin edts/elst. Constantes del validador: SOUND_FILE_SIZE_MAX_BYTES=1_000_000; SOUND_DURATION_MAX_MS=10_000; nombre hasta 128 caracteres sin / ni ..; nuestra allowlist es deliberadamente más restringida. Recomendaciones: mono, volumen equilibrado y hasta 100 KB; no son condiciones obligatorias equivalentes a los máximos. Columna opcional sticker_sound_file_name, null/sin valor para miembros mudos; stickers_asset existente; MIME audio/ogg o audio/mp4; aumentar image_data_version al cambiar sonido. Un audio inválido puede rechazar el paquete entero; clientes anteriores ignoran el sonido. La versión instalada orienta, no demuestra despliegue/funcionamiento. No hay evidencia propia de Consumer ni Business; no extrapolar soporte iOS/Consumer a Business.

| Alternativa | Decisión 6A y límites |
| --- | --- |
| AudioRecord / MediaRecorder (plataforma) | AudioRecord PCM16 mono para recorte/onda deterministas, WAV finalizado y permiso debug solicitado al pulsar grabar. MediaRecorder no ofrece acceso directo a muestras para estas tareas; no se incorpora un segundo grabador. |
| MediaExtractor / MediaCodec | Tracks, PTS y decodificación por bloques, consulta real de codecs disponibles; variantes dependientes del fabricante. Cifrado rechazado. PCM16 y salida PCM float controlada; WAV de entrada solo PCM16 admitido por el extractor. |
| MediaMuxer Ogg / MP4 | Ogg disponible desde API29; Opus encoder debe existir y aceptar la configuración. AAC alternativo solo si no contiene listas de edición y supera decodificación. No se escribe un muxer Ogg propio. |
| MediaPlayer / AudioTrack | MediaPlayer con preparación asíncrona, posición real, fragmento y audio focus. AudioTrack permitiría reloj de muestras pero requeriría un segundo pipeline de reproducción no necesario para la POC; sincronización audiovisual física pendiente. |
| libopus 1.6.1 / libogg (BSD/Xiph), JNI | Alternativa posible si se demuestra bloqueo nativo. No añadidas: aumentarían ABIs, proceso nativo y mantenimiento antes de disponer de evidencia de dispositivo. |
| FFmpeg (licencia según compilación LGPL/GPL) | No integrado. Ninguna necesidad demostrada de un motor pesado para PCM breve. No se descargó ni se distribuye en APK. |

APIs Android sin dependencia ni ABI propios adicionales; implementación de plataforma/API29+, licencias y ABI del sistema. No se cambian versiones ni el catálogo. [Formatos soportados](https://developer.android.com/media/platform/supported-formats), [MediaMuxer](https://developer.android.com/reference/android/media/MediaMuxer), [formatos de salida](https://developer.android.com/reference/android/media/MediaMuxer.OutputFormat) y [RFC7845 Ogg Opus](https://www.rfc-editor.org/rfc/rfc7845) son referencias técnicas. Disponibilidad de encoder no equivale a contenedor válido. El verificador Ogg implementa CRC, serial/sequence, lacing, encabezados, pre-skip/gránulo/EOS; la decodificación completa es un paso adicional obligatorio.

Evaluación host acotada: herramientas oficiales enlazadas por [Opus downloads](https://opus-codec.org/downloads/), Windows opus-tools 0.2/libopus1.3/libopusenc0.2.1, archivadas solo bajo build y con avisos BSD/Xiph del distribuidor. Es una utilidad host antigua aplicada únicamente al tono propio; NO es el motor del APK ni se usa con entradas privadas/no confiables. ZIP HTTPS 1.043.241 bytes, SHA-256 a1ae3c806adee9b008348166251f938dd7774ba6987d392187202b11d1152e90, comprobado antes de ejecutar en futuras evaluaciones. El código de evaluación y su checksum quedan versionables; no se agrega un binario al repositorio. Codificación, opusinfo, opusdec y lectura PCM independiente por Java Sound superados: 6.365 bytes, 1.000.000 us, 51 paquetes, 48.000 muestras, pico 9.120 y RMS 6.329,14. Ninguna prueba host valida MediaCodec/MediaMuxer o WhatsApp. Detalles y pendientes: PHASE_6A_VALIDATION.md.

Recuperación 13/12: wiki/README/validador/proveedor oficiales reconsultados sin cambio de conclusión. Host repetido tras corregir EOS/overflow del parser: 6.365bytes/1.000.000us/51 paquetes y 48.000 muestras decodificadas, pico9.120/RMS6.329,1422; evidencias inicial y nueva separadas en tools/audio. Ninguna ejecución Android/Consumer/Business. AAC sigue como alternativa condicionada: nueva prueba instrumentada evalúa codificación, decodificación y edit lists, solo compilada. No hay resultado M4A nativo real ni razón para prometerlo universalmente. Sin dependencias Android nuevas; build completo/239 JVM/Lint0 errores/130 advertencias/aislamiento correctos. Informe PHASE_6A_VALIDATION.md.

## Decisión 5B — Reutilización y contrato animado (2026-12-10)

Revisión puntual de [README Android](https://github.com/WhatsApp/stickers/blob/main/Android/README.md) y [proveedor oficial](https://github.com/WhatsApp/stickers/blob/main/Android/app/src/main/java/com/example/samplestickerapp/StickerContentProvider.java): se conservan perfiles/columnas/endpoints ya investigados y se incorpora animated_sticker_pack desde el tipo real del snapshot. El contrato publicado incluye ahora referencias a sonidos; quedan fuera de 5B, sin investigación adicional ni POC-04 y sin asumir verificación física.

No hay motor/dependencias nuevos ni repetición de POC host 5A. Se reutilizan gifdecoder 5.0.9, planificación/lectores/Bitmap+ANMF, adaptador por frame y renderer estático compartido. Los tiempos y límites centrales no cambian. La reutilización exige decodificar todos los frames y comprobar transparencia de píxeles: una bandera de cabecera no demuestra transparencia.

Preview secuencial reducida con capas, miniaturas acotadas y planificación temporal; rendimiento/orientación/VFR y precisión MP4 reales pendientes. Room 4→5 y borradores animados v3 preservan tipos/recetas/históricos y formatos estáticos. Fuentes, garantías, tamaños medidos, compatibilidad y recorridos físicos en [PHASE_5B_VALIDATION.md](PHASE_5B_VALIDATION.md).

La evidencia parcial host y los pendientes físicos 3E/4B/5A permanecen vigentes; no validan el pipeline Android de producción. Fase 6 no iniciada.

## Decisión Fase 5A — Animaciones (2026-12-09)

Se revisaron contrato Android WhatsApp/stickers, especificación RIFF/WebP, libwebp 1.6.0/WebPAnimEncoder/licencia BSD-3-Clause, gifdecoder 5.0.9/MIT y APIs Android ImageDecoder/MediaExtractor/MediaMetadataRetriever/MediaCodec. Fuentes exactas y matriz de alternativas en [PHASE_5A_VALIDATION.md](PHASE_5A_VALIDATION.md).

Elegidos gifdecoder Java para composición GIF; MediaExtractor para tiempos reales y retriever escalado para MP4 SDR con decoder disponible; ImageDecoder para frames WebP y reproducción; multiplexador RIFF secuencial propio con bitstreams reales de Bitmap. libwebp oficial se usa como verificador independiente host, sin integrar NDK/JNI ni herramientas Windows al APK. No se añaden FFmpeg, Media3 ni otro motor pesado. No se confunde reproducir AnimatedImageDrawable con extraer todos sus frames.

La evidencia host encontrada y la reejecución de recuperación verifican WebP real de 3 frames, 400 ms, 326 bytes y alfa/píxeles mediante webpmux/dwebp/ImageIO; no acredita ejecución Bitmap/codec Android. GIF sintético independiente y MP4 instrumentado generado, sin archivos personales. Compresión escalonada y reducción temporal mantienen intervalo/velocidad; la calidad y precisión MP4 quedan pendientes de dispositivo. No hay segmentación animada ni inferencia nueva.

Límites separados: copia de entrada 256 MiB (GIF 32 MiB por decoder), índices/resolución acotados; salida local 30 s/1024 px/64 MiB/600 imágenes; perfil WhatsApp 512×512, 512000 bytes, 10 s, frames >=8 ms, bucle infinito conservador y futuros paquetes homogéneos 3–30. Son categorías diferentes; origen largo/pesado no se rechaza por límites del destino si puede recortarse/procesarse dentro del presupuesto.

Viabilidad de U2NETP animado solo documental: latencia por frame, memoria, parpadeo y coherencia temporal requieren estudio propio. 4B sigue debug y pendiente física; no se modifica el modelo/runtime. La autorización puntual CRLF/LF del verificador de evidencia no cambia segmentación.

Las secciones siguientes son registros históricos; prevalece el alcance 5A autorizado.

## Actualización 4B experimental Android (2026-12-09, estado vigente)

Autorizado probar U2NETP directamente en Android debug sin resolver la DLL del host. El artefacto Apache-2.0 de [wasi-master/u2netp-tflite](https://huggingface.co/wasi-master/u2netp-tflite) se fija por SHA-256 558136589a47e97f53944ac3f65ba56f4efb5f6bae8e92b573e7c463d20fdb58 y tamaño 4.575.464 bytes. Declaración de pesos del [propietario #208](https://github.com/xuebinqin/U-2-Net/issues/208) y avisos de datasets conservados; no se reprodujo la conversión ni su paridad.

Inspección FlatBuffer ejecutada: TFL3/schema3, float32 entrada NHWC [1,320,320,3], siete salidas [1,320,320,1], serving_default/salida fusionada 1959, sin custom/Flex; ADD, LOGISTIC, MAX_POOL_2D, RESIZE_BILINEAR, CONCATENATION, TRANSPOSE y CONV_2D. Runtime valida también tipos/formas antes de inferir y ejecuta por nombres, pues salida 1959 ocupa índice 3 del subgrafo, no 0.

Se adopta solo experimentalmente [LiteRT 2.1.0](https://github.com/google-ai-edge/LiteRT/releases/tag/v2.1.0) bundled CPU/CompiledModel/debugImplementation (Apache-2.0, release beta). 2.3.0 falló por metadatos Kotlin 2.4; 2.1.0 compila con Kotlin 2.2.10 sin modificar la cadena ni saltar comprobaciones. No se utilizan GPU/Play services/NPU ni descargas instaladas. El AAR empaqueta OpenCL aunque la ejecución seleccionada sea CPU; ABI observadas arm64-v8a/x86_64, 32 bits no garantizados.

Pipeline según preprocesamiento upstream: ImageDecoder orientado/sRGB, cuadrado temporal 320, RGB/máximo por imagen/ImageNet, blanco solo al componer alfa para entrada; salida finita/no degenerada a máscara suave 8-bit. Original/alfa separados, restauración manual, recurso por SHA y codec v2 compatible con v1; no se reinfiere para guardar. Executor serial con dos hilos CPU, liberación por solicitud; cancelar descarta resultados aunque la llamada nativa tarde en terminar.

Verificados empaquetado/compilación y 132 JVM, Lint 0 errores/102 advertencias e aislamiento de ML en release. **No hay inferencia Android ni calidad/latencia/memoria pico medidas.** Logcat debug mide etapas/tiempos/deltas aproximados cuando el usuario ejecute la solicitud; prueba física modo avión y sujetos/cancelación/recuperación preparada. APK debug 64.253.158 bytes frente a 39.679.940 anterior; modelo 4.575.464 y bibliotecas LiteRT/OpenCL 18.007.704 bytes sin comprimir. Release 5.550.874 bytes sin modelo/runtime; diferencia no equivale a medir memoria o tamaño instalado.

Fuentes reconsultadas y detalles de licencia, operadores, artefacto, dependencias, limitaciones, corpus y evidencia en [PHASE_4B_VALIDATION.md](PHASE_4B_VALIDATION.md). No se repiten evaluaciones descartadas ni ONNX/Windows. Release definitivo y cierre 4B pendientes de aprobación física; Fase 5 no iniciada. Las secciones siguientes son registros históricos.

## Fase 4B — Evidencia nueva y bloqueo de ejecución (2026-12-08)

La [declaración del propietario U-2-Net #208](https://github.com/xuebinqin/U-2-Net/issues/208) aporta evidencia específica sobre modelos publicados, además de la licencia del código; mantiene su advertencia de datasets. No acredita por sí sola toda conversión de terceros. IS-Net conserva una [consulta específica de pesos sin aclarar](https://github.com/xuebinqin/DIS/issues/150) en las fuentes consultadas.

Se descargaron/verificaron por hash candidatos U2NETP LiteRT y ONNX; no se adoptaron en Android. Se preparó corpus piloto licenciado. La inicialización de ONNX Runtime CPU host falla antes de inferir; la instalación del CLI LiteRT por MCP no se confirmó. No hay segmentación ni métricas verificadas, ni cambio del requisito offline.

Fuentes, tamaños/SHA-256, contratos declarados frente a verificados, licencias, comandos, error nativo y decisión pendiente en [PHASE_4B_VALIDATION.md](PHASE_4B_VALIDATION.md). Se aplicó y verificó únicamente la corrección productiva de Lint; 116 JVM aprobadas y Lint 0 errores/98 advertencias. Sin modelos/runtime en APK.

## Actualización Fase 4 — Segmentación local (2026-12-08)

Se investigaron las [opciones oficiales de Subject Segmentation](https://developers.google.com/ml-kit/vision/subject-segmentation/android), [Selfie Segmentation](https://developers.google.com/ml-kit/vision/selfie-segmentation/android), [U²-Net](https://github.com/xuebinqin/U-2-Net), [IS-Net/DIS](https://github.com/xuebinqin/DIS), [LiteRT Android](https://developers.google.com/edge/litert/android) y la [licencia RMBG-2.0](https://huggingface.co/briaai/RMBG-2.0). Consulta documental: 2026-12-08.

No se adopta SDK ni modelo. Subject requiere obtener un modelo mediante Play services y no cumple la garantía de primer uso offline; Selfie está enfocada en personas. U²-Net/IS-Net siguen como candidatas para comprobar artefacto/pesos y su redistribución, conversión móvil y calidad/recursos; la licencia del código no acredita automáticamente cada peso/dataset. LiteRT es runtime, no resuelve esa selección. RMBG-2.0 añade restricciones comerciales.

El editor manual ya tiene máscaras vectoriales y renderer nativo, sin fingir segmentación. No hay evidencia de inferencia real, tamaño añadido por ML ni mediciones de calidad/rendimiento. Evaluación comparada, licencias, enlaces y corpus propio/sintético propuesto en [PHASE_4_VALIDATION.md](PHASE_4_VALIDATION.md#7-eliminación-automática-evaluación-y-decisión-pendiente). La adopción exige una decisión expresa; Fase 4 no se declara cerrada íntegramente.

Las secciones siguientes conservan la investigación de fases anteriores.

Consulta: 2026-12-03/04, America/Buenos_Aires; cierre documental: 2026-12-04. Hubo acceso a Internet. Las fuentes se consultaron en sus ramas publicadas actuales; son mutables. No se ejecutó ninguna POC, no se vinculó WhatsApp ni se validó una integración en dispositivos.

## Decisión de administración 3D (2026-12-07)

Revisión puntual del README Android, WhitelistCheck y AddStickerPackActivity de WhatsApp/stickers main. Se mantiene ID externo y se anuncia una versión de datos superior; la consulta solo confirma pertenencia, sin versión cargada. avoid_cache no ofrece invalidación garantizada y no se identificó borrado remoto en el contrato revisado.

La implementación sustituye la restricción de un snapshot por identidad de 3C por puntero transaccional y nombres inmutables por versión, conservando todos los recursos publicados. No promete atomicidad global entre llamadas ni refresco inmediato. Retiro local y acceso histórico autorizado se distinguen de eliminación remota. Fuentes, límites y prueba real pendiente en [PHASE_3D_VALIDATION.md](PHASE_3D_VALIDATION.md).

## Decisión de implementación 3C (2026-12-07, registro histórico)

Revisión puntual del contrato estático de WhatsApp/stickers main sin cambios sustanciales frente a 3A; enlaces exactos y fecha en [PHASE_3C_VALIDATION.md](PHASE_3C_VALIDATION.md). Se conserva el perfil conservador de diez publicados, separado de preparados y biblioteca.

La implementación definitiva usa ImageDecoder/Canvas y encoder WebP nativo, sin nueva dependencia: copia compatible o lossless/API30 y calidades descendentes acotadas 100 a 70, con revisión perceptual pendiente. PNG estático de icono. Se rechaza APNG además de animaciones detectadas por plataforma.

Decisión de consistencia: identidad publicada con un único snapshot inmutable en 3C, sin sesiones por UID ni reemplazos. Los nombres incluyen ID de snapshot. La actualización avanzada debe diseñarse en 3D; el contrato externo no garantiza atomicidad de múltiples llamadas. Estas decisiones no constituyen prueba de aceptación real de los clientes.

## 1. Entorno observado

| Elemento | Evidencia local |
| --- | --- |
| Estructura | settings.gradle.kts incluye :app, aunque el contexto inicial del IDE reportaba cero subproyectos. Plantilla MainActivity, ui/theme, recursos, prueba JUnit y prueba instrumentada de ejemplo. |
| Identidad | namespace/applicationId com.dmc.stickersfaciles. |
| SDK | minSdk 29; compileSdk y targetSdk 37. Plataforma android-37.0 revisión 2, API 37.0, PreviewSdkInt=0. También instaladas plataformas 35 y 36. |
| Herramientas SDK | Build Tools 35.0.0, 36.0.0 y 36.1.0; platform-tools; NDK 27.1.12297006 y CMake 3.22.1 detectados. El proyecto aún no necesita NDK. No se encontró sdkmanager en cmdline-tools/latest/bin. |
| AGP / Gradle | 9.5.3 / Wrapper 9.6.0, con checksum de distribución configurado. |
| Kotlin | Catálogo y plugin Compose 2.2.10; resolución del compilador 2.2.10 observada en el build. AGP usa Kotlin incorporado. El Kotlin 2.3.21 que imprime gradlew --version corresponde al entorno interno de Gradle y no identifica el compilador de la app. |
| Compose | buildFeatures.compose=true; BOM 2026.02.01, Material 3, tooling y preview. |
| Java | JBR OpenJDK 25.0.4.1 de Android Studio; daemon solicitado Java 25 en gradle/gradle-daemon-jvm.properties. sourceCompatibility/targetCompatibility Java 11 son el nivel de compilación, no el JDK que ejecuta Gradle. |
| Tema | La plantilla ya selecciona colores dinámicos desde API 31 y paleta alternativa; sigue el tema del sistema. Todavía no existe selector persistente de tema. |
| Git | git status, git log y git ls-files fallaron: no existe repositorio Git en esta carpeta ni en sus padres. No se inicializó Git. |
| Privacidad | Sin permisos nuevos. Manifest de plantilla con allowBackup=true; reglas XML de ejemplo no excluyen datos de nube. Resolver en Fase 1 antes de almacenar medios personales. |

La [tabla oficial AGP 9.5][S10] requiere Gradle 9.6.0, Build Tools 36.0.0 y JDK mínimo 17, y admite API 37. El entorno cumple esa base y la compilación confirma compatibilidad práctica. No se sustituyeron versiones. Las dependencias declaradas antiguas de Activity/Core/Lifecycle se conservan; no interpretar el catálogo como inventario completo de versiones transitivas resueltas.

### Compilación y pruebas

La terminal inicialmente no tenía JAVA_HOME ni java en PATH, por lo que el primer intento de consultar Gradle falló antes de compilar. Se estableció JAVA_HOME únicamente en el subshell a la instalación JBR de Android Studio. No hubo cambios globales.

Comando ejecutado: ` .\gradlew.bat :app:assembleDebug :app:testDebugUnitTest ` con ese JAVA_HOME.

Resultado real: **BUILD SUCCESSFUL in 30s; 43 actionable tasks: 43 executed; código de salida 0**. La única prueba local encontrada en fuentes es addition_isCorrect (2 + 2 = 4). La tarea unitaria terminó correctamente; no acredita lógica de stickers.

La búsqueda del XML de resultados dentro de app/build fue bloqueada por las políticas de exclusión del IDE. No se eludió esa exclusión ni se afirma un conteo leído del reporte XML. La evidencia de ejecución es el resultado de Gradle y el archivo de prueba inspeccionado. No se ejecutaron instrumentadas, emuladores, release, benchmarks ni pruebas de WhatsApp.

.gitignore ya excluía local.properties, cachés y builds (app/.gitignore cubre app/build). Se amplió para builds de cualquier módulo, Kotlin, configuración local del IDE, secretos, firmas y carpetas locales de medios/respaldos. No sustituye una revisión de archivos antes de publicar. Sin Git no se pudo ejecutar una revisión de diferencias o de archivos rastreados.

## 2. Stickers convencionales

### Contrato y validación

El [README Android oficial][S01] documenta WebP de 512 × 512, fondo transparente, paquetes de un único tipo y entre 3 y 30 stickers. Estáticos: hasta 100 KB; animados: hasta 500 KB, duración total hasta 10 segundos y frames de al menos 8 ms. Icono estático: 96 × 96, hasta 50 KB. Recomienda contorno blanco de 8 px y primer frame representativo.

El README menciona de 1 a 10 paquetes por aplicación: mantener ese perfil conservador para exportación hasta comprobar su comportamiento actual; no trasladarlo a los paquetes locales. image_data_version permite anunciar cambios y animated_sticker_pack distingue animaciones. avoid_cache está obsoleto y se ignora desde WhatsApp 2.25.9.78. [Fuente][S01]

El [validador de referencia][S02] calcula KB como 1024 bytes: límites 102400 / 512000 bytes. Comprueba dimensiones, cantidad, datos del paquete y consistencia de tipo; una animación debe tener más de un frame. Exige de uno a tres emojis por sticker. Hay diferencias entre texto y código: el icono se recomienda a 96 px, pero el validador admite 24–512; el identificador tiene discrepancias menores de longitud y caracteres. Adoptar 96 px y un ID ASCII seguro menor de 128 caracteres. Probar bordes exactos en POC; no copiar permisividad accidental.

Conservar fondo en el editor no obliga a eliminarlo para exportar: propuesta de adaptación mediante lienzo transparente y márgenes, con previsualización. La aceptación de una imagen totalmente opaca deberá comprobarse; no imponer eliminación automática al original.

### Proveedor e intents

El [proveedor de referencia][S03] expone consultas de metadatos globales o por paquete, lista de stickers y acceso binario con AssetFileDescriptor:

- content://&lt;authority&gt;/metadata
- content://&lt;authority&gt;/metadata/&lt;pack_identifier&gt;
- content://&lt;authority&gt;/stickers/&lt;pack_identifier&gt;
- content://&lt;authority&gt;/stickers_asset/&lt;pack_identifier&gt;/&lt;filename&gt;

Publicar únicamente archivos exportados autorizados y validar cada segmento para evitar acceso fuera de ese conjunto. La declaración documentada requiere proveedor enabled/exported con permiso de lectura com.whatsapp.sticker.READ; no abrir acceso de escritura. Implementación futura sobre archivos privados propios, sin servir toda la biblioteca. [Contrato][S01]

La [actividad oficial][S04] usa com.whatsapp.intent.action.ENABLE_STICKER_PACK con sticker_pack_id, sticker_pack_authority y sticker_pack_name. Permite elegir cliente o indicar paquete destino; WhatsApp solicita confirmación. No confundir lanzar el intent con una exportación aceptada.

### Business, consulta y actualizaciones

Los [clientes de referencia][S05] son com.whatsapp y com.whatsapp.w4b. Consultan sus respectivas autoridades com.whatsapp.provider.sticker_whitelist_check y com.whatsapp.w4b.provider.sticker_whitelist_check en is_whitelisted, pasando authority e identifier y leyendo result. Diseñar tres estados: agregado, no agregado y desconocido/error. Añadir visibilidad específica de paquetes/providers cuando se implemente; no QUERY_ALL_PACKAGES.

La consulta solo cubre paquetes proporcionados por nuestra app. No enumera favoritos o paquetes ajenos. Al actualizar, conservar autoridad/ID y publicar snapshot y versión coherentes; comprobar cuándo refresca cada cliente, caché y reducción/borrado de contenido. No garantizar refresco instantáneo.

### Exportación individual

El contrato de paquetes no ofrece alta de un paquete con un solo sticker. Entrada propuesta: seleccionar un paquete compatible que siga siendo válido, o completar una selección de al menos tres elementos. Si supera el máximo, proponer división; nunca inventar stickers de relleno. Compartir una imagen/animación mediante ACTION_SEND puede ser una alternativa de archivo, pero no se da por probado que la registre como sticker ni como favorito. Esto requiere validación separada.

## 3. Importación y detección autorizada

[Scoped Storage][S07] limita el acceso a datos ajenos. Con el target actual no depender de requestLegacyExternalStorage. [SAF][S06] permite seleccionar documentos o un árbol con intervención del usuario; guardar permisos persistibles de lectura si el proveedor los concede. Revalidarlos al abrir y en cada trabajo: revocación, movimiento, desinstalación del proveedor y restauración pueden invalidarlos.

En API 30+ SAF restringe Android/data y Android/obb; tampoco permite elegir ciertas raíces ni Downloads como árbol. **Android/media no equivale a Android/data**: probar el subárbol de medios que el selector del sistema permita conceder. No garantizar que cada fabricante/cliente lo exponga.

Candidatos habituales de descubrimiento, **no rutas oficiales garantizadas ni verificadas en este equipo**:

- Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Stickers
- Android/media/com.whatsapp.w4b/WhatsApp Business/Media/WhatsApp Business Stickers
- Instalaciones antiguas: WhatsApp/Media/WhatsApp Stickers y variantes Business.

Nombres y localización pueden variar; no construir accesos forzados desde estas cadenas. Usar URI elegida y enumeración de documentos. Si la carpeta no aparece o no se concede, ofrecer selección individual/múltiple y copia manual a un directorio accesible.

| Android | Estrategia y restricción |
| --- | --- |
| 10 / API 29 | SAF disponible; no depender del almacenamiento legado aunque algunos equipos lo permitan. |
| 11–12 / API 30–32 | Scoped Storage obligatorio con target actual; restricciones de árboles anteriores. Comprobar permisos URI tras reinicio. |
| 13+ / API 33+ | SAF sigue siendo la base sin permisos amplios de medios. Notificaciones requieren tratar autorización cuando corresponda; rechazo no impide importación manual. |
| 14–17 / API 34–37 | Validar selector, accesos y ejecución diferida en versiones recientes y equipos reales; no extrapolar resultados de API 29. |

Detección propuesta: registrar documento/URI, tamaño y modificación como indicios; copiar a staging solo archivos estables, verificar contenido real y SHA-256 en streaming, presentar candidatos nuevos y pedir selección antes de incorporar. La fecha y el nombre no prueban identidad. Reintentar archivos parcialmente escritos; no notificarlos repetidamente. Calcular hash final aunque los metadatos parezcan iguales si se detecta una modificación. No eliminar ni modificar origen.

[WorkManager][S08] permite trabajo persistente periódico, mínimo 15 minutos; es diferible por restricciones, Doze y decisiones del sistema. No garantiza exactitud ni detección inmediata. Propuesta: trabajo único periódico y revisión al abrir, lotes acotados y cancelables; sin servicios permanentes ni permiso de almacenamiento total. No basar el diseño en FileObserver sobre rutas SAF.

Favoritos, relaciones con chats y paquetes internos no se reconstruyen de una carpeta de WebP. Solo importar archivos visibles; metadatos propios de nuestra biblioteca se crean localmente. No acceder a DB privadas, root, accesibilidad ni sesiones vinculadas para recuperar esa información.

## 4. Stickers sonoros — resultado prioritario

**Oficial documentado:** en el [issue #1163][S09], un colaborador respondió el 2026-11-24 que la API todavía no está disponible para stickers de terceros y que publicarán requisitos cuando esté lista. Consultado el 2026-12-04. La existencia de una función dentro del cliente no implica un contrato para esta app.

**Formato:** no hay codec, contenedor, tamaño, asociación de audio ni endpoints de proveedor oficialmente definidos para este flujo externo en las fuentes revisadas. [WebP RIFF][S11] especifica imagen, alpha, animación y metadatos; no una pista de audio estándar. Sus chunks desconocidos no prueban que WhatsApp reproduzca sonido incrustado.

**Experimental:** el [bot coelhobugado][S12] (MIT) describe WebP y audio Ogg/Opus separados asociados en un mensaje de protocolo reconstruido. Usa Baileys, FFmpeg y un dispositivo vinculado. Su afirmación de tamaños/compatibilidad no modifica los límites oficiales del contrato de paquetes. No fue ejecutado ni verificado. La [extensión sound-sticker-maker][S13] (MIT declarada) depende de WhatsApp Web y sus mecanismos internos; tampoco constituye una integración Android oficial.

**Hipótesis pendientes:** que el cliente comparta conjuntamente imagen y audio mediante una URI accesible, o deje una asociación recuperable en almacenamiento autorizado. Un .webp recibido aislado no permite deducir ni reconstruir el audio ausente. Encontrar un .opus cerca tampoco demuestra asociación.

**No soportado para este alcance:** exportar/actualizar paquetes sonoros mediante el ContentProvider convencional o recuperar sonido y relaciones de mensajes privados sin contrato documentado. No existe evidencia suficiente para prometerlo.

**Viabilidad local:** sí se puede diseñar una composición visual + audio + receta de sincronización en almacenamiento privado y respaldarla. Esto no exige servidor ni sesión externa. Compartir un video renderizado con sonido sería una alternativa multimedia futura, claramente identificada como video, no sticker sonoro integrado.

Los experimentos tienen riesgos de rotura de protocolo, exposición de sesiones/datos, diferencias entre clientes y posibles restricciones de cuenta. No se instalaron ni se propone incorporarlos como solución. Con las restricciones de Android local, sin root ni sesiones externas, la integración sonora queda **bloqueada por API oficial pendiente**, no por falta de un reproductor de audio.

## 5. Matriz de viabilidad de WhatsApp

“Documentado” no significa “probado por este proyecto”.

| Función | Evidencia / estado | Decisión |
| --- | --- | --- |
| Paquetes estáticos | Contrato oficial [S01–S04]. | Viable; verificar POC-01. |
| Paquetes animados | Contrato oficial y validador [S01–S02]. | Viable condicionado al pipeline, POC-02. |
| Business | Referencia explícita en muestra [S04–S05]. | Probar por separado, sin asumir paridad de todas las versiones. |
| Exportación individual directa | No demostrada por contrato de paquetes. | Selección de paquete válido; compartir archivo como alternativa diferenciada. |
| Estado de paquetes propios | Consulta oficial [S05]. | Viable con estado desconocido. |
| Actualizar propios | Versionado documentado [S01]. | POC de caché/refresco; sin garantía inmediata. |
| Importación manual | SAF [S06]. | Viable si archivo seleccionado es accesible/decodificable. |
| Detectar nuevos | Acceso a árbol y trabajo diferido [S06–S08]. | Condicional; POC-03 por equipo y versión. |
| Favoritos/paquetes ajenos | Sin API en contrato revisado. | Fuera de acceso; no prometer reconstrucción. |
| Sonido en biblioteca propia | Diseño local, independiente del transporte. | Viable en Fase 6. |
| Importar sonido recibido | Sin asociación pública verificada. | Pendiente; archivo visual solo no basta. |
| Exportar sticker sonoro | API externa pendiente [S09]. | No soportado actualmente por vía oficial. |

## 6. Evaluación tecnológica

Son recomendaciones de incorporación gradual, no instalaciones. Confirmar minSdk, versiones transitivas, compatibilidad con Kotlin/AGP y avisos de cada artefacto elegido al incorporarlo. El registro [AndroidX][S14] permite distinguir estable de preview; no actualizar solo por ser más reciente.

| Tecnología | Evaluación, licencia y necesidad | Fase |
| --- | --- | --- |
| Kotlin | Mantener 2.2.10 funcional. Apache-2.0 [S15]; adecuado para dominio y UI. | Ya presente / 1 |
| Compose / Material 3 | Mantener configuración actual. AndroidX Apache-2.0 [S16]; UI declarativa y tema. | Ya presentes / 1 |
| Coroutines / Flow | Apache-2.0 [S17], concurrencia estructurada y estado. Declarar dependencias directas cuando se usen, sin depender accidentalmente de transitivas. | 1 |
| DataStore | AndroidX Apache-2.0; preferencias de tema y opciones, no biblioteca relacional. | 1 |
| Navigation Compose | AndroidX Apache-2.0; suficiente para el flujo previsto, no migrar a otra navegación sin necesidad. Elegir versión estable compatible. | 1 |
| Hilt | Dagger Apache-2.0 [S18]; útil con repositorios/ViewModels/workers, pero añade generación y compatibilidad de compilador. Empezar con inyección por constructor si el grafo es pequeño; incorporar solo si simplifica. | 1–2, condicional |
| Room | AndroidX Apache-2.0; relaciones, búsquedas, transacciones y migraciones locales. Sin implementación en Fase 0. Verificar KSP/AGP al elegir versión. | 2 |
| SAF | API Android; sin biblioteca de pago ni permiso total. Importación y ZIP. Acceso sujeto al proveedor elegido. | 2–3 / 7 |
| ContentProvider | API Android; contrato de exportación. Aislar snapshots con lectura controlada. No sirve para acceder libremente a otras apps. | POC-01 / 3 |
| WorkManager | AndroidX Apache-2.0; revisiones diferidas y purga, sin reloj exacto. | 3 / 7 |
| ImageDecoder | API de plataforma desde 28 [S19], compatible con mínimo 29; imágenes y AnimatedImageDrawable. No proporciona por sí solo un codificador WebP animado ni una API completa de extracción de frames. | 2 / 4–5 |
| Media3 | AndroidX Apache-2.0; reproducción/edición AV. Transformer depende de codecs del dispositivo y no es un codificador WebP animado; GIF por cargador predeterminado se trata como frame único [S20]. | 5–6; 2 si se necesita audio de biblioteca antes |
| libwebp | Codificador/decodificador nativo [S21], licencia BSD con avisos [S22]. Candidato a animación, no dependencia inicial. Evaluar JNI, mantenimiento, ABIs, páginas de memoria de 16 KB y costo de APK en POC-02. | POC-02 / 5; 4 solo si encoder Android no basta |
| ML Kit Subject Segmentation | Procesamiento local, pero beta y descarga mediante Play services [S23]. No elegir como garantía de funcionamiento sin conexión desde primer uso. SDK/modelo sujetos a términos Google [S25], no asumir Apache. | Evaluar en 4 |
| ML Kit Selfie Segmentation | Modelo incluido, API 23+, beta [S24]; útil para personas, no solución general de objetos. Evaluar calidad y términos, sin compromiso previo. | Evaluar en 4 |
| Modelo local alternativo | Evaluar runtime y modelo redistribuible incluido. MediaPipe tiene código Apache-2.0 [S26], lo que no determina la licencia de todos los modelos. Guía Android no recuperada en esta consulta; elección y minSdk pendientes. | 4, previo ensayo |

Descartados como base: procesamiento multimedia remoto, bots/Baileys, sesiones WhatsApp Web y almacenamiento total. FFmpeg no se incorpora por defecto: la necesidad, distribución mantenida y licencia según compilación deben justificarse antes de añadir un binario grande. No descartar libwebp por existir ImageDecoder: resuelven responsabilidades distintas.

## 7. Pruebas de concepto propuestas (no ejecutadas)

### POC-01 — Paquete estático

- **Objetivo:** demostrar proveedor, confirmación, alta, consulta y actualización en ambos clientes.
- **Requisitos/dependencias:** aprobación de Fase 3, app base, tres WebP legales distintos y validados, icono, dispositivo con clientes oficiales y perfil de validación. Sin Room obligatoria para el ensayo aislado.
- **Procedimiento:** preparar fixtures; implementar proveedor mínimo de solo lectura e intent; registrar versiones; agregar manualmente a Consumer y Business; consultar estado; modificar snapshot y versión conservando ID; comprobar refresco después de cerrar/abrir cliente.
- **Aceptación:** tres stickers visibles y enviables en cada cliente, sin conversión a imagen; consulta coherente o error explícito; actualización observada y su latencia registrada. Si un cliente falla, documentar aceptación parcial, no anunciar compatibilidad completa.
- **Riesgos:** caché, paquete ya agregado, visibilidad, permisos del proveedor, diferencias de versión, límite global de paquetes.
- **Pruebas manuales:** cancelar confirmación, cliente ausente, ambos instalados, restauración del acceso al proveedor y actualización.
- **Automatizables:** 2/3/30/31 elementos, tamaños límite y +1 byte, dimensiones inválidas, rutas maliciosas, esquema de cursor y apertura de solo archivos publicados. La confirmación del cliente sigue siendo una prueba real.

### POC-02 — Conversión y exportación animada

- **Objetivo:** probar GIF y video a WebP animado compatible con presupuesto de calidad, tiempo y memoria.
- **Requisitos/dependencias:** POC-01, fixtures locales con licencia, extractor de frames y codificador candidato; no asumir que Media3 completa toda la conversión.
- **Procedimiento:** GIF con transparencia y disposiciones de frames distintas y video corto; recortar, escalar y codificar; inspeccionar dimensiones, bytes, frames, tiempos y alpha; crear paquete exclusivamente animado; agregar a ambos clientes.
- **Aceptación:** dentro del perfil oficial, más de un frame, reproducción sin saltos indebidos ni pérdida de transparencia; aceptación real en ambos clientes; registrar memoria máxima, duración y dispositivo antes de aprobar pipeline.
- **Riesgos:** agotamiento de memoria, codecs no disponibles, frames GIF mal compuestos, HDR/orientación, desajuste temporal, degradación por compresión, compatibilidad de binarios nativos.
- **Pruebas manuales:** movimiento alto, bordes transparentes, primer/último frame, cancelación y app en segundo plano.
- **Automatizables:** inspección de encabezados y demux, frame de 7/8 ms, duración 10000/10001 ms, tamaño máximo/+1, estático marcado animado y mezcla de tipos. No afirmar calidad perceptual por hash.

### POC-03 — Importación desde árbol autorizado

- **Objetivo:** comprobar descubrimiento y copia de nuevos medios sin alterar origen.
- **Requisitos/dependencias:** aprobación de Fase 3, SAF, hashing, almacenamiento privado, fixtures y dispositivos API 29, 30+ y reciente; incluir al menos dos proveedores/fabricantes cuando sea posible.
- **Procedimiento:** seleccionar carpeta visible; persistir lectura; listar/capturar estado; añadir archivo nuevo desde origen; revisar al abrir y con trabajo periódico; mostrar candidatos; importar seleccionados; repetir, reiniciar dispositivo y revocar permiso.
- **Aceptación:** copia privada idéntica, SHA-256 coincidente y sin duplicados al repetir; origen intacto; permiso persistente cuando se concede; revocación comprensible y alternativa manual. Registrar retraso real del trabajo, sin SLA.
- **Riesgos:** Android/media no expuesto, .nomedia, archivos parciales, reloj inexacto, OEM, cierre forzado, enumeraciones costosas y nombres Business variables.
- **Pruebas manuales:** carpeta real de ambos clientes cuando accesible, denegar acceso/notificación, mover árbol y repetir tras reinicio.
- **Automatizables:** proveedor de documentos de prueba, metadatos cambiantes, contenido igual con otro nombre, archivos corruptos, hash streaming, trabajador idempotente y sin operaciones de borrado/escritura en origen.

### POC-04 — Investigación experimental de sonido

- **Objetivo:** determinar si aparece una vía oficial local para audio y si un recibido puede recuperarse mediante acceso autorizado; un resultado negativo es válido.
- **Requisitos/dependencias:** aprobación específica antes de ejecutar, documentación oficial actualizada, muestras propias/consentidas, dispositivo real y versiones registradas. No bots, root, servidores, extensiones ni vinculación de cuentas.
- **Procedimiento:** volver a revisar contrato e issue; observar función del cliente oficial si está disponible; seleccionar únicamente archivos que el usuario pueda compartir o conceder; inspeccionar contenedores y presencia de pistas/relaciones públicas. Si surge API oficial, ensayar su contrato. Si no surge, detener ensayo de transporte y registrar bloqueo.
- **Aceptación:** evidencia reproducible y documentada de exportación/importación por contrato oficial, o conclusión explícita de no viabilidad bajo restricciones. No aceptar un video enviado como prueba de sticker sonoro.
- **Riesgos:** despliegue gradual, ausencia de muestras, formato privado, pérdida de audio al compartir y falsas asociaciones entre archivos.
- **Pruebas manuales:** comportamiento de recepción/reproducción y archivos visibles, sin inspeccionar DB privada.
- **Automatizables:** clasificador de contenedor, composición local audio/imagen, validación de referencias, sincronización y respaldo con fixtures; no pueden validar un transporte inexistente.
- **Bloqueo actual:** API externa sonora pendiente. No comprometer formato ni dependencias hasta resolverlo.

## 8. Registro de fuentes

Todas consultadas el **2026-12-04**, excepto la primera lectura de S00/S01 iniciada el 2026-12-03. Fuentes de repositorios oficiales son evidencia del contrato/muestra publicada; los proyectos experimentales son evidencia de sus propias afirmaciones, no certificación de WhatsApp. No se copió código externo.

| ID | Fuente y uso |
| --- | --- |
| S00 | [WhatsApp/stickers](https://github.com/WhatsApp/stickers): repositorio inicial, muestra BSD. |
| S01 | [README Android][S01]: requisitos y contrato. |
| S02 | [StickerPackValidator.java][S02]: constantes, bytes y comprobaciones. |
| S03 | [StickerContentProvider.java][S03]: rutas, columnas y descriptores. |
| S04 | [AddStickerPackActivity.java][S04]: intent y selección de cliente. |
| S05 | [WhitelistCheck.java][S05]: paquetes, autoridades y consulta. |
| S06 | [Android SAF][S06]: selección, restricciones y persistencia. También recuperada en la base documental oficial del IDE. |
| S07 | [Almacenamiento Android 11][S07]: Scoped Storage. |
| S08 | [Work requests][S08]: periodicidad y restricciones. |
| S09 | [Issue oficial #1163][S09]: respuesta del colaborador del 24/11/2026. |
| S10 | [AGP 9.5][S10]: compatibilidad y revisión 9.5.3. |
| S11 | [WebP RIFF][S11]: contenedor sin pista sonora estándar. |
| S12 | [Bot experimental][S12]: lectura documental, no ejecutado. |
| S13 | [Extensión experimental][S13]: lectura de repositorio, no ejecutada. |
| S14 | [Versiones AndroidX][S14]: estabilidad. |
| S15 | [Kotlin FAQ][S15]: mantenimiento y licencia. |
| S16 | [Licencia AndroidX][S16]: Apache-2.0; revisar avisos por artefacto. |
| S17 | [Licencia Coroutines][S17]. |
| S18 | [Licencia Dagger/Hilt][S18]. |
| S19 | [ImageDecoder][S19]: API de plataforma. |
| S20 | [Formatos Transformer][S20]: capacidades y límites. |
| S21 | [API libwebp][S21]: codificación y decodificación. |
| S22 | [Licencia libwebp][S22]. |
| S23 | [Subject Segmentation][S23]: beta y modelo descargado. |
| S24 | [Selfie Segmentation][S24]: beta y modelo incluido. |
| S25 | [Términos ML Kit][S25]: condiciones del SDK/modelos. |
| S26 | [Licencia MediaPipe][S26]: licencia del código, no certifica modelos. |

Páginas no recuperadas: guía de migración Kotlin incorporado y guía Android Image Segmenter de MediaPipe. No se usaron para confirmar capacidades. Reconsultar esta última antes de seleccionar runtime/modelo. Kotlin incorporado se identificó por configuración del proyecto y resolución real, con contexto de las [notas AGP 9.0](https://developer.android.com/build/releases/agp-9-0-0-release-notes).

## 9. Incertidumbres y siguiente decisión

Pendientes de evidencia: comportamiento de clientes reales y caché; límite actual de paquetes exportados por app; acceso a carpetas por OEM; audio recibido y asociación autorizada; publicación de API sonora; modelo de segmentación general con licencia y operación completamente local; calidad/costo del pipeline nativo.

La base compila, pero no acredita integración externa, rendimiento ni funcionamiento API 29 en dispositivo. Revisar documentación y aprobar Fase 1; las POC se ejecutarán en sus fases autorizadas. No se avanzó a Fase 1.

[S01]: https://raw.githubusercontent.com/WhatsApp/stickers/main/Android/README.md
[S02]: https://raw.githubusercontent.com/WhatsApp/stickers/main/Android/app/src/main/java/com/example/samplestickerapp/StickerPackValidator.java
[S03]: https://raw.githubusercontent.com/WhatsApp/stickers/main/Android/app/src/main/java/com/example/samplestickerapp/StickerContentProvider.java
[S04]: https://raw.githubusercontent.com/WhatsApp/stickers/main/Android/app/src/main/java/com/example/samplestickerapp/AddStickerPackActivity.java
[S05]: https://raw.githubusercontent.com/WhatsApp/stickers/main/Android/app/src/main/java/com/example/samplestickerapp/WhitelistCheck.java
[S06]: https://developer.android.com/training/data-storage/shared/documents-files
[S07]: https://developer.android.com/about/versions/11/privacy/storage
[S08]: https://developer.android.com/develop/background-work/background-tasks/persistent/getting-started/define-work
[S09]: https://github.com/WhatsApp/stickers/issues/1163
[S10]: https://developer.android.com/build/releases/agp-9-5-0-release-notes
[S11]: https://developers.google.com/speed/webp/docs/riff_container
[S12]: https://github.com/coelhobugado/whatsapp-figurinhas-com-som
[S13]: https://github.com/haythamasalama/sound-sticker-maker
[S14]: https://developer.android.com/jetpack/androidx/versions
[S15]: https://kotlinlang.org/docs/faq.html
[S16]: https://github.com/androidx/androidx/blob/androidx-main/LICENSE.txt
[S17]: https://github.com/Kotlin/kotlinx.coroutines/blob/master/LICENSE.txt
[S18]: https://github.com/google/dagger/blob/master/LICENSE.txt
[S19]: https://developer.android.com/reference/android/graphics/ImageDecoder
[S20]: https://developer.android.com/media/media3/transformer/supported-formats
[S21]: https://developers.google.com/speed/webp/docs/api
[S22]: https://chromium.googlesource.com/webm/libwebp/+/refs/heads/main/COPYING
[S23]: https://developers.google.com/ml-kit/vision/subject-segmentation/android
[S24]: https://developers.google.com/ml-kit/vision/selfie-segmentation/android
[S25]: https://developers.google.com/ml-kit/terms
[S26]: https://github.com/google-ai-edge/mediapipe/blob/master/LICENSE
