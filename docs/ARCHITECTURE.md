# Arquitectura

## Fase 7C — Inventario y caché coordinada

StorageRepository recibe RoomLibraryRepository/LibraryDatabase/CacheSessions por constructor. StorageViewModel separa consulta rápida, comprobación profunda, plan/confirmación/limpieza y reparación. UI de Ajustes con Material3 reutiliza StickerTile/StickerDialog silenciosos y Papelera, sin segunda Biblioteca. Root categoriza solo noBackup/files/cache/codeCache/databases/shared_prefs propios; no APK ni almacenamiento externo.

StorageFiles recorre sin seguir enlaces, con límite50000 entradas/profundidad40, deduplica identidad física (fileKey o ruta canónica), mide File.length/atributos y marca análisis incompleto. Tamaño lógico suma visual/audio por identidad activa; no se confunde con archivos únicos. Pendientes/papelera son subconjuntos, no categorías aditivas. Dao añade solo lecturas paginadas200/top100; Room7/esquema/cadena sin migración.

storageAudit se coordina con mediaLock de7A. Rápido consulta existencia/tamaño, profundo compara hashes por bloques; referencias no resueltas se conservan. LibraryMediaAudit/snapshots/recuperación determinan incertidumbre; no se marcan nuevos huérfanos para borrar. Guardar/editar/importar y reclamación de originales mantienen el diario y punto de inicio seguro originales. Reparación se extrae a helper existente con parámetro de alcance; trash mantiene restricción anterior y almacenamiento permite cualquier sticker referenciante, siempre hash/tamaño exactos y ruta canónica, conservando bytes dañados en recovery. No reparación de snapshots.

CacheSessions aísla los outputs de EditorRepository y la revisión SharedImports en cache/storage-sessions/<procesoUUID>/editor|shared. Borradores durables se publican antes de referenciar recursos; ningún borrador/Room/intent de recuperación guarda esas rutas temporales. Proceso actual nunca se limpia; namespaces desconocidos/legacy/inspecciones/laboratorios permanecen protegidos. App mantiene un proceso; todos los componentes existentes comparten esa instancia. Si se introduce multiproceso en otra fase será necesario un protocolo de leases entre procesos antes de habilitar esta política.

LocalImageLoader comparte mutex con planificación/limpieza de miniaturas, decodifica antes de liberar su lector y no recicla bitmaps en uso al vaciar LRU. Limpieza usa plan capturado, allowlist y revalidación individual, sin deleteRecursively ni limpieza por antigüedad. Solo elimina miniaturas regenerables y sesiones finalizadas demostrables. El resto sigue el régimen7A. Trabajo de Papelera/WorkManager intacto, sin nuevo periódico, permiso o dependencia. Informe PHASE_7C_VALIDATION.md; apartados siguientes históricos.


## Fase 7A — Papelera y reclamación conservadora

Room7 amplía StickerEntity con deletedAt/trashGeneration e índice y MediaAsset con pendingDeleteAt/pendingDeleteReason. MIGRATION_6_7 preserva cadena y esquemas1–6; NULL significa activo. DAO y LibraryFilter excluyen eliminados de Biblioteca y nuevos paquetes; joins se conservan pero no se muestran. Restauración verifica tamaño/hash de ambos recursos y conserva identidad/relaciones vigentes. Deshacer valida generación. Conflictos de reimportación viajan por el repositorio existente hacia revisión explícita de Papelera, también en Compartir/candidatos.

RoomLibraryRepository serializa operaciones de medios con mediaLock. Borrado definitivo usa transacción/CAS para quitar identidad y marcar assets sin referencias visualId/audioId, incluidos otros eliminados. No presume transacción conjunta con disco. La reclamación física solo ocurre durante inicialización del singleton, antes de exponer Library/File: protege lectores y estados de historial que usan File sin leases. Revalida refs y exportaciones; LibraryMediaAudit inspecciona borradores/previous/descartados/recuperación de forma acotada. Incertidumbre, corrupción o referencias históricas desconocidas retienen bytes con motivo. Solo originals/hash canónico marcado con tamaño/hash esperado puede borrarse; desaparición tras unlink es reintentable. Sin purgas generales. Snapshots/directorios ajenos nunca se tocan.

Papelera reutiliza StickerTile silencioso, Material3, ViewModel y navegación de Ajustes. Expiración30d con reloj inyectable se revisa en apertura y trabajo periódico único24h KEEP mediante WorkerFactory existente; trabajos de sincronización intactos. Si un recurso está dañado, expiración automática conserva metadata para reparar o eliminar por decisión explícita. ExportRepository solo añade comprobación de selección activa inicial/en commit al preparar nuevos paquetes; snapshots y su administración siguen independientes. Motores, proveedor, permisos, dependencias y formatos de borradores1–5 conservados. Detalle, límites y pruebas en PHASE_7A_VALIDATION.md.

Los apartados anteriores por número de fase se conservan a continuación como historia.

## Fase 6C.4 — Fuentes accesibles y recepción compartida

AccessibleDocuments compone SafDocuments e IndexedDocuments detrás del DocumentSource existente. IndexedSources acepta únicamente dos descriptores exactos por cliente; no representan concesiones. MediaStore usa Images por volumen, RELATIVE_PATH exacto y parámetros vinculados. Sin DATA ni exploración recursiva. SourceLinkAccess conserva prioridad de fuente/grants previos y diferencia cliente instalado de acceso. Contextual images: API29–32 READ_EXTERNAL_STORAGE acotado por maxSdk32,33 READ_MEDIA_IMAGES,34+ selección parcial explícita. La UI ofrece permiso solo al pulsar; los accesos parciales no habilitan periodicidad.

RoomSyncRepository mantiene fuente/candidatos/checkpoint antes de validar reemplazo. Fuentes indexadas usan el URI existente y no se pasan a normalización/liberación SAF. persisted describe acceso reutilizable según estrategia, no una concesión URI ficticia. La comprobación de concesiones compartidas de POC-03 excluye descriptores indexados. Room6/esquemas/cadena intactos; ninguna migración.

ShareImportActivity es un receptor exportado de SEND/MULTIPLE, con MIME limitado y lectura de URI comprobada. SharedIntents rechaza intents anidados, file/HTTP, autoridades propias, fragmentos y extras incorrectos. No redirige intents externos. SharedImports por constructor copia por bloques a su revisión privada, valida contenido real y publica únicamente por confirmación mediante LibraryRepository. Límite30 archivos/256MiB individual/512MiB total; copias de Biblioteca y fuentes limitadas también a256MiB. core copyAndHash conserva streaming y ahora admite límite opcional, sin cargar todos los bytes.

SharedImportViewModel separa recepción, selección y guardado. Miniaturas de imagen/MP4 son silenciosas; editar usa EditorRepository/DraftFiles existentes. Un audio y visual solo se vinculan con Editar juntos o elegir explícitamente imagen para audio. Pistas ambiguas se resuelven desde Sonido, sin heurísticas por nombre/tiempo. Borrador publicado antes del handoff interno de proceso a MainActivity; no se acepta un ID privado desde extras externos. Warm intents se validan igual y quedan pendientes hasta otra confirmación; trabajo y borradores anteriores no se reemplazan al recibir.

Candidatos/ContentRow/PrivateMediaStore y SHA256 permanecen únicos. SourceScanner conserva lotes25, checkpoints/TTL24h/forzado, trabajo serial y error recuperable; agrega diagnósticos tipados y manejo de falta de memoria. WorkManager/clases/nombres/WorkerFactory/avisos y opciones se reutilizan sin nuevas vigilancias. Detección nunca importa sola; permisos revocados conservan Biblioteca. Notificaciones agrupadas privadas e inmutables intactas. Sin servicios, nuevos source sets o dependencias.

La ausencia de filas indexadas no demuestra ausencia de stickers: .nomedia, indexación y permisos parciales se explican en UI. El contrato de exportación WhatsApp no describe una API para importar favoritos/paquetes privados ni la relación sonora recibida; no se inventa. StickerAccess solo enumera clientes/estrategias/etapas/cifras/bools, sin URI/nombres/contenido. Proveedor de producción, snapshots, audio/segmentación y exportaciones anteriores conservados. Informe PHASE_6C4_VALIDATION.md; los apartados siguientes conservan historia.

## Fase 6C.3 — Auditoría de exportaciones

30/12: MediaProgress/MediaStage son datos transitorios compartidos, no recetas persistidas. AnimationProgress conserva argumentos anteriores y añade etapa; ExportProgress conserva contadores/miembro y añade detalleMediaProgress. Repositorios propagan cuadros/muestras y notifican validación/guardado sin totales ficticios; ViewModels reinician al comenzar. MediaProcessingDialogM3 bloquea fuera/Atrás y muestra fracción de etapa o indeterminado más tiempo monotónico, con cancelación explícita exceptoSAVING. Integrado en editor/sonido/exportación/administrador; grabación sigue accesible. Motor/recetas/snapshots no dependen deComposable.

Exportación simple decodifica512px; callbacks/crops personalizados yLOCAL mantienen1024 para conservar detalle/coordenadas de máscaras. AudioEngine no reescribePCM con gananciaunidad y puede omitir waveform solo cuando no se consume (guardar/exportar); edición/previsualización siguen con waveform real. No cambia política temporal, codec, EOS, validación o persistencia. Sin concurrencia nueva entre codecs ni cachés grandes.

DesdeLogcat23:01EOS, AudioEncoder finaliza únicamente el temporalOpus recién creado tras codecEOS/muxerRelease. SoundContainer.finishNativeOpus hace dos pasadas: validación completa del contenedor nativo antes de escribir y corrección acotada de cabeceras/granules/EOS/CRC. Granules derivados deTOC48kHz, preSkip y cantidadPCM original; payload inmutable. No es reparación de importados ni snapshots; opus público sigue estricto y AudioEngine vuelve a inspeccionar/decodificar completo. Fallo/cancelación descarta temporal y mantiene fallbackAAC. Progreso/diagnóstico solo enums/cifras, sin Binder. AAC/contrato/proveedor no cambian. Evaluación independientehost de PCM idéntico no acredita Android/WhatsApp.

Selección y división conservan orden y tipos STATIC/ANIMATED, con sonido opcional. Desde aclaración29/12, MIN_MEMBERS=1 permite intentos1/2 sin relleno por solicitud explícita, aun cuando README oficial documenta mínimo3; aviso contextual y aceptación externa pendiente. Máximo30 y homogeneidad/identidad lógica se conservan. El tope10 publicados se mantiene: su retirada inicial fue revertida al aclarar el usuario que se refería a miembros. ExportProfile.candidates restringe sourcePack a memberships ordenadas y válidas; pantalla y preparación usan esa misma lista, sin fallback a Biblioteca si está vacía. Selección independiente conserva Biblioteca. Roomv6/snapshots/identidades/versionado no cambian.

SoundContainer.OpusFailure identifica check y página sin alterar condiciones de CRC/EOS/cabeceras. AudioEngine distingue container/inspect/track/duration/decode y emite solo enums/cifras propias; diagnóstico debug, sin rutas/datos privados. Fallo estructural se traduce CORRUPT, sin cambiar encoder ni omitir decodificación.

AnimationEncodingPolicy centraliza intentos acotados: lossless API30+, calidades90/80/70 conservando la planificación temporal, después60/50 con agrupación50/84ms existente sin variar duración total. API29 omite enumlossless. Agotar tamaño conserva TOO_LARGE y no se etiqueta como duración. AnimatedExportConverter inspecciona/copias compatibles solo tras validar contenedor y decodificar todos los frames/alfa; conversión añade margen transparente sin segmentar, luego se valida salida. Icono se genera estáticoPNG96² y sus errores se identifican separadamente; prepare/update/restore conservan posición/causa del miembro.

ExportDiagnostic solo admite enums, bool y cifras; ExportDiagnostics habilita Logcat StickerExport únicamente FLAG_DEBUGGABLE. Etapas selección/preparación/miembro/inspección/conversión/validación/icono/publicación/consulta-apertura del proveedor/intent/retorno/estado/cancelación/error. No nombres, bytes multimedia, rutas, URI, identificadores o errores externos crudos. Repositorio y proveedor siguen sin convertir dentro de Binder.

Reconsulta oficial15/12/2026: sonido nuevo <=256KiB (262144bytes),10s; límite anterior1000000 conservado solo para lectura/integridad de recursos históricos. SoundExportPolicy.metadata(historical=true) permite exclusivamente validación de referencias históricas acotadas; SoundExportConverter revalida publicados históricos con perfil local de decodificación más metadata histórica10s/nombre/MIME/hash. Nuevas preparaciones/publicaciones siempre validan el perfil oficial actual. No se borran/reescriben snapshots, ni se ocultan históricos por un cambio de techo. Restaurar/volver a publicar debe cumplir el perfil actual y puede requerir nueva preparación; se informa SOUND_SIZE. Controles de rutas/allowlist/hash/solo lectura intactos.

ExportResultPolicy separa RETURNED/CANCELLED/REJECTED/LAUNCH_ERROR. Desde19/12 validation_error se lee comoString no nulo conforme a muestra oficial; no basta hasExtra. ExportClientErrorClassifier inspecciona un prefijo acotado y produce enum seguro, sin registrar texto/nombres/rutas ni mostrar stacktrace. RETURN incluye categoría y resultCodeActivity real. PROVIDER_OPENED se emite tras comprobarhash/abrirPFD con recurso/índice/formato/duración/tamaño; no equivale a lectura completa/decodificación del cliente. FAILURE registra el recurso si falla apertura/integridad. Resultado y consulta por cliente siguen independientes: retorno/ADDED no prueban playback ni versión cargada. Reintentar preparación conserva el modo de sonido previamente elegido; edición del miembro fallido disponible desde su mensaje. Informe PHASE_6C3_VALIDATION.md; ninguna compatibilidad física nueva acreditada.

AudioEngine.validate para nuevas salidas AAC/WHATSAPP comprueba además la duración con MediaMetadataRetriever (>0 y <=10000ms), fuera deMain y con liberaciónfinally, como la muestra oficial. Mantiene validación estructural/editlists y decodificación completa; no impone igualdad entre lectores ni afecta lecturaLOCAL/histórica. SoundExportPolicy conserva ordenOpus→AAC y notifica fallo tipado sin capturar cancelación. SOUND_REUSE/ATTEMPT/ATTEMPT_FAILED/READY y SOUND_ENGINE separan reutilización, intento y fallo real; solo debug, sin texto externo ni datos privados. No conversión enBinder ni cambios al encoder.

## Fase 6C.2 — Motor de fondo compartido y máscaras temporales

U2NetCpu y U2NetMath pasan a feature/editor/segmentation en main; los nombres anteriores de debug son alias, no otro motor. BackgroundExperimentViewModel y sus controles siguen debug. LiteRT 2.1.0 CPU conserva versión y API CompiledModel, dos hilos nativos y un dispatcher serial para crear, ejecutar, leer y cerrar buffers/modelo. Una sesión por operación y buffers reutilizados para todos sus fotogramas. Modelo único generado para ambas variantes, validado por tamaño/SHA-256. No hay descargas al teléfono. Disponibilidad preliminar: proceso de 64 bits arm64-v8a/x86_64; LinkageError/OOM/inferencia fallida son errores recuperables, no cierres. Esta detección no acredita ejecución física.

BackgroundProcessor verifica el original privado; estático genera SoftMask, animado inspecciona el fragmento y ejecuta inferencia fresca por cada SourceFrame seleccionado. Máximo120 fotogramas y16MiB de recursos de máscaras por manifiesto; no cambia FPS, velocidad o selección para ajustarlos. FrameReader es secuencial y puede decodificar un prefijo necesario para componer GIF/WebP, pero solo se infiere sobre el fragmento. No hay propagación, máscara fija ni suavizado entre escenas. La calidad temporal continúa experimental.

TemporalMasks conserva hash del original, índices e intervalos originales en microsegundos y EditMaskRef por fotograma. Rechaza huecos, solapamientos, hashes/dimensiones inválidos y recursos fuera de presupuesto. El repositorio verifica la correspondencia con la línea temporal original y mantiene como máximo un manifiesto cacheado. EditorRenderer aplica alfa suave multiplicando transparencia previa sobre el original antes de capas; la salida usa renderTimedFrame y la previsualización el mismo reloj fuente. Recorte espacial/giro/volteos/texto/borde/velocidad reutilizan máscaras. Extender la selección fuera de cobertura exige aceptar continuar con fondo original o cancelar conservando el trabajo. No se reejecuta inferencia al guardar.

BackgroundRemovalViewModel guarda candidato separado de la receta aplicada, token de generación y revisión. Comparar/Aplicar/Cancelar y preview explícita se integran al editor existente; ON_STOP/salida cancelan y descartan resultados obsoletos. Deshacer/rehacer conserva AnimatedEdit/SoundEdit en el historial conjunto. Borrar/Restaurar siguen estáticos; no se simula seguimiento manual animado. Referencias inmutables publicadas durante una cancelación pueden permanecer sin referenciar: no se purgan recursos que otro estado o respaldo pueda necesitar.

DraftCodec v5 encapsula un borrador v1–v4 y la referencia temporal opcional. Sin máscaras temporales sigue escribiendo versiones anteriores según contenido. DraftFiles es el único almacén: máscaras y manifiestos por hash, temporales propios, sincronización/publicación y verificación antes de recipe.bin; previous.bin válido se conserva. Lectura verifica original/manifiesto/todas las máscaras; corrupción permite recuperar respaldo válido. No cambia Roomv6, su cadena ni esquemas.

Sonido, Biblioteca, conversores y contrato oficial no se modifican. Guardado sigue creando PNG/WebP animado y nueva identidad lógica, audio independiente. La publicación sonora de6C.1 permanece habilitada con compatibilidad física no verificada. verifyReleasePocIsolation permite específicamente el modelo/runtime de producción con hash/allowlist de assets y nativas; sigue prohibiendo laboratorios, fixtures, autoridades y escrituras. Informe PHASE_6C2_VALIDATION.md. Los estados de exclusividad debug siguientes son históricos.

## Fase 6C.1 — Sonido publicado por autorización expresa

SoundExportAvailability.enabled=true autoriza las mismas rutas de preparación/publicación/alta y proveedor ya existentes; physicalCompatibilityVerified=false conserva por separado el estado de evidencia física. Sin interruptores, nuevas autoridades o cambios Room/permisos/dependencias. Los bloqueos de 6B descritos más abajo son históricos y quedan sustituidos por esta autorización.

SoundExportPolicy coordina Opus preferido y fallback AAC validado; cancelación, falta de espacio/acceso interrumpen sin publicar. SoundExportConverter comprueba fuente, plan y bytes reutilizados, y cada salida pasa por estructura, contenido, límites y decodificación de AudioEngine. M4A con edit lists sigue prohibido. Preparación y Binder permanecen separados; el proveedor solo lee snapshots publicados registrados, con metadata y bytes/hash acotados.

SoundExportMode.INCLUDE conserva audio por defecto. WITHOUT_SOUND_CONFIRMED requiere decisión explícita: la selección de Biblioteca se proyecta sin modificar sus objetos originales y la copia desde snapshot crea otra identidad/snapshot privado con recursos visuales nuevos, preservando sonidos históricos. Administración/navegación muestran la copia preparada sin publicarla. Huellas incluyen audio para distinguir miembros con misma imagen y voces diferentes.

Room v6 y cadena de migraciones permanecen intactos. Añadir/cambiar/quitar sonido y restaurar genera una versión superior; image_data_version conserva snapshot.version. Observaciones e intents explícitos por Consumer/Business; versión instalada solo orienta y no implica playback. Informe y pruebas: PHASE_6C1_VALIDATION.md. Roadmap vigente: 6C.1,6C.2,6C.3,7,8A,8B,9; exclusivamente 6C.1 autorizada.

## Ajuste temporal AAC/MP4 — Corrección posterior a 6B

AudioTrackInfo.durationUs se usa como intervalo relativo al primer PTS; startUs conserva el origen del reloj del contenedor. Algunos AAC/MP4 informan un final absoluto en KEY_DURATION. Para inicio positivo, AudioInspector verifica ese caso con una consulta acotada de cola (128 avances, tres PTS, EOS y cadencia estable) y convierte únicamente si el final de muestras coincide con el informado dentro de una muestra PCM. Duraciones ya relativas o ambiguas se conservan; no se amplía la tolerancia de validación ni se recortan selecciones existentes. SoundEdit materializa el desfase entre pistas una sola vez mediante AudioPlan. Pruebas y evidencia específica en PHASE_6B_VALIDATION.md; resolución con el archivo del usuario pendiente de nuevo intento.

## Fase 6B — Sonido opcional y publicación condicionada

EditorProject añade SoundEdit opcional con recurso/hash, bytes, pista y metadatos reales, selección temporal de 6A y procedencia del video. STATIC/ANIMATED describen el visual; el sonido es independiente. EditorHistory reúne receta visual, animación y sonido en 40 estados con referencias inmutables. La herramienta contextual mantiene un candidato separado hasta Aplicar; Cancelar conserva la receta aplicada.

DraftFiles sigue siendo el único almacén. v4 envuelve el formato visual v1/v2/v3 y la selección sonora en un payload checksummed; rechaza envolturas v4 anidadas. Sin audio se escriben los formatos anteriores. Los recursos se publican por hash antes de referenciarlos y previous.bin se valida con sus recursos. El sonido del mismo MP4 puede referenciar el original privado por hash, sin duplicarlo. No se purgan recursos de historial o respaldo.

AudioRecorder de 6A pasa a main y mantiene un alias debug para POC-04. RECORD_AUDIO y micrófono opcional pertenecen al manifest principal; el permiso se solicita solo al pulsar Grabar, con explicación/denegación/Ajustes opcionales. Salir, cambiar herramienta/proyecto o recibir ON_STOP detiene/cancela la grabación y conserva el borrador aplicado. Sin servicios de grabación.

AudioPlayback prepara y espera el seek de forma asíncrona. El propietario libera al pausar/salir. Se preparan lectores fuera de main antes de iniciar audio y se reutiliza un lector por ciclo. La onda procede de PCM real; se muestra progreso real de decodificación cuando está disponible y un indicador indeterminado para las demás etapas.

El reloj conjunto usa positionUs mientras suena y reloj monotónico solo para la cola visual silenciosa. El ciclo abarca el máximo de ambas duraciones; mantiene el último frame si el sonido es más largo. Repetir preview repite el ciclo completo. Los primeros PTS se relacionan al elegir Usar sonido del video; la selección queda congelada al aplicar. Cambios visuales posteriores no alteran audio silenciosamente; la velocidad visual no estira el sonido. Precisión y latencia físicas pendientes, sin promesa de equivalencia con WhatsApp.

Biblioteca expone audio/offset opcionales por la relación audioId existente. saveEditedWithAudio valida recursos, publica por hash y confirma identidad/favorito/etiquetas/paquetes en una transacción Room. Reintentos de la misma receta/opciones son idempotentes; bytes publicados antes de un rollback se conservan para recuperación. El WAV local hasta 30 segundos permite guardar sin exigir encoder Opus. Visual y audio son recursos independientes; no se incrusta audio en WebP.

Room v6/MIGRATION_5_6 añade seis campos nullable sound_* a ExportSticker: nombre/hash/bytes/MIME/duración/sourceHash. Los snapshots anteriores no tienen sonido; esquemas 1–5 intactos y 6 exportado. El sonido queda congelado por miembro; actualizar/restaurar crea versión superior con nombres nuevos. baselineHash incorpora visual/audio/offset como fingerprint y sourceHash visual permite reutilizar derivados anteriores.

SoundExportConverter prepara Opus y reutiliza recursos externos únicamente tras validación, sin recortar duración ni quitar audio implícitamente. SoundExportAvailability no tiene setter, preferencia o interruptor y bloquea publicación sonora. ExportRepository.publish rechaza antes de transacción/intent; ProductionStickerProvider filtra bundles y rechaza rutas de audio incluso ante una marca de publicación alterada fuera del repositorio. Columna oficial opcional y endpoint stickers_asset preparados; nunca se codifica o decodifica en Binder ni se exponen borradores, originales o temporales.

Administrador indica audio y deshabilita publicar/enviar, conservando preparaciones, versiones y restauraciones privadas. Las exportaciones visuales anteriores mantienen su contrato. Sin dependencias, módulos, source sets o versiones nuevas; POC-01/02/03/04 y U2NETP/LiteRT siguen exclusivamente debug. Validación y límites en PHASE_6B_VALIDATION.md; recorridos pendientes en PHASE_6C_TEST_PLAN.md. Los apartados siguientes son históricos.

## Fase 6A — Motor sonoro independiente (recuperación 2026-12-13)

feature/editor/audio contiene AudioCapabilities/AudioSelection/AudioPlan (microsegundos y unidades explícitas), AudioInspector, AudioDecoder, PcmAudio/AudioWaveform, AudioEncoder, AudioEngine/AudioWorkspace, SoundProfile/SoundContainer y AudioPlayback. Sin DAOs, navegación, clientes ni Compose dentro del motor. Inyección por constructor y mutex por motor; trabajo de disco/codec en IO; procesamiento secuencial con bloques PCM y onda de 256 máximos reales. Grabador AudioRecord y todo el laboratorio viven exclusivamente en debug.

Importación autorizada: copia acotada a archivo UUID privado con SHA-256 streaming, sin concesión SAF temporal persistida ni cambio de vinculación existente. Inspección por contenido/MediaExtractor, pistas y PTS; decodificación hasta el intervalo seleccionado, downmix promedio, interpolación lineal a 48 kHz, PCM16 mono temporal. Silencio inicial para offset positivo y recorte explícito para negativo; silencio final incluido en presupuesto. Ganancia con limitación global contra clipping; normalización opcional de pico a -1dBFS, no promesa R128/normalización perceptual. Fuente intacta. Dos pases acotados sobre disco, no todo el PCM en memoria.

Entrada hasta 256 MiB (copia privada por bloques, no límite de duración ni de WhatsApp); audio local hasta 30s/8MiB, 30s PCM16 mono48k son 2,88MB. Entrada de 8–192kHz y hasta 8 canales/32 pistas; formatos dependientes del extractor/decoder. Salida WhatsApp hasta 10.000.000us/1.000.000bytes; preferencia Opus mono48k/32kbps, segundo intento24kbps si excede peso; alternativa AAC-LC64/48kbps. No se cambia duración/velocidad/sincronización para ajustar peso. Si el padding del codec supera el límite se rechaza el resultado, no se recorta silenciosamente. Se informa duración realmente inspeccionada y se tolera hasta80ms de diferencia de padding en validación, siempre dentro del máximo absoluto.

Publicación del resultado: temporales únicos por operación, validación estructural y decodificación completa, movimiento atómico cuando está disponible, hash y resultado solo al finalizar; fallos/cancelación borran exclusivamente temporales propios. Ventana nativa de cancelación no inmediata documentada. La POC conserva copias temporales durante su sesión; no constituye guardado de borradores ni Biblioteca. No hay purga general tras procesos muertos.

AudioPlayback prepara MediaPlayer asíncronamente, controla audio focus, fragmento/seek/volumen y expone reloj real. El propietario detiene en ON_STOP/salida; no hay servicio ni reproducción persistente. Para6B la animación puede usar positionUs como reloj común, con offset materializado en PCM; no hay campo de desfase externo ni garantía de sincronización de loops del cliente.

POC-04 usa .poc.sounds exclusivamente debug, permiso oficial READ y WRITE de laboratorio por firma, sin grants amplios. Separación del proveedor antiguo y producción para no cambiar sus contratos. Paquetes sintéticos STATIC/ANIMATED de tres miembros: dos con sonido y uno sin él, Opus obligatorio y AAC solo tras validación. Ninguna grabación/importación llega a ese almacén. Manifiesto privado Properties con hashes de cada recurso (sin firma criptográfica del manifiesto), AtomicFile para puntero, nombres UUID inmutables, versiones persistentes y recursos históricos conservados; allowlist, rutas exactas y rechazo de escritura/proyecciones ajenas. No se promete atomicidad entre metadata/stickers de llamadas distintas durante republicación; los recursos antiguos conservan sus bytes y autorización persistida.

Persistencia6B propuesta, sin aplicar en6A: StickerEntity ya tiene visualId/audioId/audioOffsetMs; MediaAsset permite duración/hash/MIME. Mantener tipo visual desde visual.animated y presencia de audio independiente; SOUND es legado/local, nunca tercera clase de paquete externo. Ampliar dominio para referencias opcionales y receta sonora versionada en DraftFiles sin romper v1/v2/v3, antes de decidir migración explícita si realmente hace falta. En exportación, audio opcional por miembro congelado en snapshot, nombre versionado/hash/MIME/duración, misma ruta stickers_asset y columna opcional sticker_sound_file_name; cambios de audio crean nuevo snapshot/image_data_version, identidad y tipo visual estables. Provider de producción, Room v5 y snapshots NO se modifican en6A. Clientes y versiones reales deberán verificarse antes de habilitar integración definitiva.

Recuperación: EOS Ogg exige gránulo propio y paquete final completo; cálculo de duración con aritmética exacta y rechazo de overflow. La validación rechaza desacuerdo de duración estructural/metadata mayor a80ms antes del decode. Primer PTS de cada pista permanece explícito para que6B lo relacione con la imagen; no se demuestra sincronía física. Verificación acotada: 239 JVM/debug/release/aislamiento correctos, Lint0 errores/130 advertencias; host Opus independiente aprobado y codecs Android pendientes. Matriz/inventario/evidencia en [PHASE_6A_VALIDATION.md](PHASE_6A_VALIDATION.md).

## Fase 5B — Editor compartido y exportación animada (2026-12-10)

EditorProject añade AnimatedEdit opcional (duración/selección/velocidad/repetición/audio omitido), manteniendo EditRecipe/EditLayer y coordenadas normalizadas. EditorRenderer.renderFrame comparte capas, geometría, ajuste proporcional y borde por alfa entre estáticos, previews y frames finales; el modo estático mantiene su comportamiento. AnimationEngine añade únicamente un callback suspendido por bitmap y conserva su independencia de UI, navegación y Room.

EditorViewModel comparte navegación/estado/persistencia; historia animada conjunta y acotada de receta espacial+temporal, tokens de generación, puerta de frames y mutex de disco. Preview hasta 384 px, lectura secuencial con tiempos reales y reloj monotónico, sin generar WebP por ajuste. Miniaturas de hasta cinco muestras por ventana; reproducción detenida en ON_STOP/salida/cambio de receta. El rendimiento y precisión del retriever siguen pendientes en dispositivos.

DraftFiles es el único almacén: estáticos escriben/leen v1/v2 sin conversión, animados escriben v3 checksummed con respaldo validado y original privado/hash. Copia de entrada según presupuestos 5A, sin permisos SAF temporales persistidos. Guardado editado WebP animado reutiliza PrivateMediaStore/Room, deduplicación física y nueva identidad lógica, con duración/tipo reales y asignaciones explícitas.

Room v5 añade kind a ExportPack y ExportSnapshot mediante MIGRATION_4_5; anteriores STATIC, esquemas 1–4 y cadena completa conservados. El tipo es inmutable por identidad y congelado en cada snapshot. AnimatedExportConverter reutiliza motor/perfil 5A, comprueba transparencia real y todos los frames antes de copiar bytes compatibles, rechaza duración excesiva sin recortar y genera icono PNG estático del primer frame.

El proveedor único mantiene autoridad/permiso/rutas/allowlist/hashes/versiones/históricos: animated_sticker_pack viene del snapshot; presupuestos 50 KiB icono, 100 KiB estático y 500 KiB animado. No hay conversión en Binder. Administrador y diferencias con origen respetan tipo, versiones y subconjuntos. Los estados por cliente y limitaciones de caché/atomicidad entre llamadas de 3D se conservan.

Sin dependencias/módulos/source sets o motores nuevos. SAF/WorkManager y experimento ML no modificados, originales y recursos publicados conservados. Validación, pruebas ejecutadas frente a compiladas, inventario y pendientes en [PHASE_5B_VALIDATION.md](PHASE_5B_VALIDATION.md). Los apartados siguientes son históricos.

## Fase 5A — Motor animado independiente (2026-12-09)

feature/editor/animation separa capacidades/selección/tiempos, inspección, lectores forward-only, transformaciones, contenedor WebP y orquestación/temporales. AnimationEngine no depende de UI, navegación, Room o proveedor. Recorte normalizado compartido con el editor estático; sin modificar renderer/borradores v1/v2, biblioteca, SAF o exportación estática. Room v4 sin migración.

GIF: gifdecoder 5.0.9 Java con composición/disposal, datos comprimidos e índices acotados. WebP: lector RIFF propio y payloads individuales ImageDecoder, lienzo reducido con blend/disposal. MP4: MediaExtractor aporta tiempos reales y MediaMetadataRetriever obtiene imágenes escaladas cercanas a esos instantes, con precisión/rendimiento dependientes del dispositivo. No se promete extracción exacta de todas las muestras.

Plan temporal en microsegundos de origen y milisegundos de salida, velocidad en milésimas, cuantización acumulada y agrupación conservando duración. Transformaciones por frame, Bitmap WebP + ANMF reales secuenciales, validación completa antes de publicar UUID mediante rename. Perfil WhatsApp separado del local; intentos de compresión acotados y sin recorte temporal implícito. Mutex del motor y puerta compartida de operaciones/limpieza del laboratorio; cancelación cooperativa, llamadas nativas no interrumpibles instantáneamente.

Solo AnimationLabEntry, AnimationLabViewModel, strings animlab_ y fixtures pertenecen a debug; release tiene entrada vacía y el verificador conserva prohibiciones previas/ML y añade POC-02. Motor/decoder GIF compartidos, sin JNI, NDK, ABI nativas ni source sets nuevos. Recursos propios privados por operación; no purga general ni modificación de snapshots. Futuras capas sobre frames reutilizarán componentes estáticos en 5B, todavía no implementada.

Capacidades/límites centralizados y guía previa breve; documento [PHASE_5A_VALIDATION.md](PHASE_5A_VALIDATION.md) distingue host ejecutado, Android pendiente y presupuestos frente a mediciones. SAF 3E y segmentación física 4B continúan pendientes; ML no se promueve a release. Los estados siguientes conservan la historia anterior.

## Fase 4B — Experimento Android debug (2026-12-09, estado actual)

U2NetCpu y U2NetMath están solo en debug/feature/editor/experimental: modelo U2NETP verificado por SHA-256/FlatBuffer y runtime CPU LiteRT 2.1.0 empaquetados. Un executor serializa carga/warmup/inferencia/limpieza fuera de main. CompiledModel valida firma/tipos/dimensiones y usa nombres input.1/1959; no se confunde orden del grafo con firma. El original orientado/sRGB se normaliza RGB a 320×320 temporalmente, se obtiene alfa suave; no se limita el PNG final a esa resolución. Cancelación invalida generación y comprueba ID/revisión; una llamada nativa puede terminar, pero su resultado cancelado no se aplica.

BackgroundExperimentViewModel recibe EditorViewModel/adaptador por constructor; controla procesamiento, error, preview y candidato provisional. EditorBackgroundExtras tiene implementaciones en variantes debug/release ya existentes: debug permite confirmar/procesar/comparar/aplicar/cancelar; release solo mantiene el aviso pendiente. Recursos, modelo, runtime e interfaz experimental excluidos del APK release y comprobados por verifyReleasePocIsolation. No se añade otro módulo/source set ni dependencias desde Composables al runtime de main.

EditRecipe.mask referencia recurso inmutable de SoftMask por SHA/dimensiones. DraftFiles publica recurso primero, receta después, conserva respaldo válido y lee codec v1/v2; v1 se sigue escribiendo sin máscara. No hay Room v5/migración. Historial de 40 recetas comparte referencias, no bitmaps. Renderer común: original → máscara base → trazos restaurables → capas → transformaciones/recorte → borde. Restaurar recupera color/alfa originales; guardar no reinfiere. Release incluye este soporte genérico de archivos para recuperar borradores debug ya aplicados, pero nunca crea máscaras mediante ML.

Inferencia real/calidad/offline físico/rendimiento pendientes del usuario; 132 JVM y build/Lint/aislamiento correctos no equivalen a validar el modelo. Diagnósticos debug por etiqueta StickerSegmentation sin datos personales; memoria como deltas aproximados, no picos. Detalle/licencias/límites/ABI y prueba física en [PHASE_4B_VALIDATION.md](PHASE_4B_VALIDATION.md). WhatsApp y SAF 3E permanecen fuera del alcance. Los registros siguientes conservan el estado anterior.

## Fase 4B — Evaluación aislada y corrección técnica (2026-12-08)

Fase 4A manual aprobada documentalmente. 4B autorizada; corrección de Lint y verificación completa correctas con 116 JVM y Lint 0 errores/98 advertencias. La segmentación no se incorporó: candidatos/corpus verificados a nivel de archivos, pero falla inicialización nativa host antes de inferir. No hay máscara ni rendimiento/quality verificados; ver [PHASE_4B_VALIDATION.md](PHASE_4B_VALIDATION.md).

StaticExportConverter solo reorganiza selección API 30; no cambia perfil, recursos, proveedor, paquetes o snapshots. El editor y su codec v1/Room v4 permanecen intactos. No hay dependencia de inferencia en Composables ni en el APK, ni estado automático simulado.

Las tareas opcionales prepareSegmentationEvaluation/evaluateSegmentationModel/reportPhase4BVerification y herramientas Java viven en tools/segmentation; generan candidatos y corpus bajo build. La configuración segmentationEvaluationRuntime resuelve únicamente ONNX Runtime Java 1.23.2 para host; nunca se conecta a classpaths de Android o pruebas. Se declara incompatibilidad puntual de estas tareas con configuration cache para capturar sus salidas; caché global y compilaciones normales conservadas. No son módulos ni source sets nuevos.

La futura integración, condicionada al modelo validado, separará adaptador CPU/carga/preprocesamiento, inferencia y máscara suave base inmutable; el renderer existente compondrá esa base con trazos/restauración, capas y transformaciones sin reinferir. Se propone codec v2 compatible con v1 y referencias por hash, no implementado por anticipado. Detalle de cancelación/revisiones/confirmaciones y criterios pendientes en el informe.

## Fase 4A — Editor estático no destructivo (registro aprobado, anterior a 4B)

Registro de 4A: editor manual implementado y secuencia completa correcta con 116 JVM; segmentación automática pendiente. El NewApi detectado entonces se corrigió en 4B; prevalece el estado inicial de este documento. Fase 5 no autorizada. El texto posterior registra fases anteriores; el incidente SAF de 3E sigue pendiente de dispositivo.

EditorProject/EditRecipe usan coordenadas normalizadas del original orientado y operaciones persistibles: recorte, giro/volteo/tamaño, trazos de alfa, texto/emojis y borde. EditGeometry convierte origen ↔ salida/viewport; el zoom no altera el documento. El orden global transforma imagen, máscaras y capas coherentemente. EditHistory limita a 40 recetas de sesión sin Bitmaps y agrupa gestos al soltarlos; el historial no se restaura, sí el último estado persistido.

EditorRenderer comparte pipeline nativo entre preview de lado máximo 768 y PNG final de hasta 4096 por eje/4.194.304 píxeles. ImageDecoder SOFTWARE/sRGB y decodificación acotada; máscara ALPHA_8 reconstruida de trazos, Canvas/StaticLayout para fuentes del sistema, filtro máximo separable para borde sobre alfa. Restaurar recupera el original. IO y renderizado fuera de main, cancelación cooperativa y errores conservan borrador.

DraftFiles es la única fuente de verdad de borradores: noBackupFilesDir/editor/UUID con copia original inmutable/hash, state.bin versionado/checksummed y previous.bin. Temporales fsync y publicación por rename atómico, fallback conocido, límites/validación estricta y detección de original faltante o alterado. Descarte mueve solo su directorio a discarded, sin purga ni tocar medios compartidos. EditorViewModel expone Flow, SavedStateHandle con ID, debounce 500 ms y flush al salir. Room v4 y sus migraciones/esquemas permanecen intactos; no hay estado de borrador duplicado en DataStore ni migración v5.

EditorRepository orquesta el PNG y LibraryRepository.saveEdited; RoomLibraryRepository reutiliza SHA-256/PrivateMediaStore, pero crea identidad lógica nueva y aplica favorito/etiquetas/paquetes transaccionalmente. Reintento identificado por receta, resultado y metadatos; no reemplaza original ni snapshots. Las pantallas no acceden a DAO. Activity/Application mantienen inyección por constructor. La navegación entrega al exportador existente la nueva entidad, sin segundo conversor/proveedor.

Sin nuevas dependencias o permisos. Eliminación automática no implementada por falta de modelo empaquetado/licenciado y validado offline; interfaz indica pendiente. Fuentes, decisiones de licencia, memoria, garantías de recuperación, inventario y pruebas ejecutadas/compiladas en [PHASE_4_VALIDATION.md](PHASE_4_VALIDATION.md).

## Fase 3E — Acceso guiado y diagnóstico (2026-12-08)

Auditoría aprobada; implementados P0/P1/P2 y secuencia automática completa correcta, con 97 pruebas JVM aprobadas, debug/release/Lint/aislamiento comprobados e instrumentadas solo compiladas. Pendiente comprobar el incidente del selector en el dispositivo del usuario. No se inicia Fase 4; pruebas generales/instrumentadas siguen aplazadas a Fase 6.

ClientSourceLocations contiene candidatas y relaciones acotadas de ancestros, sin interpretar una ruta como autorización. AndroidSourceLinkAccess consulta disponibilidad del cliente y volúmenes, reutiliza lectura real de fuentes/concesiones y propone URI inicial solo para el proveedor externo estándar. Otros proveedores conservan IDs opacos y requieren selección explícita; no se construyen rutas arbitrarias para ellos.

SafDocuments distingue árbol concedido y directorio efectivo mediante URI tree/document. El campo uri existente conserva ambos cuando es necesario: no cambia Room v4 ni sus esquemas. Acceso, paginación y archivos usan DocumentsContract; no se convierte a File. Se conserva validación de esquema/árbol, ausencia de query/fragment, MIME de directorio, lectura de raíz y enumeración. RoomSyncRepository valida antes de reemplazar y conserva identidad/candidatos/checkpoint cuando se reutiliza la misma fuente. La liberación compara el árbol compartido con otras fuentes y laboratorio.

SourceLinkAccess es un contrato por constructor para probar el flujo sin Android. IntegrationViewModel mantiene estados por cliente y reintentos; WorkSyncJobs observa WorkInfo por cadena única y expone espera/ejecución/interrupción/fallo sin agregar columnas. SourcePickers centraliza intents oficiales y extracción múltiple; WhatsAppScreen comparte el LibraryViewModel de la actividad para la importación puntual.

SourceDiagnostics solo emite en app depurable valores cerrados de origen/cliente/etapa y flags numéricos. No recibe URI, nombres ni excepciones como texto. Producción y laboratorio permiten comparar la entrega de resultado sin unificar sus escáneres ni cambiar el proveedor de exportación.

Sin dependencias, permisos de almacenamiento, migraciones, source sets nuevos, MediaStore, recepción de archivos compartidos ni limpieza. Manifest solo añade visibilidad específica de com.android.externalstorage.documents. Exportación/snapshots y proveedor definitivo permanecen intactos.

Ver [PHASE_3E_VALIDATION.md](PHASE_3E_VALIDATION.md) para inventario, evidencia y prueba puntual pendiente. Las secciones siguientes conservan el registro de fases anteriores.

Estado: Fases anteriores conservadas; Fase 3C revisada y aprobada documentalmente. Fase 3D implementada (2026-12-07), con la secuencia solicitada correcta, Lint/aislamiento release y 84 pruebas JVM aprobadas. APK instrumentado compilado, sin ejecución. Pruebas generales de dispositivo aplazadas a Fase 6; el informe satisfactorio de 3A no valida el proveedor definitivo. No se inicia Fase 4.

## Fase 3D — Administración y proveedor multiversión

Fase 3C aprobada documentalmente; 3D autorizada e implementada. Se mantienen las restricciones de dispositivo y control de fases. No se inicia Fase 4.

Room v4 amplía las cuatro tablas de exportación sin alterar biblioteca/sincronización. MIGRATION_3_4 congela metadatos v3, conserva identidad y puntero e introduce modificación/retiro, integridad, publicación histórica y correlación de intentos. La fecha antigua de publicación desconocida se representa como 0 y se muestra explícitamente. Esquemas v1/v2/v3 preservados; v4 exportado, sin migración destructiva.

ExportPack contiene identidad y estado local/puntero; ExportSnapshot congela nombre/editor, icono, recursos y versión. publishedAt identifica exposición previa; integrity es independiente. ExportObservation separa versión local intentada y resultado de la fecha/estado externo. La versión realmente cargada no se almacena porque el contrato no permite conocerla.

ExportManagement concentra políticas puras de número superior, plazas, antigüedad y diferencias conservadoras. sourceHash identifica el original de un derivado; baselineHash/sourceName/sourceOrder registran el origen aceptado independientemente del contenido u orden exportados. FULL sigue explícitamente al origen; SUBSET no interpreta elementos ajenos como adiciones pendientes. Los v3 sin baseline permanecen desconocidos, sin inferencias retrospectivas.

ExportRepository usa el pipeline existente, prepara copias/derivados con nombres nuevos y valida antes de confirmar. Mutex de la instancia de aplicación, comprobación optimista de edición e índice único de versión evitan sobrescrituras. Publicación cambia puntero y estado juntos. Restauración histórica crea versión superior. La reconciliación conserva todas las versiones referenciadas, no solo la última; no hay purga ni atomicidad conjunta disco/Room.

ProductionStickerProvider consulta el puntero activo en transacción para cada llamada. Los archivos se resuelven por identidad e ID de snapshot del nombre, solo si fueron publicados y son VALID. Se conservan lecturas históricas tras actualizaciones/retiro, bajo el mismo permiso y validación de bytes. No hay sesiones por UID ni garantía de atomicidad global entre llamadas. Metadatos y lista pueden corresponder a versiones distintas si el puntero cambia entre ellas; una URI registrada nunca cambia de bytes.

Se mantiene la frontera estricta VALID: los migrados UNKNOWN necesitan revalidación del administrador antes de servirse. No se relajaron permisos/rutas/proyecciones/escritura ni aislamiento debug/release. El retiro saca el paquete del catálogo y libera plaza local, conservando recursos; no borra remotamente. Republicación valida integridad/plaza y conserva identidad.

ExportManagerScreen implementa búsqueda/filtros/resumen, detalle/historial, revisión de selección y confirmaciones. ExportViewModel expone StateFlow y operaciones cancelables; al volver/reabrir se consulta por cliente, sin convertir agregado/retorno en actualización probada. Las entradas de 3C permiten destino existente con propuesta revisable. Biblioteca, Paquetes, Ajustes, importación y WorkManager se conservan; sin dependencias nuevas.

Evidencia, migraciones, invariantes, archivos y cierre completo en [PHASE_3D_VALIDATION.md](PHASE_3D_VALIDATION.md). Las secciones siguientes son el registro histórico de las fases anteriores; la limitación de un único snapshot de 3C se reemplaza por esta estrategia multiversión.

## Fase 3C — Exportación estática independiente (registro histórico)

ExportProfile concentra reglas puras, evaluación válido/conversión/intervención/no compatible/corrupto y división ordenada 3–30. ExportRepository coordina biblioteca por su contrato, conversión, validación de recursos, archivos y Room. StaticExportConverter procesa con APIs nativas fuera del hilo principal, acota decodificación, aplica orientación EXIF y lienzo proporcional transparente. Copia WebP compatible o intenta lossless/API30 y calidades 100→70 en siete pasos, sin modificar originales.

Room v3 agrega ExportPack, ExportSnapshot, ExportSticker y ExportObservation; MIGRATION_2_3 explícita, sin tocar datos v2. Se conservan v1/v2 y se exporta v3. Las procedencias locales opcionales no producen cascadas. Metadatos congelados al preparar; tipo estático implícito, fechas iniciales y versión 1. No se introduce gestión anticipada de actualizaciones.

ExportFiles mantiene exports/staging, snapshots y recovery en noBackupFilesDir. Todas las partes se generan antes de la transacción de inserción. Movimiento atómico cuando está disponible; huérfanos apartados conservadoramente, sin purga. Un mutex serializa preparación/publicación. PREPARED es privado; confirmación explícita y validación completa publican estado/puntero juntos. BROKEN conserva datos pero no se expone.

ProductionStickerProvider utiliza autoridad estable com.dmc.stickersfaciles.stickers, cuatro endpoints oficiales, permiso externo de lectura y permiso propio de escritura signature, con escritura rechazada y sin concesiones URI. Rutas codificadas exactas, proyecciones acotadas, sin SQL externo y recursos registrados exclusivamente. onCreate no procesa imágenes; catálogo publicado acotado a diez y hash por apertura limitado al tamaño oficial. Nunca expone media ni candidatos.

Cada identidad externa mantiene su único snapshot inmutable en 3C. Así no se mezclan versiones entre llamadas ni se depende de sesiones por UID. No se afirma atomicidad del cliente ante corrupción o fallos de disco. Versionado/reemplazo/retirada se diseñarán en 3D con autorización propia.

ExportViewModel usa StateFlow, constructor DI, cancelación y SavedStateHandle para la correlación de retorno externo. ExportScreen reutiliza selección/configuración/preparación/revisión desde Biblioteca, detalle, Paquetes y WhatsApp, con metadatos editables, icono por parte y emojis. No hay éxito por launch o retorno; ExportClients consulta cada cliente y se persisten observación, resultado y versión independientemente. Estado desconocido recuperable por consulta propia. No se enumeran paquetes ajenos.

Sin nuevas dependencias ni preferencias. Las tareas KSP de exportación de esquema debug/release se ordenan para evitar acceso concurrente al JSON versionado durante cambios. Importación, WorkManager, DataStore, temas y laboratorio permanecen separados. verifyReleasePocIsolation mantiene exclusiones del laboratorio y comprueba además manifest/configuración del proveedor definitivo. El intent y permiso oficial legítimos de producción no son una fuga experimental.

Contrato, compresión, modelo completo, seguridad, límites y recorridos de Fase 6 en [PHASE_3C_VALIDATION.md](PHASE_3C_VALIDATION.md). Las secciones siguientes conservan el registro arquitectónico de las fases anteriores; las referencias históricas a exportación pendiente se resuelven por esta sección.

## Fase 3B — Fuentes, candidatos y detección

### Persistencia y dominio

Room v2 añade AuthorizedSource, ImportCandidate, DetectedContent y SyncOptions. MIGRATION_1_2 crea tablas/índices e inicializa opciones; no toca las seis tablas de biblioteca. Esquemas v1/v2 exportados y suite de migración preparada. No hay migración destructiva.

Source y Candidate son modelos puros por funcionalidad; SyncRepository y DocumentSource separan coordinación y acceso Android. SyncDao implementa almacenamiento; RoomSyncRepository compone relaciones/decisiones/importación, SourceScanner confirma lotes y SafDocuments encapsula SAF. Constructor DI en Application; no Hilt ni módulos adicionales.

AuthorizedSource tiene cliente único, URI de árbol normalizada, nombre, estado/persistencia/automático y fechas/checkpoint. ImportCandidate es único por fuente/documento, con hash/MIME/metadatos/verificación/estado. DetectedContent conserva decisión y marca de aviso por hash para evitar repeticiones al renombrar, cambiar de fuente o desvincular. Un representante pendiente estable por hash; duplicados se pueden promover si desaparece su fuente representante.

SyncOptions, fila id=0, es la única verdad de intervalo/avisos/revisión al abrir; automático pertenece a la fila de cada fuente. DataStore conserva solo apariencia. Inicial: 30 minutos, avisos y automático desactivados; revisión al abrir condicionada a fuentes automáticas.

### Escaneo y recuperación

Solo archivos directos del árbol concedido. Ventanas de 25 IDs ordenados, con presupuesto entre documentos de 30 segundos y checkpoint persistido. No hay límite total de archivos ni el máximo experimental de 32 MiB. Ante falta de paginación SAF se reenumeran metadatos con memoria acotada para construir cada ventana; no se vuelven a copiar todos los bytes.

Nuevos/cambiados/desconocidos/fallidos se verifican con copyAndHash e inspectMedia existentes. Metadatos conocidos sin cambios permiten reutilizar una verificación hasta 24 horas; manual fuerza la lectura de los documentos recorridos. No se consideran prueba de identidad: deduplicación y decisiones se basan en SHA-256, y al importar se recalcula siempre.

Un checkpoint parcial no actualiza lastComplete. Cada documento persistido es idempotente; una caída antes de guardar su checkpoint puede repetirlo sin duplicar identidad ni avisos. Se mantienen candidatos anteriores si una enumeración falla o es parcial. Temporales exclusivos en caché, borrados al terminar y recuperados bajo mutex al inicializar. No se escriben originales.

El mutex compartido coordina fuentes, escaneos, importaciones seleccionadas y entrega de avisos. No se garantiza snapshot remoto ni cancelación instantánea de llamadas bloqueantes. Los informes reales de rendimiento/cancelación se acumulan para Fase 6.

### Trabajo persistente

WorkManager runtime-ktx 2.10.5, Apache-2.0, agregado mediante catálogo sin cambiar otras versiones directas. WorkerFactory por constructor mediante Configuration.Provider; inicialización por configuración propia y restauración desde Room.

Periódico único wa.periodic.UUID con UPDATE y batería no baja. Intervalos 15/30/60/180/360 minutos. Solicita cadena wa.scan.UUID con KEEP, compartida con acciones manuales/al abrir. MORE agrega un Worker dependiente con APPEND_OR_REPLACE. Backoff exponencial desde 30 segundos y hasta cinco reintentos por fallo transitorio; después puede reintentarse manualmente o en el siguiente periódico.

Desvincular/desactivar cancela periódico y cadena; detener revisión cancela solo cadena y conserva checkpoint. Revisión al abrir evita repetir solicitudes dentro de cinco minutos salvo continuación pendiente. Android/Doze/batería/OEM pueden retrasar todo; no se promete tiempo real ni se implementan servicios permanentes. Nombres Worker conservados para trabajo persistido en builds optimizados.

### Revisión, importación y avisos

IntegrationViewModel expone StateFlow de datos, carga, operaciones, errores y resumen. WhatsAppScreen muestra ambas fuentes y sus controles. CandidatesScreen usa LazyVerticalGrid adaptable, estados y selección; CandidateImages limita primer fotograma a 192 px, cuatro decodificaciones y LRU de 8 MiB, sin medios permanentes para pendientes. Ajustes integra los controles sin rediseñar apariencia.

importDetailed amplía el importador existente con resultado/hash efectivo; import sigue devolviendo Boolean a la biblioteca anterior. El estado se confirma con ese hash y el resultado real. Un observador de MediaAsset reconcilia candidatos/avisos también tras importaciones manuales.

SourceNotifications agrupa en un solo ID y canal local, con texto público genérico. Solicita POST_NOTIFICATIONS solo por gesto contextual de Ajustes; el rechazo no bloquea lectura/importación. Marcas persistidas por hash evitan repetir avisos. Reclamar antes de publicar admite una ventana de fallo que puede omitir un aviso; el candidato permanece disponible. No se promete entrega exactamente una vez.

Un PendingIntent explícito/inmutable abre una ruta interna de candidatos, sin URI externas ni importación. La acción se consume para no repetir navegación por rotación. Al retornar de ajustes del sistema se comprueba de nuevo permiso/canal.

### Seguridad y compatibilidad

Concesiones solo de lectura, comprobadas al abrir y antes de usar la fuente. Se liberan cuando no las comparte la otra fuente o el laboratorio; la comunicación de propiedad con el laboratorio se implementa por variante, sin llevar sus componentes a release. Desvincular no borra biblioteca. No se migran URI experimentales a producción sin volver a confirmar en SAF.

El verificador existente de aislamiento release sigue intacto y supera las nuevas funcionalidades de producción sin admitir contenido experimental. No se modifica el ContentProvider de POC ni se exportan paquetes reales.

Evidencia, fuentes, inventario, criterios y recorridos pendientes en [PHASE_3B_VALIDATION.md](PHASE_3B_VALIDATION.md). Las pruebas de Room/Work están compiladas, no ejecutadas; periodicidad, notificaciones y acceso reales de 3B permanecen pendientes.

## Fase 3A — Laboratorio aislado (registro de implementación anterior)

### Variantes y composición

- src/debug contiene el manifest, recursos y todos los componentes de las POC en feature/whatsapp/lab. src/testDebug contiene la lógica JVM y src/androidTestDebug la suite de proveedor.
- WhatsAppScreen añade un punto WhatsAppLabEntry por variante. Debug muestra el acceso a una Activity privada; release compila una función sin UI ni capacidades experimentales. No se cambian las otras pantallas.
- WhatsAppLabActivity conserva preferencias, tema Material 3 y colores dinámicos con los componentes existentes. Constructor DI de LabViewModel, adaptadores y LibraryViewModel; colección ligada al ciclo de vida.
- verifyReleasePocIsolation construye el APK release y comprueba manifest, DEX y tabla de recursos contra clases/autoridad/permiso/acción/recurso del laboratorio. No instala ni publica el APK.
- Sin dependencias nuevas, cambios de versiones, entidades Room ni migraciones.

### POC-01

PocContract contiene el perfil puro de validación y la lista exacta de rutas/archivos. PocPackStore genera arte propio con Canvas/Bitmap al pulsar Preparar en el dispositivo; valida formato, dimensiones, tamaño, alpha y ausencia de animación. Ese encoder no se ejecuta al compilar. Mantiene dos conjuntos inmutables en un directorio privado exclusivo y publica una versión mediante AtomicFile. El paquete no entra en la biblioteca.

PocStickerProvider expone únicamente metadata, metadata/ID, stickers/ID y stickers_asset/ID/archivo. ID sf_poc_static_01 y autoridad com.dmc.stickersfaciles.poc.stickers. Proyecciones acotadas a columnas oficiales, consultas sin SQL suministrado por el llamante, rutas codificadas exactas y allowlist de archivos. Lectura conforme a com.whatsapp.sticker.READ, sin redefinir ese permiso. Escritura protegida por permiso propio signature y rechazada en todos los métodos; no se conceden permisos amplios de URI.

Cada llamada consulta un snapshot; metadata fija su versión por UID para la consulta posterior de stickers. Archivos de versiones anteriores siguen accesibles bajo nombres inmutables. Ese estado en memoria no es un protocolo transaccional entre todas las llamadas del cliente, no sobrevive a muerte de proceso ni distingue pipelines paralelos de un mismo UID. La validación manual exige cerrar el cliente antes de publicar v2 y comprobar después su caché y contenido.

WhatsAppClientAccess utiliza paquetes explícitos e intent oficial. Consulta por cliente con cuatro estados: agregado, no agregado, desconocido y no disponible. Retornar del intent, incluso RESULT_OK, no equivale a exportación confirmada. Los resultados negativos o inesperados se muestran sin registrar contenido sensible. No se aplica esta arquitectura experimental a paquetes reales.

### POC-03

TreeSourceAccess conserva solo URI concedidas por ACTION_OPEN_DOCUMENT_TREE y lectura persistida cuando se concede. Configuración mínima Properties/AtomicFile en noBackupFilesDir; ninguna URI personal en el repositorio. Se vuelve a consultar acceso y permisos al iniciar y antes de escanear. Desvincular elimina configuración y libera la concesión cuando no la comparte el otro cliente. Un fallo al guardar revierte la concesión recién adquirida.

TreeScanner usa DocumentsContract, cursor, temporales exclusivos y Dispatchers.IO; mutex común para no interferir entre escaneos. Solo archivos directos; presupuesto explícito de 1000 archivos y 32 MiB por archivo, con resultado parcial cuando corresponde. Reutiliza copyAndHash e inspectMedia de Fase 2, sin escribir en el origen. Metadatos antes/después y hash distinguen candidatos, cambios, duplicados, errores y archivos todavía escritos.

Los informes y la comparación viven en el ViewModel durante la sesión; solo un escaneo completo reemplaza el baseline anterior. Selección enviada a LibraryViewModel.import, que conserva validación, publicación privada, deduplicación y transacción Room existentes. No se duplica el importador ni se cambia el esquema de biblioteca. El contenido se revalida al importar porque el origen puede cambiar después del escaneo.

En el laboratorio no hay WorkManager ni sincronización definitiva. Esas responsabilidades se implementan ahora en producción en 3B según la sección anterior, tras el informe satisfactorio y la autorización del usuario.

Fuentes, procedimiento, límites de coherencia y tabla pendiente por cliente/Android en [PHASE_3A_VALIDATION.md](PHASE_3A_VALIDATION.md). Se consultó el contrato oficial; ninguna interacción con WhatsApp se ejecutó como parte de la compilación.

## Implementación de Fase 2

### Capas y composición

- core/library contiene modelos inmutables, normalización, filtros y LibraryRepository, sin dependencia de Android en la lógica.
- core/library/data implementa Room, almacenamiento privado, importación de URI y decodificación/cachés locales. Un repositorio coordina medios y relaciones compartidas entre Biblioteca y Paquetes, evitando repositorios duplicados por pantalla.
- LibraryViewModel recibe LibraryRepository por constructor, expone StateFlow para lectura, errores y progreso, y conserva el lote durante cambios de configuración. La selección y los filtros de la UI usan rememberSaveable.
- StickersFacilesApplication compone una instancia de Room y el repositorio; MainActivity crea los ViewModels con factories de Lifecycle. Se conserva la composición de preferencias de Fase 1.
- Biblioteca y Paquetes recogen estados con collectAsStateWithLifecycle; los Composables no acceden a DAOs. Consultas Room y operaciones de archivos/decodificación se ejecutan fuera del hilo principal.
- LazyVerticalGrid usa celdas adaptables de 128 dp y una cabecera desplazable; búsqueda y relaciones se combinan con conjuntos para evitar búsquedas anidadas por sticker.
- No se agregaron módulos, frameworks de DI, clases vacías ni dependencias de editores/WhatsApp.

### Modelo Room v1 definitivo

| Tabla | Campos y restricciones |
| --- | --- |
| MediaAsset | id UUID; hash SHA-256 y path relativo únicos; MIME detectado, bytes, width/height, animated y durationMs nullable. |
| StickerEntity | id UUID independiente del medio; name, type estable STATIC/ANIMATED/SOUND, visualId obligatorio, favorite, created/modified; audioId nullable y audioOffsetMs reservados para una futura composición local. |
| PackEntity | id UUID, name, created/modified. |
| PackSticker | PK compuesta packId/stickerId, position; índices para stickerId y packId/position. |
| TagEntity | id UUID, name visible y normalized único. Sin color porque no aporta una función necesaria ahora. |
| StickerTag | PK compuesta stickerId/tagId e índice tagId. |

Las referencias visual/audio usan FK RESTRICT; eliminar un paquete o etiqueta solo hace CASCADE sobre su tabla de relaciones, nunca sobre StickerEntity o MediaAsset. Índices en todas las FK y restricciones únicas para hash, ruta, relación y etiqueta normalizada. Posiciones ordenadas por position e ID; los movimientos renumeran la lista en una transacción. Las altas de relaciones, movimientos, guardado de paquetes y alta medio/sticker usan transacciones. El snapshot observado también es transaccional.

La identidad lógica admite que dos stickers futuros compartan un MediaAsset; la importación manual omite contenidos ya existentes en lugar de crear otra identidad lógica. El esquema reserva audio y desfase sin implementar sonido, sincronización externa ni formatos de WhatsApp.

Room exporta app/schemas/com.dmc.stickersfaciles.core.library.data.LibraryDatabase/1.json. No se utiliza fallbackToDestructiveMigration. Un cambio de esquema futuro requiere incrementar versión, migración explícita y pruebas; aún no existe una versión anterior de biblioteca que migrar.

### Almacenamiento e importación

Base de datos library.db y directorio media en noBackupFilesDir. Subdirectorios originals, thumbnails, derived, temporary y recovery; derived está reservado como ubicación, sin implementar conversiones. Las rutas generadas son relativas y sus segmentos se validan léxicamente; solo el almacenamiento privado controlado por la app las resuelve. No se crean enlaces simbólicos ni se aceptan rutas externas como ubicaciones propias.

1. OpenMultipleDocuments permite uno o varios documentos; no se persiste acceso externo después de copiar ni se pide almacenamiento amplio.
2. Copia a temporary con buffer de 64 KiB, SHA-256 simultáneo, comprobaciones de cancelación y sincronización del descriptor.
3. Se comprueba el hash único. Un duplicado no crea medio ni sticker; si faltaba su archivo privado, la reimportación del mismo hash lo repara.
4. ImageDecoder valida MIME real, dimensiones, clasificación y decodificación reducida, rechazando imagen parcial. GIF/WebP tienen además recorrido estructural acotado del contenedor y lectura de tiempos sin cargar todos sus bytes. La validación no equivale a inspeccionar perceptualmente cada fotograma.
5. Nombre del proveedor sin extensión, recortado a 120 caracteres; si falta, se genera Sticker más los primeros ocho caracteres del hash.
6. Publicación como originals/hash por movimiento atómico cuando el sistema de archivos lo soporta, con alternativa de movimiento en el mismo volumen.
7. Solo después se confirma la transacción MediaAsset/Sticker. Un mutex por repositorio serializa importaciones y reconciliación.
8. Error de un archivo permite seguir el lote; la UI informa cantidades y posiciones fallidas. Cancelar conserva transacciones ya completadas y elimina el temporal activo. Una lectura de proveedor bloqueada depende del retorno de su llamada de plataforma; no se promete cancelación instantánea de ese proveedor.

Al iniciar/reintentar y terminar un lote se reconcilian archivos: temporales interrumpidos y originales sin referencia se mueven a recovery, sin purga. Un original huérfano encontrado durante publicación puede reutilizarse tras verificar su hash. Los registros con archivo faltante se conservan y se informa su cantidad; no se elimina información para ocultar el problema. Los originales nunca se borran al quitar relaciones. Una caída entre publicación y transacción puede dejar un huérfano, resuelto conservadoramente en el siguiente arranque. No hay atomicidad conjunta disco/DB ni garantía de durabilidad frente a fallos físicos de almacenamiento.

### Visualización, tiempos y límites

LocalImageLoader concentra acceso a archivos y cachés. Miniaturas PNG de primer fotograma, máximo 256 px, generadas de forma diferida; caché LRU de 16 MiB. Se regeneran si faltan o están corruptas. La reproducción usa ImageDecoder/AnimatedImageDrawable con tamaño objetivo máximo de 1024 px, únicamente después de pulsar en detalle. MediaPreview detiene la animación al salir y al abandonar STARTED; ImageView libera el drawable en onRelease. No hay reproducción automática en cuadrícula.

durationMs almacena la suma de retardos codificados de GIF/WebP animados; null significa no aplicable o desconocido, nunca duración cero inventada. El reproductor de plataforma puede ajustar retardos muy pequeños. La compatibilidad y calidad de archivos concretos y su costo en memoria requieren la validación aplazada en dispositivos.

Los metadatos se observan como snapshot de biblioteca completa; los bitmaps se cargan de forma diferida y acotada. No se impone un máximo de stickers, pero para colecciones muy grandes deberá medirse el costo del snapshot y de las filas de chips antes de introducir paginación.

### Organización y alcance

Etiquetas equivalentes: Unicode NFKC, trim, colapso de espacios y minúsculas Locale.ROOT; se conservan acentos y un nombre visible de hasta 120 caracteres. La restricción única aplica la misma política al crear y renombrar. Eliminar una etiqueta no elimina stickers.

La UI permite seleccionar por pulsación prolongada, favoritos individuales/múltiples y asignación/quita de etiquetas y paquetes. Paquetes locales sin límite artificial ni restricciones de exportación: contenido de tipos combinados y muchos a muchos. Reordenamiento explícito Subir/Bajar. La eliminación de paquetes pide confirmación; la de stickers queda pendiente hasta la papelera de 30 días de Fase 7.

### Dependencias y fuentes de Fase 2

Consultadas el 2026-12-06; la compilación verificó compatibilidad con la cadena existente, sin cambiar versiones directas previas.

| Incorporación | Versión/licencia | Justificación |
| --- | --- | --- |
| Room runtime, ktx, compiler y testing | 2.8.5, AndroidX Apache-2.0 | Persistencia relacional, Flow, transacciones, generación y suite de integración. |
| KSP | 2.3.15, Apache-2.0 | Procesamiento Room compatible con Kotlin incorporado en AGP; herramienta de build, sin motor multimedia en runtime. |
| ImageDecoder / AnimatedImageDrawable | Plataforma Android, desde API 28 | Compatible con minSdk 29, GIF/WebP animado y primer fotograma, sin Coil/Glide/Media3 ni binarios adicionales. |

Fuentes: [Room](https://developer.android.com/jetpack/androidx/releases/room), [KSP y AGP](https://developer.android.com/build/migrate-to-ksp), [releases KSP](https://github.com/google/ksp/releases), [licencia KSP](https://github.com/google/ksp/blob/main/LICENSE), [licencia AndroidX](https://github.com/androidx/androidx/blob/androidx-main/LICENSE.txt), [ImageDecoder](https://developer.android.com/reference/android/graphics/ImageDecoder), [GIF89a](https://www.w3.org/Graphics/GIF/spec-gif89a.txt), [WebP RIFF](https://developers.google.com/speed/webp/docs/riff_container).

Ver evidencia real y recorridos pendientes en PHASE_2_VALIDATION.md. No se repitió investigación de WhatsApp ni se ejecutaron POC.

## Implementación de Fase 1

- MainActivity conecta un SettingsViewModel con el tema y la navegación. La colección de estado usa collectAsStateWithLifecycle; el ViewModel sobrevive a cambios de configuración.
- StickersFacilesApplication compone una única instancia de DataStore por proceso e inyecta el repositorio mediante constructor. No se incorpora un framework de DI.
- core/settings contiene AppPreferences, AppTheme y el contrato PreferencesRepository, libres de Android.
- feature/settings/data implementa el contrato con Preferences DataStore. El nombre del enum se persiste como clave estable; valores desconocidos vuelven a automático sin descartar la preferencia de color.
- feature/settings contiene el ViewModel, su estado observable y la pantalla. La UI espera la primera lectura; muestra errores recuperables y no presenta como guardado un cambio rechazado.
- core/ui agrupa únicamente elementos compartidos reales: espaciados, contenedor de contenido desplazable, estado vacío, iconos vectoriales propios y previews.
- navigation contiene el NavHost y el Scaffold principal. Las cuatro secciones usan launchSingleTop, popUpTo/saveState y restoreState; volver desde otro destino principal conduce a Biblioteca. Ajustes se abre sobre Biblioteca y oculta la barra inferior.
- Cada pantalla de feature/library, packs, editor y whatsapp tiene una responsabilidad visual real. No contiene repositorios ficticios ni ViewModels vacíos. Filtros locales y scroll usan estado guardable; no representan almacenamiento de stickers.
- El tema Material 3 existente se conserva en ui/theme. Activity ajusta los estilos de barras del sistema a la selección clara/oscura efectiva usando ComponentActivity.enableEdgeToEdge.
- Scaffold entrega insets al contentPadding de los contenedores desplazables y se consumen una sola vez. No hay campos de entrada activos que requieran teclado en esta fase.

### Dependencias incorporadas

| Dependencia | Versión | Motivo |
| --- | --- | --- |
| Navigation Compose | 2.9.5 | Navegación solicitada, back stack y restauración; sin agregar serialización para cinco rutas internas sin argumentos. |
| Preferences DataStore | 1.1.7 | Preferencias pequeñas, transaccionales y locales. |
| Lifecycle ViewModel Compose / Runtime Compose | 2.9.4 | ViewModel y observación ligada al ciclo de vida; alineados con Lifecycle ya resuelto en la base Compose. |
| Coroutines Android / Test | 1.9.0 | Flow, operaciones suspendidas y pruebas deterministas; misma línea ya resuelta en el proyecto. |

Se eligieron versiones estables compatibles con la base Kotlin 2.2.10 y se validaron compilándolas. No son necesariamente las últimas disponibles; no se cambiaron AGP, Gradle, Kotlin, BOM, mínimo SDK ni número de módulos. Las dependencias son Apache-2.0 según las fuentes de licencias ya registradas en TECHNICAL_RESEARCH.md.

Consulta 2026-12-05: [Navigation](https://developer.android.com/jetpack/androidx/releases/navigation), [DataStore](https://developer.android.com/jetpack/androidx/releases/datastore) y [back stacks](https://developer.android.com/guide/navigation/backstack/multi-back-stacks). Navigation 2 está en mantenimiento; se respeta la tecnología pedida y cualquier migración queda fuera de esta fase.

### Pruebas de los fundamentos

JUnit4 y Coroutines Test verifican las seis combinaciones de tema/sistema, carga de preferencias, cambios, errores y bloqueo temporal durante guardado. Pruebas con archivos temporales reales de DataStore comprueban valores iniciales, conservación de preferencias independientes, valores desconocidos y reapertura con una nueva instancia.

La suite Compose en androidTest queda disponible para navegación, Atrás, restauración de destino/filtro, ajustes y estados de carga/error. Se compila sin ejecutarla automáticamente. No se agregaron Hilt, mocks, Robolectric, frameworks de capturas ni servicios: el contrato permite fakes de prueba por constructor y DataStore se verifica directamente en JVM.



## Principios y flujo

Un módulo :app; organización por funcionalidad, MVVM con flujo unidireccional y límites de Clean Architecture. Compose envía acciones al ViewModel; el ViewModel expone estado inmutable mediante StateFlow y usa repositorios o casos de uso cuando exista lógica que los justifique. Los adaptadores implementan contratos del dominio. El dominio no conoce ContentResolver, Room, Compose ni clientes de WhatsApp.

No crear un caso de uso por cada operación trivial ni una capa de mapeo sin necesidad. Las funcionalidades colaboran mediante contratos compartidos; ninguna pantalla consulta directamente tablas o archivos externos.

## Estructura objetivo

Bajo com.dmc.stickersfaciles, crear cada área al implementar su responsabilidad:

| Área | Responsabilidad |
| --- | --- |
| core | Modelos compartidos, contratos de acceso a medios, errores, hashes, utilidades realmente reutilizadas; más adelante persistencia y codecs locales. |
| navigation | Rutas, destinos y coordinación entre funcionalidades; transportar IDs, nunca bitmaps ni audios completos. |
| di | Composición e inyección de adaptadores; Hilt solo al justificar el grafo. |
| feature/library | Biblioteca, selección, búsqueda, favoritos, etiquetas e importación a la biblioteca. |
| feature/editor | Sesiones de edición, operaciones, borradores y renderizadores estático/animado/sonoro. No conoce WhatsApp. |
| feature/packs | Paquetes locales, orden y relaciones de pertenencia. |
| feature/whatsapp | Capacidades por cliente, validación de exportación, snapshots, proveedor, intents y estado de paquetes propios. Escaneo autorizado como adaptador de fuente externa. |
| feature/settings | Preferencias, temas y gestión de accesos concedidos. |
| feature/trash | Borrado lógico, restauración y purga diferida. |
| feature/backup | Manifiesto de respaldo, ZIP, validación y combinación transaccional. |

Usar presentation, domain y data dentro de una funcionalidad únicamente cuando tenga contenido suficiente. No duplicar repositorios ni entidades de negocio por pantalla. Evitar dependencias circulares: los contratos compartidos estables pueden vivir en core; sus implementaciones se conectan en di.

## Modelo conceptual original y extensiones futuras

- MediaAsset: identificador, SHA-256 único, ruta privada relativa, MIME detectado, tamaño y propiedades técnicas. Un archivo por contenido.
- Sticker: identidad lógica, nombre generado si corresponde, tipo, favorito, fechas y referencia visual. El tipo sonoro podrá tener referencia de audio y desfase, sin inventar un formato WhatsApp.
- Pack y PackSticker: relación muchos a muchos, orden y unicidad por par. Borrar Pack no hace cascada sobre Sticker/MediaAsset.
- Tag y StickerTag: etiquetas compartidas y relaciones únicas.
Las seis tablas de biblioteca anteriores ya se implementaron según el modelo definitivo de Fase 2. Las siguientes entidades siguen sin implementarse:

- Draft se implementó en Fase 4 mediante DraftFiles y receta versionada en archivos privados, sin tabla Room; ver sección vigente inicial.
- Trash: marca temporal de eliminación; preservar relaciones necesarias para restauración. Purga tras 30 días, diferida hasta una ejecución disponible.
- AuthorizedSource/ImportCandidate: URI de árbol concedida, documentos conocidos y candidatos pendientes; no almacenar rutas privadas de terceros.
- ExportSnapshot: identidad estable de paquete externo, versión, cliente, lista inmutable de derivados y último resultado observado. El estado externo puede ser desconocido.

El hash evita duplicados de bytes, no detecta equivalencia visual ni variantes recomprimidas. Un sticker sonoro es una composición de referencias: deduplicar cada medio y, por separado, su receta. Restaurar puede combinar metadatos sin descartar etiquetas o pertenencias; propuesta: unión de favoritos/etiquetas y preservación de conflictos de nombre con aviso, a concretar en Fase 7.

## Archivos y consistencia

Originales privados e inmutables, derivados regenerables, miniaturas y temporales separados. Persistir bytes en staging, calcular hash en streaming y publicar con operación atómica antes de confirmar referencias; reconciliar huérfanos tras interrupciones. Una transacción Room no vuelve atómicas las operaciones del sistema de archivos.

No cargar videos enteros ni todas sus imágenes en memoria. Procesar lotes con límites, cancelación y progreso. Liberar reproductores al salir y detener reproducción cuando corresponda al ciclo de vida. El autoguardado conserva recetas y referencias, no capturas gigantes del estado de UI.

## Límite WhatsApp

El editor produce composiciones y medios locales. Un adaptador de exportación construye derivados ajustados a un perfil de capacidades; un validador puro genera errores concretos. El proveedor entrega exclusivamente snapshots aprobados para exportar, con rutas y nombres permitidos, sin exponer biblioteca, borradores, audios privados ni el resto del directorio de archivos.

La pertenencia local y el paquete exportado son conceptos separados: paquetes locales ilimitados pueden requerir división por tipo/tamaño/cantidad. Mantener identificadores de exportación al actualizar y aumentar la versión de datos. La biblioteca no recibe límites de WhatsApp.

Una futura interfaz de capacidades distinguirá estático, animado y sonoro por cliente y versión, incluyendo estado desconocido. Agregar audio a una composición local no habilita exportación sonora. El transporte oficial se sustituirá o ampliará detrás de este límite si aparece una API documentada.

## Privacidad y permisos

SAF para documentos/carpetas seleccionados; retener solo lectura para fuentes de WhatsApp. Ningún permiso de almacenamiento total. Micrófono solo al grabar, notificaciones solo al habilitar avisos y cuando la versión lo requiera. No agregar estos permisos en Fase 0.

En Fase 1 se configuró allowBackup=false, con exclusiones de todos los dominios utilizados por el respaldo y la transferencia entre dispositivos, y DataStore reside en noBackupFilesDir. No se añadieron permisos. El futuro ZIP manual es independiente de Auto Backup y todavía no está implementado. Configuración basada en la [documentación de Android](https://developer.android.com/identity/data/autobackup), consultada el 2026-12-05; su comportamiento OEM se revisará manualmente.

## Pruebas previstas

Dominio: filtros, nombres, hashes, relaciones y validación de perfiles. Persistencia: consultas, migraciones y transacciones. Multimedia: fixtures pequeñas con dimensiones, duración, alpha y tamaños extremos. Integración: contrato del proveedor y pruebas reales en ambos clientes. Recuperación: procesos interrumpidos, falta de espacio, permisos revocados y ZIP corrupto. Las POC se detallan en TECHNICAL_RESEARCH.md.
