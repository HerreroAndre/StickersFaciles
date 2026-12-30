# Stickers Faciles

**Fase vigente7C — Almacenamiento y mantenimiento seguro.** Ajustes → Almacenamiento muestra bytes de archivos administrados, categorías, espacio disponible, recursos pendientes y Papelera, sin sumar dos veces los archivos compartidos. Archivos más pesados abre el detalle existente; revisión rápida o comprobación profunda solicitada, reparación con copia exacta y limpieza confirmada de caché comprobada. Temporales activos, borradores/máscaras, recuperación y snapshots permanecen protegidos. Room7, permisos y dependencias conservados. [Informe7C](docs/PHASE_7C_VALIDATION.md). Cierre automático:500JVM (476+24),0fallos/omitidas; debug/release/aislamiento correctos,4 nuevas instrumentadas solo compiladas, Lint0errores/132advertencias. APKdebug66.356.825/release32.272.297bytes. 7B ZIP aplazada expresamente; no8A. Testing manual pendiente del usuario; cifras anteriores siguientes son históricas.


**Cierre anterior7A — Papelera y restauración.** Desde Biblioteca se pueden mover stickers individualmente o en grupo; Ajustes → Papelera permite recuperarlos o confirmar su eliminación definitiva. Conserva nombre, favoritos, etiquetas, paquetes existentes y recursos compartidos. Vencimiento de30d con mantenimiento diferido; archivos todavía usados o de referencia incierta se conservan y la liberación física espera un inicio seguro. Reimportar un sticker en papelera ofrece revisarlo, sin restaurarlo silenciosamente. Room7 con migración explícita6→7 y esquemas anteriores intactos. Cierre automático:476JVM aprobadas, debug/release/aislamiento correctos,18 nuevas instrumentadas solo compiladas, Lint0errores/132advertencias. APKdebug67.133.465/release32.122.005bytes. [Informe7A](docs/PHASE_7A_VALIDATION.md). Testing manual pendiente del usuario; no ZIP, limpieza general ni7B. Las cifras y autorizaciones siguientes son históricas.

**Cierre anterior 6C.4 — detección e importación autorizada.** Buscar stickers reutiliza accesos previos y consulta imágenes indexadas en ubicaciones candidatas de Consumer/Business. Si Android requiere permiso, ofrece búsqueda opcional de imágenes, carpeta o archivos. Compartir muestra revisión y confirmación antes de guardar; imagen y sonido solo se combinan por decisión expresa en el editor compartido. No se promete acceso a favoritos, chats o asociaciones sonoras privadas. [Informe 6C.4](docs/PHASE_6C4_VALIDATION.md). Cierre automático:448JVM,0fallos, debug/release/aislamiento correctos,14 nuevas instrumentadas solo compiladas, Lint0errores/133advertencias; APKdebug67.120.421/release31.909.593bytes. Testing físico pendiente del usuario; las revisiones siguientes son históricas.

Aplicación Android personal y de portafolio para organizar una biblioteca local de stickers. Kotlin, Jetpack Compose, Material 3, MVVM y un único módulo Android. Mínimo Android 10 (API 29); namespace y applicationId com.dmc.stickersfaciles.

**Revisión30/12:** conversión optimizada sin cambiar políticaFPS: exportación simple decodifica512px y audio evita pasadasPCM/forma de onda innecesarias. Modal de progreso por etapa y tiempo transcurrido en editor/sonido/exportación; fuera/Atrás no cierran y cancelación es explícita. Sin ETA ficticia ni promesa de velocidad física; investigación de conservación de fotogramas enTECHNICAL_RESEARCH. Verificación30/12:415JVM aprobadas, debug/release/aislamiento correctos, instrumentadas solo compiladas, Lint0errores/133advertencias. APKdebug66968201/release31782009bytes; diffcheck correcto. Cifras29/12 siguientes son históricas.

**Revisión29/12:** paso1 desde Paquetes muestra solo sus stickers vinculados. Se permiten intentos de exportación con1/2 stickers, sin relleno, por solicitud expresa; WhatsApp documenta mínimo3 y su aceptación aún debe probarse. Máximo30 y tope10 paquetes publicados conservados. Tras LogcatEOS23:01 se finaliza el Ogg temporal del muxer nativo (granules/EOS/CRC, payload intacto) y se mantiene validación completa. Hostopusinfo/opusdec:48000muestras idénticas; Android/WhatsApp pendientes. Verificación29/12:407JVM aprobadas, debug/release/aislamiento correctos, instrumentadas solo compiladas; Lint0errores/133advertencias. APKdebug64977521/release31744505bytes. git diff --check correcto; cifras19/12 siguientes son históricas.

**Cierre anterior: Fase 6C.3 — auditoría y corrección de exportaciones.** Rechazo de tres animados confirmado por Logcat del usuario después de publicar y solicitar sonido; causa todavía sin determinar. Diagnóstico debug `tag:StickerExport`; errores por miembro/icono, reintento y acceso a editar. Compresión animada con más intentos acotados; nuevas salidas sonoras usan límite oficial actual256KiB, históricos conservados. [Informe6C.3](docs/PHASE_6C3_VALIDATION.md). La aceptación y reproducción de WhatsApp siguen pendientes del testing manual. Verificación automatizada19/12 correcta:383 JVM, debug/release/aislamiento, instrumentadas solo compiladas y Lint0 errores/133 advertencias. APKdebug64.941.009/release31.743.061bytes. Segundo Logcat confirma apertura de AAC/M4A; se añade lectura de duración AAC con MediaMetadataRetriever conforme al validador oficial y diagnóstico de reutilización/fallback. No se declara resuelto el rechazo.

**Cierre anterior: Fase 6C.2 — fondo automático estático disponible en producción y animado experimental, ambos offline. [Informe 6C.2](docs/PHASE_6C2_VALIDATION.md).** 340 JVM aprobadas (306 anteriores+34), Lint0 errores/141 advertencias, debug/release/aislamiento correctos; instrumentadas solo compiladas. APKdebug66.605.817/release31.691.465bytes. Inferencia/calidad Android pendientes de pruebas manuales; no se confunden con compilación o pruebas sintéticas. Motor único U2NETP/LiteRT2.1.0, máscaras suaves, Comparar/Aplicar/Cancelar, historial conjunto y borradoresv5 temporales compatibles con v1–v4. Sonido y exportación6C.1 conservados.

**Cierre anterior: Fase 6C.1 — exportación sonora habilitada por autorización expresa para uso y pruebas manuales. 306 JVM aprobadas, Lint0 errores/138 advertencias, debug/release/aislamiento correctos. [Informe 6C.1](docs/PHASE_6C1_VALIDATION.md).** Estáticos y animados pueden tener sonido opcional y usar los mismos flujos de exportación. Disponibilidad separada de compatibilidad física, todavía no verificada. Se conservan Room v6, Biblioteca, borradores, originales y snapshots históricos. Pruebas manuales a cargo del usuario; Codex ejecuta verificaciones automatizadas y solo compila instrumentadas.

Fase 4A aprobada. U2NETP/LiteRT genéricos pasan a producción en6C.2 por autorización expresa; la interfaz experimental anterior y POC-01/02/03/04 permanecen debug. SAF3E y validación física siguen pendientes. El usuario realiza el testing manual durante las etapas; Codex compila instrumentadas sin ejecutarlas. Se conservan los borradores estáticos v1/v2, originales, importación y exportación estática; los animados usan v3 y Room migra de v4 a v5.

## Funcionalidades implementadas

- Importación individual y múltiple desde el selector oficial de documentos de Android: PNG, JPEG, WebP estático/animado y GIF compatible con ImageDecoder.
- Validación del contenido, clasificación y metadatos; archivos originales privados e inmutables y deduplicación SHA-256 mediante streaming.
- Progreso por archivo, cancelación y resumen de importados, duplicados y posiciones fallidas; un error no descarta todo el lote.
- Biblioteca persistida en Room: cuadrícula adaptable, búsqueda por nombre/etiqueta/paquete, tipos, favoritos y filtros combinables.
- Primer fotograma detenido en cuadrícula; animación en detalle iniciada por el usuario y detenida al salir o al pasar a segundo plano.
- Nombre, favorito, etiquetas y organización individual o múltiple mediante pulsación prolongada.
- Etiquetas: crear, renombrar, eliminar y asignar/quitar; nombres equivalentes normalizados únicos.
- Paquetes: crear, renombrar, previsualizar, elegir contenido, reordenar con Subir/Bajar y eliminar con confirmación conservando stickers y archivos.
- Temas claro/oscuro/automático y colores dinámicos persistidos con DataStore, conservados de Fase 1.
- Procesamiento local, recursos en español, sin cuentas, publicidad, servidores ni acceso total al almacenamiento. Permiso opcional de imágenes para búsqueda recurrente; carpeta, archivos y Compartir siguen disponibles sin él. Auto Backup desactivado.

La eliminación automática estática se encuentra en Fondo → Eliminar fondo, también en release. La animada ofrece procesamiento provisional experimental por fotograma del fragmento, hasta120 fotogramas; requiere evaluar calidad y rendimiento reales. Originales y audio se conservan; ZIP sigue fuera de alcance; la papelera está implementada en7A. La exportación sonora está habilitada desde 6C.1. Los stickers con sonido local ya se editan y guardan en Biblioteca. El editor animado está implementado y su validación física sigue pendiente. El filtro Sonoros está disponible sin contenido ficticio. La eliminación utiliza la papelera de30 días de7A, con restauración y confirmación de borrado definitivo.

## Editor estático

Desde Crear puedes seleccionar una imagen mediante el selector oficial, elegir un estático de Biblioteca o continuar un borrador. Editar como copia también está disponible en el detalle. Solo PNG/JPEG/WebP estáticos, validados por contenido.

Incluye lienzo con transparencia/zoom/desplazamiento, recorte libre/1:1/original, giro/volteo/tamaño, máscara de borrado/restauración, texto/emojis locales, bordes por alfa, capas y deshacer/rehacer. Fondo original conservado por defecto. Fondo → Eliminar fondo permite procesar, cancelar, comparar, aplicar y retocar. Modelo/runtime locales desde la instalación, sin descarga ni cuenta; CPU en procesos64bits arm64-v8a/x86_64, errores recuperables y editor manual disponible en otros equipos.

Borradores privados versionados, autoguardado y respaldo recuperable, sin modificar originales. Guardar crea un PNG en Biblioteca como entidad nueva, con nombre/favorito/etiquetas/paquetes; bytes idénticos se deduplican. Guardar y exportar abre el sistema existente y requiere completar un paquete válido, sin publicación automática.

Base manual aprobada: [PHASE_4_VALIDATION.md](docs/PHASE_4_VALIDATION.md). Experimento/guía física/diagnóstico: [PHASE_4B_VALIDATION.md](docs/PHASE_4B_VALIDATION.md). Dependencia incorporada en4B y reutilizada en producción6C.2: LiteRT2.1.0 CPU; sin permisos nuevos; 4B mantuvo Room v4. Sus borradores leen v1/v2, máscara por hash y respaldo sin destruir originales. CPU fuera de main; llamadas nativas canceladas pueden terminar, pero sus resultados se descartan. Medición histórica de 4B: APK debug 64.253.158 bytes (LiteRT arm64-v8a/x86_64; 32 bits sin garantía), release 5.550.874 bytes sin modelo/runtime. La corrección Lint API 29/30 previa se conserva. Para diagnóstico: Android Studio → Logcat → tag:StickerSegmentation. No se han ejecutado pruebas físicas ni inferencia del modelo.

## Editor animado

Crear → Sticker animado permite elegir MP4, GIF/WebP o un animado de Biblioteca, con guía previa de límites y Más información. El original se copia a un borrador privado. La línea temporal muestra fragmento, posición y duración resultante; incluye miniaturas acotadas, búsqueda, extremos y alternativas accesibles. Velocidades sencillas, reproducción/pausa/repetición, recorte/giro/volteos, texto/emojis y borde. Tamaño y capas son opciones secundarias.

El lienzo muestra frames editados y comparte renderer con la salida. Preview reducida, procesamiento fuera de main, cancelación y autoguardado; historial conjunto de 40 recetas. Borradores animados v3 con checksum/respaldo, sin convertir estáticos v1/v2. Guardar crea WebP animado en Biblioteca con deduplicación física y nueva identidad; nombre opcional, favorito, etiquetas y paquetes. Fondo → Eliminar fondo procesa el fragmento con máscaras temporales por fotograma; preview explícita conjunta, comparación y guardado WebP real sin repetir inferencia. Función experimental hasta evaluar calidad; no incluye retoque manual que siga sujetos. Cambiar selección fuera de cobertura requiere aceptar conservar el fondo original y reprocesar. Sonido opcional desde la herramienta compartida de6B.

Exportación desde Biblioteca, selección, Paquetes y Guardar y exportar: paquetes homogéneos estáticos/animados de 3–30, división conservando orden, icono estático y revisión antes de publicar/enviar. Un medio de más de diez segundos requiere recorte explícito. El proveedor y administrador existentes mantienen versiones/históricos/estados por cliente; cambiar el tipo requiere otra identidad.

Verificación: 182 JVM aprobadas, Lint 0 errores/119 advertencias, debug/release/aislamiento correctos; nueve casos nuevos de integración/migración instrumentados compilados sin ejecutar. APK medidos: debug 65.825.422 bytes, release 5.826.934 bytes. Sin dependencias o motores nuevos. Guía, arquitectura, archivos y recorridos pendientes en [PHASE_5B_VALIDATION.md](docs/PHASE_5B_VALIDATION.md).

## Motor animado y laboratorio debug (5A)

En debug: Crear → Laboratorio de animaciones · POC-02. Antes de elegir un archivo se muestran formatos y límites separados de entrada, resultado local y WhatsApp. Permite recortar tiempo, cambiar velocidad, consultar miniatura, generar y reproducir WebP animado o cancelar. No pide FPS ni parámetros de compresión. No guarda en Biblioteca ni publica paquetes.

Única dependencia nueva de 5A: gifdecoder 5.0.9 Java, MIT y avisos incluidos; sin Glide completo, FFmpeg, Media3 o JNI/NDK nuevos. La plataforma comprime frames reales y el motor los combina en WebP animado validado. La evaluación host usa herramientas oficiales libwebp solo bajo build; no acredita codecs Android. Precisión MP4, calidad, fluidez y recursos en teléfono pendientes de Fase 6.

APKs finales de 5A: debug 63.899.198 bytes, release 5.634.178 bytes. Evaluación host: WebP real de 3 imágenes/400 ms/326 bytes con alfa verificado; no es ejecución del encoder Android. Diez pruebas instrumentadas del motor y suite anterior compiladas, sin ejecutar.

Guía, presupuestos, licencias, evidencia e inventario en [PHASE_5A_VALIDATION.md](docs/PHASE_5A_VALIDATION.md). La segmentación automática animada queda como evaluación documental, sin modificar el experimento 4B.

## Sonido en el editor compartido (6B)

Crear → Sticker sonoro permite elegir imagen/animación y abre el mismo editor con Sonido. También se puede añadir desde un estático, animado, copia de Biblioteca o borrador. Grabar, importar audio, extraer deMP4 o Usar sonido delvideo (por decisión explícita). Guía previa deformatos/límites, recorte y volumen; valores exactos y sincronización como opciones secundarias. Onda de muestras reales, escucha/preview conjunta, reemplazo/quitar y Aplicar/Cancelar. Permiso demicrófono solo al pulsarGrabar; máximo30s y parada al salir/ON_STOP.

Historial conjunto40 estados y autoguardado. Borradores sonorosv4 con hash/respaldo; anterioresv1/v2/v3 conservados y no convertidos innecesariamente. Guardar crea identidadnueva con visual yWAV independientes, deduplicación física, favorito/etiquetas/paquetes; el tipo visual sigue estático/animado. Indicador/filtro deaudio y reproducción explícita endetalle, nunca enminiaturas.

Preview local mantiene la última imagen si sonidoes máslargo; si animaciónes máslarga continúa ensilencio. Repetición delciclo completo opcional. No se declara precisión física comprobada ni equivalencia con loops externos.

Desde 6C.1, conversión, publicación, alta y lectura sonora están habilitadas por autorización expresa. Opus preferido; AAC alternativo solo tras validación completa y sin edit lists incompatibles. Límite 10s/1.000.000bytes, parámetros automáticos. Los flujos existentes admiten miembros con/sin audio, con tipo visual homogéneo. Copia sin sonido únicamente tras confirmación, con otra identidad externa y sin modificar Biblioteca o historia. Versiones de clientes y reportes Business son orientativos; la reproducción física sigue sin comprobarse. Sin dependencias nuevas; RECORD_AUDIO genérico autorizado enrelease, POC/ML continúandebug. Informe en [PHASE_6B_VALIDATION.md](docs/PHASE_6B_VALIDATION.md), recorridos pendientes en [PHASE_6C_TEST_PLAN.md](docs/PHASE_6C_TEST_PLAN.md).

## Motor sonoro y POC-04 (registro 6A)

En debug: Crear → Laboratorio sonoro. Importar audio/video con pista compatible o grabar con permiso de micrófono solicitado al pulsar. Elegir fragmento/volumen, preparar onda real de muestras y reproducir por acción propia; sincronización mediante silencio/recorte en Más información. Formatos/límites guiados y canales/bitrate automáticos. Entrada hasta 256MiB, salida local hasta30s; perfil WhatsApp separado hasta10s/1.000.000bytes. No guarda en Biblioteca ni borradores; integración definitiva reservada para6B.

POC-04 prepara dibujos y tonos propios, sin compartir grabaciones/importaciones: paquetes estático y animado homogéneos de tres miembros, tercero sin sonido; Opus obligatorio y M4A solo si supera estructura/decodificación. Solicitud de alta y consulta independientes por Consumer/Business, sin inferir reproducción por retorno del intent. El proveedor y la interfaz experimental están ausentes de release. Desde6B, el grabador genérico y RECORD_AUDIO pertenecen a producción. El bloqueo histórico del proveedor de producción queda sustituido por la activación autorizada en 6C.1; POC-04 permanece independiente en debug.

Evidencia host Opus real: 6.365bytes/1s/51 paquetes, 48.000 muestras decodificadas mediante herramientas oficiales; no acredita MediaCodec/MediaMuxer Android ni clientes. No se agregaron dependencias Android. APK finales: debug65.621.434/release5.892.478bytes. Clasificación de requisitos, recuperación, advertencias, inventario y pendientes en [PHASE_6A_VALIDATION.md](docs/PHASE_6A_VALIDATION.md); arquitectura preparada documentalmente para6B, sin implementarla.

## Fuentes de WhatsApp y WhatsApp Business

Desde WhatsApp → Buscar stickers se detectan Consumer y Business independientemente. Se reutiliza primero el acceso válido; MediaStore consulta solo ubicaciones candidatas y puede omitir archivos no indexados. La búsqueda opcional pide imágenes solo al pulsar su acción: READ_EXTERNAL_STORAGE en API29–32, READ_MEDIA_IMAGES en33 y acceso completo/parcial en34+. Sin acceso parcial permanente ni promesa de detección total. También puedes autorizar carpeta o seleccionar archivos. Se comprueban fuentes y concesiones previas; si falta autorización, una explicación breve precede al selector oficial con la ubicación candidata sugerida. La sugerencia no concede acceso ni garantiza que Android abra allí. Se contemplan ubicaciones modernas/heredadas y volúmenes compatibles; un ancestro autorizado solo permite buscar la carpeta concreta de stickers.

La fuente anterior se conserva hasta validar la lectura y enumeración del reemplazo. Hay estados por cliente, reintentos de la operación fallida y espera/ejecución reales de WorkManager. El acceso temporal permite importar ahora, sin prometer detección periódica. Importar stickers manualmente abre documentos múltiples con sugerencia por cliente y reutiliza el importador de Biblioteca, sin crear una fuente permanente. Selección, importación, ignorado, avisos y desvinculación conservan sus garantías previas.

Diagnóstico debug sin URI ni datos personales y procedimiento físico breve en [PHASE_3E_VALIDATION.md](docs/PHASE_3E_VALIDATION.md). El laboratorio conserva el selector anterior para comparar. MediaStore y recepción compartida están incorporados en6C.4; limpieza general no implementada. Desde otra app compatible: Compartir → Stickers Faciles → revisar/seleccionar → Guardar selección, o Editar juntos para un visual y un audio. MP4 continúa en el editor; no incorpora audio automáticamente. Hasta30 archivos/256MiB por archivo/512MiB por revisión compartida, sin modificar originales. El sonido interno de un sticker de WhatsApp no se reconstruye si no existe una asociación accesible documentada.

Ajustes permite activar detección por cliente, intervalo de 15/30/60/180/360 minutos, revisión al abrir y avisos. Intervalo inicial: 30 minutos; automático y avisos desactivados hasta elegirlos. Android puede retrasar las revisiones por batería, Doze y restricciones; no es detección en tiempo real. La detección nunca importa sin selección.

Room v2 migra explícitamente desde v1 y conserva los datos previos. Escaneos por lotes recuperables, hashes y decisiones persistidos, notificación agrupada opcional y miniaturas sin reproducción automática. La periodicidad y los avisos aún requieren las pruebas reales aplazadas.

## Exportación estática a WhatsApp

Desde Biblioteca (detalle o selección múltiple), Paquetes o WhatsApp → Exportaciones propias: completar selección, confirmar exclusión de animados/sonoros, configurar nombre/editor/emojis/icono y revisar división. Preparar snapshots privados, revisar imágenes derivadas y confirmar exposición/adición por cliente.

PNG/JPEG/WebP estático se adaptan sin recortar a WebP 512 × 512 con transparencia y hasta 102400 bytes. Se preservan orientación, proporciones y originales. Copia sin recomprimir cuando ya cumple; en otro caso compresión nativa acotada con aviso de calidad. Paquetes de 3–30; las partes finales se redistribuyen sin relleno.

Room v3, migración no destructiva v2→v3 y archivos independientes. Proveedor definitivo protegido, autoridad com.dmc.stickersfaciles.stickers. Preparados privados separados de publicados, con perfil conservador de diez publicados. Estados Consumer/Business independientes; lanzar o retornar del intent no confirma alta. No se ejecutaron exportaciones reales por el agente.

La incorporación a paquetes existentes, preparación de versiones, historial, restauración, retiro local y republicación se administran desde WhatsApp → Administrar exportaciones. Detalles, fuentes, garantías y recorridos de Fase 6 en [PHASE_3C_VALIDATION.md](docs/PHASE_3C_VALIDATION.md).

## Administración y versiones

Administrador con búsqueda/filtros, resumen de plazas y detalle/historial. Actualizar mantiene el ID externo y crea una preparación privada con metadatos congelados. Revisa y confirma antes de cambiar la versión publicada. Agregar/quitar/reordenar no modifica Biblioteca ni originales.

Room v4 migra de forma explícita desde v3; conserva todos los esquemas y datos anteriores. Los paquetes migrados necesitan revalidación al abrir el administrador. El proveedor mantiene el catálogo vigente y sirve recursos históricos publicados e íntegros mediante nombres inmutables, incluso después del retiro local.

Retirar libera una plaza del perfil conservador de diez y requiere confirmación. No elimina el paquete remotamente de WhatsApp. Republicar requiere integridad y plaza. Restaurar una versión histórica crea otra superior; no se purgan archivos.

Las observaciones de ambos clientes permanecen independientes y separadas del resultado del intent. Estar agregado no demuestra que se cargó una versión nueva; la versión externa sigue desconocida. Reintentos siempre por acción del usuario, sin WorkManager ni apertura automática.

Garantías, limitaciones y recorridos reales aplazados: [PHASE_3D_VALIDATION.md](docs/PHASE_3D_VALIDATION.md).

## Laboratorio de WhatsApp (solo debug)

Desde WhatsApp → Laboratorio de WhatsApp:

- POC-01: tres figuras propias generadas al pulsar Preparar, proveedor aislado de lectura, alta/consulta por cliente y segunda versión experimental.
- POC-03: carpetas SAF independientes por cliente, lectura persistida/revocación, escaneo manual, comparación por SHA-256 e importación seleccionada mediante Fase 2.
- El laboratorio no exporta paquetes de biblioteca ni sincroniza automáticamente. Su proveedor permanece fuera de release; las funciones definitivas viven separadas en main.
- Procedimientos y tabla de resultados pendientes en [PHASE_3A_VALIDATION.md](docs/PHASE_3A_VALIDATION.md).

## Compilación y verificación

Android SDK con compileSdk 37; Gradle 9.6.0 y JDK 25 solicitado para el daemon. El proyecto conserva AGP 9.5.3, Kotlin/Compose plugin 2.2.10 y BOM 2026.02.01. local.properties es específico de cada equipo y no se publica.

```powershell
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:assembleDebugAndroidTest :app:verifyReleasePocIsolation :app:lintDebug --console=plain
```

Los resultados siguientes son históricos; prevalece el informe 6B para el estado vigente.

Resultado final de Fase 2: build correcto; **30 passed, 0 skipped, 0 failed** en pruebas unitarias. El APK instrumentado se compiló, sin ejecutarlo. No se iniciaron emuladores ni se realizaron pruebas manuales/visuales, instalaciones o POC.

Fase 3B: build debug y APK instrumentado correctos, **55 pruebas JVM aprobadas**, sin ejecutar instrumentadas. Se conserva la suite de Fases 1/2/3A. La tarea `.\gradlew.bat :app:verifyReleasePocIsolation` construye y examina el APK release para comprobar ausencia del laboratorio; verificación superada. Fase 3A no añadió dependencias. Fase 3B incorpora WorkManager 2.10.5, sin actualizar otras versiones directas.

Fase 3C: secuencia solicitada completa correcta, **68 pruebas JVM aprobadas** (55 previas + 13 nuevas), APK instrumentado compilado sin ejecución y proveedor definitivo/aislamiento experimental comprobados en release, con Lint habilitado. Quince nuevos casos instrumentados quedan preparados para Fase 6. Sin nuevas dependencias.

Fase 3D: **84 pruebas JVM aprobadas** (68 previas + 16 nuevas), trece casos instrumentados nuevos compilados sin ejecución y verificación debug/release/Lint/aislamiento correcta. Sin dependencias nuevas; Room v4 con cadena no destructiva y todos los esquemas anteriores conservados.

Room 2.8.5 y KSP 2.3.15 se agregaron mediante el catálogo de versiones, sin cambiar versiones directas existentes. ImageDecoder es una API de plataforma disponible antes de nuestro mínimo y evita un motor multimedia adicional. Fuentes y licencias en [ARCHITECTURE.md](docs/ARCHITECTURE.md).

La biblioteca y los medios residen en noBackupFilesDir. Los huérfanos se apartan en recovery sin purga; su revisión y la gestión de espacio siguen pendientes. La app informa medios faltantes y permite repararlos reimportando el mismo contenido. No existe una transacción atómica conjunta entre disco y Room.

## Documentación

- [Exportación sonora habilitada 6C.1](docs/PHASE_6C1_VALIDATION.md)
- [Editor sonoro e integración preparada6B](docs/PHASE_6B_VALIDATION.md)
- [Plan de testing6C, no ejecutado](docs/PHASE_6C_TEST_PLAN.md)
- [Recuperación y validación del motor sonoro 6A](docs/PHASE_6A_VALIDATION.md)
- [Requisitos](docs/REQUIREMENTS.md)
- [Arquitectura y modelo definitivo de Fase 2](docs/ARCHITECTURE.md)
- [Investigación histórica y POC propuestas](docs/TECHNICAL_RESEARCH.md)
- [Hoja de ruta y autorizaciones](docs/ROADMAP.md)
- [Progreso, inventario e informe de cierre](docs/PROGRESS.md)
- [Evidencia y pruebas acumuladas para Fase 6](docs/PHASE_2_VALIDATION.md)
- [POC-01/POC-03 y validación puntual de Fase 3A](docs/PHASE_3A_VALIDATION.md)
- [Fase 3B: migración, detección y pruebas acumuladas](docs/PHASE_3B_VALIDATION.md)
- [Fase 3C: exportación, snapshots, proveedor y validación pendiente](docs/PHASE_3C_VALIDATION.md)
- [Fase 3D y cierre completo de Fase 3](docs/PHASE_3D_VALIDATION.md)
- [Instrucciones para agentes](AGENTS.md)

Fase 3C desarrollada en feature/phase-3, conservando las fases previas y el laboratorio solo debug. Sin commits, push, distribución ni vinculación de cuentas. La licencia del código propio sigue pendiente antes de distribuirlo. El informe de 3A no se extrapola al proveedor definitivo ni a la detección de 3B. 3D autorizada e implementada. Fase 4 autorizada e implementada en su alcance manual; cierre íntegro pendiente de decisión sobre segmentación y validaciones documentadas. Fase 5 requiere autorización expresa.
