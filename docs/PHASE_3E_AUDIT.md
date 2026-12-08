# Fase 3E — Auditoría de acceso e integración con WhatsApp

Fecha de consulta y cierre documental: **2026-12-08**, America/Buenos_Aires. Rama comprobada: **feature/phase-3**, HEAD local **a81c645**, árbol inicialmente limpio.

**Alcance:** investigación, auditoría y propuesta exclusivamente. Fase 3D revisada documentalmente según el usuario; compilación correcta y 84 pruebas unitarias aprobadas como evidencia previa. No se implementan correcciones, no se cambia Room, proveedor, permisos, dependencias ni versiones; no se elimina nada. Implementación de 3E pendiente de autorización expresa. Fase 4 no iniciada.

## Lectura, método y categorías de evidencia

Leídos AGENTS.md, README.md, REQUIREMENTS, ARCHITECTURE, ROADMAP, PROGRESS, TECHNICAL_RESEARCH y validaciones 2/3A/3B/3C/3D. Sus referencias históricas a 3D pendiente o autorización exclusiva anterior quedan subordinadas a la solicitud actual de investigación; no se reescriben los registros históricos.

Inspección mediante MCP de Android Studio: código/buffers, manifiestos, recursos, Gradle, inventario de source sets, referencias y pruebas relevantes. Git solo en lectura para rama, estado e historia. Investigación pública por navegador y consulta de código público a GitHub. No se descargaron APK ni se descompiló código propietario. Se aplicó la guía del IDE android-permissions-security a la revisión documental, respetando la prohibición de cambios y el contrato externo de WhatsApp.

Categorías usadas en todo el informe:

- **[C] Verificada en nuestro código:** comportamiento estático inspeccionado; no acredita ejecución Android.
- **[O] Documentada oficialmente:** API o documentación del propietario. Las descripciones comerciales se identifican como tales.
- **[E] Verificada en código fuente externo:** implementación pública concreta; no demuestra compatibilidad en nuestro dispositivo.
- **[D] Observada en dispositivo:** aquí únicamente comportamiento **informado por el usuario**, sin observación directa del agente.
- **[H] Hipótesis pendiente de validación:** incluye decisiones de diseño propuestas y comportamientos no reproducidos.
- **[N] No soportada:** afirmación no sustentada por las fuentes revisadas o capacidad sin contrato público aplicable; no prueba inexistencia universal.

Fuentes consultadas el 2026-12-08, enlazadas junto a cada tema y en el registro final. Las ramas main son mutables; no se presenta su contenido como código de una versión instalada. No hay dispositivo, Android ni versión de WhatsApp identificados.

## 1. Diagnóstico del problema actual

**Conclusión:** la causa exacta sigue abierta. Sí se confirma una carencia de vinculación guiada y diagnóstico en nuestra UI. No hay evidencia de que Android prohíba de forma general la carpeta indicada.

[D] El usuario precisó durante esta auditoría: al pulsar **«Usar esta carpeta»**, el selector quedaba estancado; debía salir manualmente y no se guardaba la selección. No informó un botón deshabilitado, un mensaje posterior de nuestra app ni resultado comparativo actual en el laboratorio. No convertir este dato en «carpeta invisible» o «permiso persistido rechazado».

[H] El síntoma es compatible con un flujo que no alcanza la entrega del resultado. Podría intervenir el selector/proveedor, su confirmación, carga o interacción del dispositivo. También hay que comprobar si realmente volvió la app y qué callback recibió. Sin esa evidencia no se confirma un defecto OEM, un ANR, un error de permisos ni una regresión de nuestra app.

[C] En producción la cadena es:
WhatsAppScreen → StartActivityForResult → RESULT_OK + URI → IntegrationViewModel.link → RoomSyncRepository.link → normalizedTree → persistencia ofrecida → SafDocuments.access → registro de fuente → solicitud de escaneo.
Salir/cancelar el selector no llama link. Una excepción posterior a un resultado válido muestra error genérico.

[O] Las restricciones SAF documentadas desde Android 11 afectan raíces de almacenamiento, Download como árbol, Android/data y Android/obb. **Android/media no figura en esa prohibición general**; la documentación también lo identifica como almacenamiento compartido. Esto no garantiza que cualquier proveedor o fabricante exponga cada subcarpeta. [Android 11](https://developer.android.com/about/versions/11/privacy/storage), [almacenamiento compartido y acceso total](https://developer.android.com/training/data-storage/manage-all-files).

### Separación de fallos

| Caso | Evidencia actual y punto de diagnóstico | Qué permitiría distinguirlo |
| --- | --- | --- |
| Carpeta no visible | [H] No es lo descrito por el usuario. | Captura del selector y proveedor activo; existencia mediante una herramienta elegida legítimamente por el usuario. |
| Botón deshabilitado por selector | [H] No confirmado. Nuestra app no controla ese botón. | Captura antes/después de entrar en la carpeta; mensaje del sistema. |
| Pulsación sin completar selección | [D] Sí, informado; causa [H]. | Vídeo breve y callback/actividad enfocada, si hace falta Logcat acotado. |
| Seleccionable pero rechazada por app | [H] Posible después del retorno; no demostrado en este caso. | RESULT_OK, URI presente, flags y etapa exacta de validación fallida. |
| Lectura concedida sin persistencia | [C] Admitido como TEMPORARY; no debería impedir el enlace por sí solo. | Comparar concesiones reales antes/después y tras reabrir. |
| Carpeta accesible, cero archivos | [C] Ambos escáneres leen solo hijos directos; elegir un padre puede producir este resultado. | Conteos de documentos, directorios y archivos; no interpretar fallo de query como vacío. |
| Archivos encontrados pero no importados | [C] Bytes/decoder, archivo cambiante, duplicados o decisiones previas pueden excluir candidatos. | Revisar estados UNSUPPORTED/RETRY/INACCESSIBLE/DUPLICATE/IGNORED y resumen de importación. |

Una raíz legible no demuestra que sus hijos puedan enumerarse o abrirse. Una concesión persistida tampoco garantiza que el proveedor siga disponible. Estos hitos deben comprobarse por separado.

## 2. Comparación estricta entre 3A y 3B

Referencias locales: [TreeSourceAccess](../app/src/debug/java/com/dmc/stickersfaciles/feature/whatsapp/lab/TreeSourceAccess.kt), [TreeScanner](../app/src/debug/java/com/dmc/stickersfaciles/feature/whatsapp/lab/TreeScanner.kt), [LabScreen](../app/src/debug/java/com/dmc/stickersfaciles/feature/whatsapp/lab/LabScreen.kt), [SafDocuments](../app/src/main/java/com/dmc/stickersfaciles/feature/whatsapp/data/SafDocuments.kt), [SourceScanner](../app/src/main/java/com/dmc/stickersfaciles/feature/whatsapp/data/SourceScanner.kt), [RoomSyncRepository](../app/src/main/java/com/dmc/stickersfaciles/feature/whatsapp/data/RoomSyncRepository.kt), [IntegrationViewModel](../app/src/main/java/com/dmc/stickersfaciles/feature/whatsapp/IntegrationViewModel.kt), [WhatsAppScreen](../app/src/main/java/com/dmc/stickersfaciles/feature/whatsapp/WhatsAppScreen.kt).

Todo el cuadro es [C].

| Aspecto | Laboratorio 3A actual | Producción 3B actual | Consecuencia |
| --- | --- | --- | --- |
| Selector/contrato | StartActivityForResult + ACTION_OPEN_DOCUMENT_TREE | Iguales | No se cambió a GET_CONTENT ni a un selector de fotos. |
| Flags solicitados | READ + PERSISTABLE | Iguales | Sin escritura; no se exige un permiso general. No agregar WRITE como supuesto arreglo. |
| Resultado | Solo RESULT_OK con cliente y URI | Igual | La cancelación no guarda fuente. |
| URI inicial | Ausente | Ausente | Ambos requieren navegación. Carencia compartida, no regresión de 3B. |
| Validación URI | content + isTreeUri | content + isTreeUri, sin query/fragment; reconstruye árbol con autoridad + treeDocumentId | Mayor rigor en producción; analizar URI devuelta antes de atribuirle incompatibilidad. |
| Autoridades | Sin lista fija | Sin lista fija | No se exige com.android.externalstorage.documents para aceptar concesiones. |
| Nombre/raíz | Query de DISPLAY_NAME | Query de DISPLAY_NAME y MIME_TYPE, exige MIME_TYPE_DIR | Diferencia relevante ante proveedor incompleto o documento incorrecto. |
| Persistencia | takePersistable si retorno la ofrece; captura SecurityException | Igual, sobre árbol normalizado | Se permite lectura temporal; Android/proveedor deciden si ofrecen persistencia. |
| Comprobación persistida | Igualdad URI exacta | Normalización de árboles antes de comparar | Mejora equivalencias; no interpreta permisos de un ancestro como permiso exacto de un subárbol. |
| Guardado | Properties + AtomicFile; guarda antes de comprobar acceso | Comprueba acceso antes de reemplazar fuente en Room | 3A puede mostrar una fuente guardada pero ilegible; eso no es una vinculación efectiva. |
| Liberación | Otro cliente/laboratorio y protección de fuentes de producción | Fuentes restantes y dueño adicional debug | Se intenta no revocar acceso compartido. |
| Escaneo | Manual dentro de sesión | Trabajo solicitado a WorkManager | «Encolado» no equivale a «escaneando». Diferencia posterior al enlace. |
| Enumeración | Solo hijos directos; hasta 1000 | Solo hijos directos; ventanas de 25 y checkpoint | No hay recursión en ninguno. |
| Bytes/validación | Hasta 32 MiB por archivo; inspectMedia | Sin ese límite experimental; inspectMedia, metadatos antes/después | No hay filtro por ruta WhatsApp ni exigencia de paquete exportable. |
| Decisiones | Informe en memoria y hashes | Candidatos/decisiones persistidos por hash | Cero pendientes no implica cero archivos. |
| Automático | No existe | Solo con acceso persistido y opt-in | No promover concesiones temporales a detección duradera. |
| Errores | Estados de acceso + fallo general | Estados persistidos + booleano genérico de operación | Faltan errores por etapa y por cliente en UI. |

[C] No hay blacklist de Android/media, comprobación del nombre «WhatsApp Stickers», filtro de autoridad de WhatsApp ni validación de firma del cliente en esta cadena de importación. La visibilidad de paquetes es un asunto distinto de poder leer sus archivos.

[C] Manifest main: POST_NOTIFICATIONS, permiso propio EXPORT_WRITE signature y consultas específicas Consumer/Business. Sin READ_EXTERNAL_STORAGE, READ_MEDIA_IMAGES, MANAGE_EXTERNAL_STORAGE, QUERY_ALL_PACKAGES ni requestLegacyExternalStorage. Manifest debug añade laboratorio privado y proveedor experimental, no permisos generales de lectura. La protección del proveedor exportador **no restringe el selector SAF**.

## 3. Regresiones posibles y carencias confirmadas

| Hallazgo | Clasificación | Evaluación y prioridad |
| --- | --- | --- |
| MIME de raíz obligatorio en producción | [C] diferencia; [H] causa | Si el proveedor no devuelve tipo de directorio, 3A consulta el nombre pero 3B rechaza. Comprobar cursor antes de relajar validación. No aceptar un archivo como árbol. |
| URI con query/fragment o forma no habitual | [C] se rechaza/normaliza; [H] incompatibilidad | No hay URI real para confirmar. Mantener árbol original y canónico distinguibles en diagnóstico futuro, sin registrar datos personales. |
| 3A conserva configuración aun si access falla | [C] | Puede explicar una apariencia de mayor éxito del laboratorio. Comparar lectura/listado reales, no solo nombre guardado. |
| No se migran fuentes experimentales a producción | [C], decisión deliberada | Puede explicar nueva solicitud de permiso. No explica por sí sola un selector que permanece abierto. |
| Solicitud de escaneo mediante worker | [C], diferencia deliberada | Puede demorar candidatos; no puede deshabilitar un botón externo antes del callback. |
| Sin URI inicial ni resolución de ubicaciones | [C], compartido | Defecto UX confirmado respecto del objetivo nuevo. No se presenta como algo perdido desde 3A. |
| Reintentar llama vm.retry | [C] | Reinicia observación del snapshot; no vuelve a ejecutar link ni abre selector. Recuperación insuficiente para este error. |
| Un único error/busy para ambas fuentes | [C] | Pierde la etapa y el cliente causante. Mantener fuente independiente también durante vinculación. |
| Mensaje temporal «concede persistencia» | [C] | El usuario no controla una casilla universal de persistencia. Reemplazar por explicación real y alternativa. |
| Concesión de ancestro no reutilizada automáticamente | [C] | Oportunidad de simplificación; no hay prueba de fallo con una concesión exacta. |

[C] Historia local consultada: 5280684 corresponde al laboratorio; 36d87e6 a importación/sincronización; f035116 a exportación; a81c645 es HEAD. El diff estadístico 5280684→HEAD no muestra cambios en LabScreen o TreeScanner y sí en TreeSourceAccess y el punto de composición, relacionados con propiedad compartida de concesiones según código actual. Los archivos definitivos se añadieron después. No se afirma una regresión histórica concreta basándose solo en títulos de commits.

[H] Para el síntoma nuevo, priorizar demostrar si se entrega el resultado. Las diferencias de MIME/normalización actúan **después** de ese hito; no asumir que son la causa del estancamiento.

## 4. Investigación estricta de Sticker.ly

Aplicación: **com.snowcorp.stickerly.android**, NAVER Z. [Ficha oficial](https://play.google.com/store/apps/details?id=com.snowcorp.stickerly.android&hl=en) consultada el 2026-12-08, con actualización mostrada **1 de diciembre de 2026**. No se obtuvo versión binaria instalada ni targetSdk/minSdk verificables. No se ejecutó en dispositivo.

[O, declaración comercial] La ficha documenta creación desde fotos/vídeos, animaciones, catálogo, paquetes y exportación a WhatsApp/Telegram. Declara acceso opcional a archivos/medios en sistemas antiguos, fotos/vídeos en recientes y notificaciones. Su texto solapa Android 13 en los dos grupos: no es un manifiesto ni prueba de permisos exactos. [Sitio oficial](https://sticker.ly/) presenta elegir imágenes, editar y añadir el paquete a WhatsApp.

| Pregunta | Conclusión |
| --- | --- |
| ¿Cómo obtiene contenido? | [O] Fotos/vídeos seleccionados y contenido de su propio servicio/catálogo. |
| ¿Detecta automáticamente stickers recibidos? | [N] No se verificó esa capacidad en las fuentes consultadas. No confundir catálogo con detección local. |
| ¿Exige carpetas manuales? | [H] No hay evidencia suficiente para afirmar sí/no en todas sus funciones y versiones. |
| ¿Usa SAF o MediaStore? | [H] Los permisos descritos son compatibles con varias implementaciones; no permiten identificar API exacta. |
| ¿Importa animados existentes de WhatsApp? | [N] No demostrado. Su soporte comercial de animaciones no prueba ese origen. |
| ¿Administra paquetes propios? | [O] Sí, documentado públicamente. |
| ¿Cómo guarda IDs y relaciones? | [H] Esquema local/remoto, DB y rutas no verificados. El modelo de datos propietario no es público en las fuentes revisadas. |
| ¿Lee favoritos o grupos internos? | [N] Sin evidencia legítima ni contrato público identificado. |
| ¿Qué hace «Agregar a WhatsApp»? | [O] La función se anuncia; el transporte exacto del binario no fue observado. |
| ¿ContentProvider + ENABLE_STICKER_PACK? | [H] Compatible con el contrato oficial, pero no confirmado específicamente para Sticker.ly por un manifest/código público inspeccionado o una traza real. |
| ¿Dónde guarda recursos antes de exportar? | [H] No verificable con la evidencia disponible. |
| ¿Aparecen luego en carpeta pública? | [H] No comprobado. No es requisito del contrato de paquetes. |
| ¿Actualizaciones y eliminación remota? | [H] Comportamiento de esa app no establecido; distinguir quitar de su catálogo y quitar en WhatsApp. |

No se atribuye a Sticker.ly un mecanismo secreto ni se propone copiar su arquitectura. La sencillez anunciada para exportar sus paquetes no demuestra acceso privilegiado al almacenamiento de WhatsApp. Pendiente la observación mínima de la sección 19.

## 5. Aplicaciones y proyectos similares

Se priorizaron fuentes primarias y código público. La actividad de un repositorio o una publicación no certifican su funcionamiento en todos los Android.

| Proyecto | Mecanismo comprobable y UX | SDK, permisos y compatibilidad | Licencia/mantenimiento y comparación |
| --- | --- | --- | --- |
| **WM Keyboard** | [E] WhatsAppStickerScreens.kt construye document URI del proveedor externo para primary + ruta habitual; OpenDocumentTree con URI inicial; variante OpenMultipleDocuments añade EXTRA_INITIAL_URI. Enumera hijos WebP por MIME/extensión, ordena y pide selección. No llama takePersistableUriPermission en ese flujo. | [E] Gradle consultado: min 24, target 36, compile 37. La entrada usa concesión SAF; no exige permiso multimedia dentro de este flujo. Ruta fija Consumer; no resuelve múltiples volúmenes/Business automáticamente. No demuestra detección periódica. | [E] MIT. Wiki modificada 3/12/2026 y código disponible: señales de actividad, no garantía. Referencia concreta de autorización guiada; nuestra propuesta debe mejorar selección de cliente, concesiones persistidas y no depender solo de primary. |
| **lolocomotive/stickers** | [E] load_store.dart lee ZIP/.wastickers/.stickify; sticker_pack.dart mantiene ID, lista, autor e imageDataVersion y delega envío a whatsapp_stickers_plus. Manifest acepta ACTION_SEND. No demuestra escaneo automático de carpeta de WhatsApp. | [E] compile 36; min/target delegados a la versión Flutter, sin valores numéricos cerrados en Gradle consultado. Releases declaran mínimo 24. Manifest main declara INTERNET; no se inspeccionó el manifest combinado de todas sus dependencias. Animados en modelo y releases; rutas de importación tienen limitaciones. | [E] GPL-3.0, releases e issues públicos con actividad en 2026. No copiar código sin resolver obligaciones. Ilustra intercambio y paquetes propios, no reemplaza nuestro acceso SAF ni justifica migrar a Flutter. |
| **WhatsApp/stickers** | [E/O] Referencia oficial de proveedor, assets propios, metadatos, alta y consulta. No es un importador de recibidos ni una solución de búsqueda de carpetas. | [E] Muestra Gradle: min 15, target/compile 30. No trasladar su cadena antigua a nuestra app API 29/target 37. | BSD-style; contrato público vigente consultado. Nuestra exportación ya lo sigue; no adoptar su almacenamiento estático como DB propia. |
| **sticker-convert** | [E, documentación del autor] Guía distingue carpeta de WebP recibidos, rutas antiguas/modernas y herramientas de empaquetado. No es solución Android de permisos ni prueba de reconstrucción de favoritos. | Herramienta de escritorio; no tiene min/target Android aplicable. | Proyecto público; mantenimiento/licencia del código completo no auditados para incorporación, no se recomienda añadirlo. Su guía sirve solo como evidencia de rutas candidatas. |
| **WhatsApp-Sticker-Exporter, NoahvdAa** | [E, README] Requiere WhatsApp Web y descargar stickers de un chat. No resuelve Scoped Storage ni SAF. | No es app Android. No ejecutado. | Licencia no identificada en la página inspeccionada y mantenimiento actual no acreditado; descartado para nuestro alcance, que excluye sesiones Web. |

Fuentes de código: [WM pantalla](https://github.com/wasi-master/wmkeyboard/blob/main/app/src/main/java/com/wasimaster/wmkeyboard/app/WhatsAppStickerScreens.kt), [WM Gradle](https://raw.githubusercontent.com/wasi-master/wmkeyboard/main/app/build.gradle.kts), [WM licencia](https://raw.githubusercontent.com/wasi-master/wmkeyboard/main/LICENSE), [WM wiki](https://github.com/wasi-master/wmkeyboard/wiki/Stickers). La pantalla no fue recuperable por el navegador: **sí se leyó legítimamente mediante la API pública GitHub contents**, decodificando su contenido en memoria a través del terminal MCP, sin copiarla al proyecto.

Fuentes de lolocomotive: [carga/guardado](https://raw.githubusercontent.com/lolocomotive/stickers/main/lib/src/data/load_store.dart), [paquete](https://raw.githubusercontent.com/lolocomotive/stickers/main/lib/src/data/sticker_pack.dart), [manifest](https://raw.githubusercontent.com/lolocomotive/stickers/main/android/app/src/main/AndroidManifest.xml), [Gradle](https://raw.githubusercontent.com/lolocomotive/stickers/main/android/app/build.gradle), [releases](https://github.com/lolocomotive/stickers/releases), [licencia](https://raw.githubusercontent.com/lolocomotive/stickers/main/LICENSE).

[E] El lector público [WaStickersFile.kt](https://raw.githubusercontent.com/wasi-master/wmkeyboard/main/core/content/src/main/java/com/wasimaster/wmkeyboard/core/stickers/whatsapp/WaStickersFile.kt) reconoce intercambio ZIP con título/autor e imágenes. Es una convención entre herramientas, **no un formato oficial de importación de paquetes internos de WhatsApp**. No se incorpora ZIP en 3E; pertenece a una autorización posterior.

Fuentes de contraste: [guía sticker-convert](https://github.com/laggykiller/sticker-convert/blob/master/docs/en_US/guide_whatsapp.md), [NoahvdAa](https://github.com/NoahvdAa/WhatsApp-Sticker-Exporter). No se usan comentarios de Reddit, protocolos reconstruidos ni proyectos con sesiones vinculadas para acreditar capacidades técnicas.

**Resultado:** existe código verificable para orientar el selector y leer archivos públicos concedidos. No se halló una referencia que demuestre acceso universal, sin consentimiento, a todos los stickers/favoritos internos.

## 6. Mecanismos de acceso evaluados

### SAF: mecanismo principal recomendado

[O] ACTION_OPEN_DOCUMENT_TREE concede acceso al árbol **elegido**, no a una ruta conocida por nombre. ACTION_OPEN_DOCUMENT sirve para uno o varios archivos con EXTRA_ALLOW_MULTIPLE; no autoriza futuros archivos de la carpeta. Ambos son distintos de ACTION_GET_CONTENT. [Guía SAF](https://developer.android.com/training/data-storage/shared/documents-files), [contrato Intent](https://developer.android.com/reference/android/content/Intent#ACTION_OPEN_DOCUMENT_TREE).

[O] EXTRA_INITIAL_URI acepta un document URI o tree URI con ID de documento. Si no se localiza, el punto de inicio depende del sistema. Es viable sugerir la carpeta exacta, pero no garantizarlo ni probar existencia antes del consentimiento. [DocumentsContract](https://developer.android.com/reference/android/provider/DocumentsContract#EXTRA_INITIAL_URI).

[H, diseño] Para el proveedor externo estándar se puede construir con buildDocumentUri la sugerencia:
autoridad com.android.externalstorage.documents; ID primary:Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Stickers.
Es **solo una sugerencia de navegación**. En otros volúmenes/proveedores los IDs son opacos; no fabricar un primary: universal ni convertir URI arbitrarias en File.

[O] La persistencia requiere que se ofrezca una concesión persistible y tomar únicamente los modos concedidos. Reconsultar persistedUriPermissions y lectura real; revocación/movimiento pueden invalidarla. [ContentResolver](https://developer.android.com/reference/android/content/ContentResolver#takePersistableUriPermission(android.net.Uri,%20int)).

[H, diseño] Conservar StartActivityForResult es razonable para recibir flags exactos. Cambiar a OpenDocumentTree no demuestra que se arregle el estancamiento; el contrato simplifica la entrada pero devuelve URI sin flags al callback estándar. Si se encapsula, conservar diagnóstico de resultado y concesión real. No fijar paquete DocumentsUI de un fabricante ni saltar confirmaciones.

### MediaStore: complemento condicionado

[O] MediaStore permite consultar imágenes indexadas ajenas con autorización multimedia apropiada. RELATIVE_PATH existe desde API 29 y permite acotar ubicaciones; abrir la content URI del resultado, no construir una ruta física a partir de esa columna. Consultar volúmenes accesibles y no solo el externo primario. [Medios compartidos](https://developer.android.com/training/data-storage/shared/media), [MediaColumns](https://developer.android.com/reference/android/provider/MediaStore.MediaColumns#RELATIVE_PATH).

[H, diseño] Si se autoriza implementar este adaptador: consultas parametrizadas de Images por MIME image/webp y lista pequeña de RELATIVE_PATH candidatas; tolerar metadatos imperfectos mediante validación de bytes. OWNER_PACKAGE_NAME, si existe, orienta pero no debe ser única prueba de origen. No buscar todos los WebP del teléfono ni equiparar extensión con sticker.

[O] .nomedia indica al escáner multimedia ignorar su directorio y descendientes. Una query vacía no prueba carpeta vacía o inexistente; MediaStore.Files no es un atajo para archivos ajenos no multimedia/no indexados bajo Scoped Storage. [MEDIA_IGNORE_FILENAME](https://developer.android.com/reference/android/provider/MediaStore#MEDIA_IGNORE_FILENAME).

[H] No se verificó .nomedia en el dispositivo del usuario. Fuentes externas lo describen, pero no se extrapola a toda instalación. No eliminarlo ni forzar indexación de contenido de WhatsApp.

[O] API 29–32: READ_EXTERNAL_STORAGE para lectura multimedia ajena; API 33+: READ_MEDIA_IMAGES para imágenes. API 34+ puede conceder solo selección; READ_MEDIA_VISUAL_USER_SELECTED ayuda a gestionar reselección y no concede acceso a todo lo nuevo. [Android 13](https://developer.android.com/about/versions/13/behavior-changes-13#granular-media-permissions), [Android 14](https://developer.android.com/about/versions/14/changes/partial-photo-video-access).

[H] WebP animado sigue siendo imagen para este análisis; la capacidad de listar es independiente de conservar/decodificar animación. ImageDecoder permite tratar animados, ya usado por nuestro importador [C]; no transformar a una captura estática. [ImageDecoder](https://developer.android.com/reference/android/graphics/ImageDecoder).

[H, diseño] Revisiones posteriores solo verán elementos nuevos indexados y autorizados. ContentObserver puede ayudar mientras hay proceso, WorkManager para revisión diferida; ninguno añade permisos ni hace aparecer archivos excluidos. Por ello no conviene pedir acceso a toda la galería como primer paso si puede no resolver el origen buscado. Google Play exige justificar permisos amplios cuando los selectores no bastan. [Política de fotos/vídeos](https://support.google.com/googleplay/android-developer/answer/16935362).

### Otras vías oficiales

| Vía | Evaluación |
| --- | --- |
| Photo Picker | [O] Selección individual/múltiple sin permiso amplio, con disponibilidad/backport variable; no concede carpeta ni descubre archivos nuevos. URI duradera cuando se permite tomar persistencia. [Guía](https://developer.android.com/training/data-storage/shared/photo-picker). [H] Útil para imágenes visibles; no solución principal a archivos excluidos del catálogo por .nomedia. |
| ACTION_SEND / SEND_MULTIPLE entrantes | [O] Recibir content URI y ClipData concedidos por otra app es una vía oficial. [Recibir contenido](https://developer.android.com/develop/ui/compose/sharing/receive). [C] No hay filtros entrantes en nuestro main actual. [H] Proponer copia inmediata con importador existente y validación; no garantiza que WhatsApp comparta un sticker en esa forma ni acceso a vecinos/futuros archivos. |
| Archivos individuales SAF | [C] Biblioteca ya usa OpenMultipleDocuments. [H] Añadir URI inicial como alternativa guiada evita navegar desde cero si la carpeta es visible como documentos. |
| Carpeta alternativa autorizada | [H] El usuario puede aportar copias propias mediante herramientas legítimas. No mover originales ni simular vinculación de WhatsApp si se está leyendo una carpeta de copias. |
| .wastickers / .stickify / ZIP | [E] Intercambio entre herramientas con variantes y metadatos propios; no acceso al catálogo privado. Futuro lector requeriría presupuestos, protección de rutas, tamaños y revisión de licencia; fuera de implementación 3E actual. |
| MANAGE_EXTERNAL_STORAGE | [O] Acceso especial amplio, no acceso a datos privados de otras apps ni solución a restricciones del selector. Google Play lo restringe a casos elegibles y exige declaración/revisión. [Android](https://developer.android.com/training/data-storage/manage-all-files), [Play](https://support.google.com/googleplay/android-developer/answer/10467955). [H, decisión] Desproporcionado para estas fuentes; no recomendarlo por defecto ni incorporarlo. |

## 7. Matriz de compatibilidad por versión

Esta matriz combina contratos [O] de las fuentes de la sección 6 y diseño [H]. **Ninguna celda acredita pruebas de nuestro dispositivo.** Se aplica nuestro target 37; no se proponen excepciones legacy.

Convenciones para reducir ambigüedad: «automático» significa descubrir nuevos documentos **después de autorización válida**, nunca concederla sin usuario. «Existentes/nuevos» se refiere a archivos públicos del origen, no a paquetes privados. «Persistir» siempre es revocable.

| Mecanismo / Android | Detección automática | Autorización | Inicio sugerido | Existentes / nuevos | Persistencia / WorkManager | Restricciones y evidencia |
| --- | --- | --- | --- | --- | --- | --- |
| Árbol SAF / 10, API 29 | Sí, dentro del árbol concedido | Selector inicial o concesión previa válida | EXTRA_INITIAL_URI | Ambos, si proveedor los expone | Persistible si ofrecido; worker con permiso vigente | [O] Árbol y lectura; [H] ubicación efectiva por proveedor. |
| Árbol SAF / 11–12, API 30–32 | Igual | Igual | Igual, no evita restricciones | Ambos en árbol permitido | Igual | [O] Raíces/Download/data/obb restringidos; media no prohibido globalmente. |
| Árbol SAF / 13, API 33 | Igual | SAF; sin permiso multimedia amplio | Igual | Ambos | Igual | [O] READ_MEDIA_IMAGES no sustituye ni es requisito de SAF. |
| Árbol SAF / 14+, API 34–37 | Igual, condicionado | Igual | Igual | Ambos | Igual | [H] Probar versiones/OEM concretos; no asumir comportamiento futuro ni de perfiles clonados. |
| Documentos SAF / 10, API 29 | No para carpeta | Selección uno/múltiples | Sí | Elegidos / solo si se vuelven a elegir | URI persistible ofrecida permite worker sobre esos archivos | [O] No autoriza hermanos nuevos. |
| Documentos SAF / 11–12 | Igual | Igual | Sí | Igual | Igual | [O] data/obb restringidos también en selección de documentos. |
| Documentos SAF / 13 | Igual | Igual | Sí | Igual | Igual | [O] Independiente de permisos de galería. |
| Documentos SAF / 14+ | Igual | Igual | Sí | Igual | Igual | [H] Disponibilidad y exposición por proveedor. |
| MediaStore / 10, API 29 | Sí, si indexado y autorizado | READ_EXTERNAL_STORAGE runtime | No selector de carpeta | Visibles / indexados después | Permiso runtime vigente; worker condicionado | [O] RELATIVE_PATH disponible; no usar legacy. |
| MediaStore / 11–12 | Igual | READ_EXTERNAL_STORAGE runtime | No | Igual | Igual | [O] Scoped Storage; no acceso general a Files ajenos. |
| MediaStore / 13 | Igual | READ_MEDIA_IMAGES runtime | No | Igual | Igual | [O] Permiso específico de imagen; no READ_MEDIA_VIDEO solo por WebP animado. |
| MediaStore / 14+ | Completo o parcial según concesión | Imágenes completas o selección + gestión de reselección | No carpeta | Solo autorizados / nuevos no garantizados con acceso parcial | Worker solo con autorización aún válida | [O] Revalidar acceso; selección parcial no es suscripción a una carpeta. |
| Photo Picker / 10 | No para fuente | Selección puntual; backport donde exista, fallback documentos | Sin ruta arbitraria garantizada | Elegidos / nueva selección | Retención URI cuando proceda; worker solo elegidos | [O] Disponibilidad variable. |
| Photo Picker / 11–12 | Igual | Picker si módulo/backport disponible, si no documentos | Igual | Igual | Igual | [O] Detectar capacidad, no inferir por API solamente. |
| Photo Picker / 13 | Igual | Selección puntual | Igual | Igual | Igual | [O] No permiso amplio. |
| Photo Picker / 14+ | Igual | Igual | Igual | Igual | Igual | [O] No acceso de árbol. |
| SEND / SEND_MULTIPLE / 10 | No | Gesto de compartir + URI legible | No aplica | Compartidos / nuevo gesto | Copiar durante concesión; no asumir persistencia | [O] Compatibilidad del emisor condiciona formato. |
| SEND / SEND_MULTIPLE / 11–12 | Igual | Igual | No aplica | Igual | Igual | [O] No expande acceso por conocer ruta. |
| SEND / SEND_MULTIPLE / 13 | Igual | Igual | No aplica | Igual | Igual | [O] No exige permiso amplio para URI concedida. |
| SEND / SEND_MULTIPLE / 14+ | Igual | Igual | No aplica | Igual | Igual | [H] Probar cada cliente emisor. |
| Acceso total / 10 | No existe este permiso | No aplica | No aplica | No aplica | No aplica | [O] No introducir alternativa legacy. |
| Acceso total / 11–12, 13 y 14+ | Técnicamente amplio con concesión especial | Ajustes + requisitos Play | No resuelve selector | Compartidos bajo sus límites | No garantía de ejecución ni acceso privado | [O] Se documenta, **no se recomienda implementar**. |

### WebP, .nomedia y Android estándar frente a fabricantes

| Mecanismo | WebP estático/animado | Efecto de .nomedia | Qué depende del proveedor/OEM |
| --- | --- | --- | --- |
| Árbol/documentos SAF | [C/H] Bytes pueden leerse y nuestro importador inspeccionarlos; codec/proveedor deben responder | [O/H] No es una prohibición SAF. Un proveedor de archivos puede exponerlos aunque no estén en galería | Visibilidad, flags, MIME, demora de query, confirmación y respeto de URI inicial. |
| MediaStore Images | [O/H] WebP indexado como imagen; animación requiere validar bytes | [O] Puede impedir indexación; no cobertura completa | Escáner, datos indexados, volumen y permisos realmente concedidos. |
| Photo Picker | [O/H] Medios que el picker ofrezca, sin garantía de preservar animación por todo proveedor | [H] Archivos excluidos del catálogo local pueden no aparecer | Módulo, proveedor local/nube y transformación del recurso. |
| Compartir | [H] Archivo si el emisor entrega WebP original; no inferirlo de la miniatura | [H] No depende necesariamente de indexación | Emisor puede entregar otro formato o no ofrecer compartir ese sticker. |
| Acceso total | [O/H] No depende del índice para cada lectura compartida autorizada | No convierte contenido privado en público | Permiso especial y políticas; descartado por defecto. |

[O] WorkManager periódico tiene mínimo de 15 minutos y ejecución diferible; el permiso de lectura es independiente del scheduler. [PeriodicWorkRequest](https://developer.android.com/reference/androidx/work/PeriodicWorkRequest). [C] Ya usamos opt-in, batería no baja, lotes y reintentos. [H] No abrir un selector desde un worker: detener y ofrecer recuperación al volver a UI.

## 8. Viabilidad de detección automática de ubicaciones

[H, estrategia] Separar tres resultados: **cliente identificado**, **ubicación candidata**, **acceso comprobado**. Nunca etiquetar una ruta construida como encontrada o autorizada.

| Cliente / instalación | Candidatas relativas al volumen, no contratos |
| --- | --- |
| WhatsApp actual | Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Stickers/ |
| Business actual | Android/media/com.whatsapp.w4b/WhatsApp Business/Media/WhatsApp Business Stickers/ |
| Consumer heredado | WhatsApp/Media/WhatsApp Stickers/ |
| Business heredado | WhatsApp Business/Media/WhatsApp Business Stickers/ |
| Business u otras variantes | Combinaciones de nombres distintas solo cuando se observen en un árbol autorizado; no asumir universalmente el sufijo Business en la última carpeta. |

[H] Las dos primeras proceden de la solicitud y la investigación histórica; la guía de sticker-convert y WM respaldan candidatas Consumer modernas/heredadas, no toda variante Business. WhatsApp puede moverlas o no crear carpetas hasta que existan medios.

[O] PackageManager y queries específicas permiten consultar com.whatsapp/com.whatsapp.w4b sin QUERY_ALL_PACKAGES. [Visibilidad](https://developer.android.com/training/package-visibility/declaring). [C] Ya existe esa declaración y ExportClients.available/version. [H] Reutilizar el mecanismo o extraer una función pequeña de disponibilidad compartida; no hacer que importar dependa del repositorio de exportación.

[O] StorageManager/StorageVolume permiten identificar volúmenes disponibles y sugerir el selector de un volumen; no conceden lectura de su contenido. [StorageVolume](https://developer.android.com/reference/android/os/storage/StorageVolume#createOpenDocumentTreeIntent()). [H] Conservar identificadores de volumen legítimos; una tarjeta desmontada no significa fuente eliminada. No buscar por todas las carpetas de todos los volúmenes.

[H] Resolver solo una lista acotada de ubicaciones; priorizar:
1. Fuente ya registrada y acceso real todavía válido.
2. Concesiones persistidas de esta app y de un ancestro adecuado, comprobando descendientes mediante DocumentsContract.
3. Resultados MediaStore relevantes **si ya existe autorización legítima**.
4. Sugerencia al selector basada en cliente/volumen, sin anunciar existencia comprobada.

No utilizar File.exists para concluir que no hay carpeta cuando no hay permiso. No convertir un fallo SecurityException en ausencia. No reutilizar una concesión de otra app. Concesiones del laboratorio pertenecen al mismo UID, pero adoptar su fuente en producción debe seguir siendo una elección explícita; no migrarla silenciosamente.

Perfiles de trabajo, almacenamiento clonado de OEM, usuarios secundarios y apps duplicadas pueden estar aislados. «Cliente no disponible en este perfil» es más preciso que «no instalado en el dispositivo». No se propone cruzar ese aislamiento.

## 9. Viabilidad de autorización guiada

[H, propuesta viable documentalmente] Intentar abrir el selector en la carpeta candidata exacta con URI oficial del proveedor cuando ese proveedor pueda identificarse. Si falla la sugerencia, ofrecer un ancestro **cercano** y confirmación guiada, sin obligar a recordar rutas ni pedir raíz del volumen.

Si el usuario autoriza un padre adecuado, resolver únicamente la cadena de descendientes esperada dentro de esa concesión. No escanear todo el árbol padre. Mantener la URI del árbol concedido para construir URI descendientes; un subárbol reconstruido por nombre no debe suplantar la concesión real. Conservar el diseño simple si se obtiene directamente la carpeta final.

No hay API pública de WhatsApp identificada que entregue a nuestra app automáticamente una concesión SAF de sus recibidos o favoritos. Lo que no puede automatizarse cuando falta acceso es **el consentimiento y la selección/confirmación que exige Android**. También puede ser imposible navegar a la carpeta si el proveedor no la expone. Ninguna URI inicial supera ese límite.

No se promete «un solo toque» universal. El recorrido esperado en proveedor compatible sería botón de vincular → explicación breve → selector ya situado → «Usar esta carpeta» y confirmación del sistema si aparece → validación/listado. Reducir navegación es viable; resolver el bloqueo concreto requiere evidencia adicional.

## 10. Estrategia definitiva recomendada

Todo este apartado es [H], pendiente de aprobación e implementación.

| Nivel | Decisión concreta |
| --- | --- |
| 1. Acceso disponible | Revalidar fuente/concesiones previas. Si se puede listar y abrir, escanear sin repetir selector. Una ruta candidata no cuenta como acceso. MediaStore solo si ya tiene acceso útil y válido. |
| 2. Autorización guiada | **Principal para primera vinculación:** SAF orientado por cliente y ubicación candidata, solo lectura. Confirmación humana y persistencia ofrecida. |
| 3. Alternativa oficial | Si el árbol falla, documentos individuales guiados. MediaStore solo complementario si hay evidencia de indexación/cobertura y se aprueba su costo de permisos/modelo. Photo Picker para medios visibles. |
| 4. Elegir otra carpeta | Acción secundaria explícita; confirmar qué fuente se está leyendo y advertir que una carpeta de copias no vigila WhatsApp. |
| 5. Importar archivos | Mantener Biblioteca y considerar recepción por compartir; sin prometer seguimiento posterior. |

**No hacer de MediaStore el requisito inicial:** puede pedir más acceso y aun así omitir la carpeta. Tampoco eliminar SAF por un único fallo sin diagnóstico. Dar una salida funcional de importación puntual cuando la vinculación automática no sea posible.

Después de enlazar: enumerar/verificar, mostrar candidatos, seleccionar e importar. La detección nunca importa sin elección. Activar revisiones solo por opt-in y permiso persistido; conservar WorkManager existente. No asociar archivos sueltos a paquetes, favoritos, conversaciones o grupos por inferencia.

## 11. Propuesta de experiencia de usuario

Bocetos textuales, **sin pantallas implementadas** [H]. Sin rutas técnicas en la interfaz principal.

```text
WhatsApp

WhatsApp
[Vincular WhatsApp]

WhatsApp Business
[Vincular WhatsApp Business]

Importar archivos                        Exportaciones propias
```

Cada tarjeta mantiene su operación y error; las acciones que afecten recursos comunes respetan el mutex actual. Cliente ausente: «No disponible en este perfil», con opción de importar archivos, sin falsa vinculación.

```text
Autorizar acceso a tus stickers

Android te pedirá elegir la carpeta de stickers.
Si aparece «WhatsApp Stickers», pulsa «Usar esta carpeta»
y confirma el acceso si Android lo solicita.

[Continuar]                             [Ahora no]
```

Para Business usar el nombre realmente esperado. Si no se logró abrir la ubicación: «Android no abrió la carpeta esperada» con «Elegir otra carpeta», «Importar archivos» y ayuda de dos pasos, revelando detalles técnicos solo opcionalmente. No repetir instrucciones que presupongan una carpeta que no apareció.

```text
WhatsApp
Comprobando acceso… / Buscando stickers… / Escaneando archivos…
[Cancelar]

WhatsApp · Vinculado
128 stickers encontrados · 12 pendientes de importar
Última revisión: hoy, 14:32
[Revisar stickers]                        [Escanear ahora]
Detección automática                          [desactivada]
Desvincular
```

Los números son **ejemplos de boceto**, no resultados reales. «Encontrados» debe representar archivos verificados compatibles del último recorrido; «pendientes» es otro conteo. No mostrar un total completo mientras hay checkpoint parcial. «Solicitado/en espera» hasta que el worker esté ejecutándose; no usar un spinner de escaneo ficticio.

```text
WhatsApp · Se necesita autorización
[Conceder acceso]                         [Importar archivos]

WhatsApp · No se pudo acceder
La selección no se completó.
[Reintentar]       [Conceder acceso]       [Importar manualmente]
Ayuda breve
```

No afirmar «la selección no se completó» si en realidad falló la validación posterior: mensajes separados para cancelación, resultado vacío, documento incorrecto, lectura revocada, proveedor temporalmente indisponible y archivo no compatible. Reintentar debe repetir **la acción fallida** con su cliente, no solo recargar observación.

En lectura temporal: «Puedes importar ahora. Este acceso no permite garantizar revisiones posteriores». No pedir al usuario «activar persistencia» donde el sistema no ofrece ese control. Desvincular conserva Biblioteca y explica pérdida de candidatos/revisiones.

## 12. Evaluación de la arquitectura de exportación

[C] Leídos ProductionStickerProvider, ExportRepository, ExportClients, ExportFiles y ExportTables (allí se define **ExportSnapshot; no hay un archivo ExportSnapshot.kt**). Comparados con la muestra oficial, no con supuestos sobre almacenamiento de Sticker.ly.

| Contrato / componente | Resultado |
| --- | --- |
| Alta | [C/E] ENABLE_STICKER_PACK, paquete explícito y extras ID/authority/name coinciden con [AddStickerPackActivity](https://raw.githubusercontent.com/WhatsApp/stickers/main/Android/app/src/main/java/com/example/samplestickerapp/AddStickerPackActivity.java). |
| Autoridad | [C] com.dmc.stickersfaciles.stickers estable, distinta del laboratorio. |
| Permiso proveedor | [C/E] Exportado con com.whatsapp.sticker.READ singular, como [manifest oficial](https://raw.githubusercontent.com/WhatsApp/stickers/main/Android/app/src/main/AndroidManifest.xml). Escritura adicional signature y métodos rechazados; sin concesiones URI amplias. No redefinir el permiso externo como uno propio. |
| Endpoints/metadatos | [C/E] metadata, metadata/ID, stickers/ID, stickers_asset/ID/nombre; columnas y acceso binario conformes a [StickerContentProvider](https://raw.githubusercontent.com/WhatsApp/stickers/main/Android/app/src/main/java/com/example/samplestickerapp/StickerContentProvider.java). |
| Identidad/versiones | [C] ID sf_ + UUID estable; image_data_version usa snapshot.version. Nueva preparación privada no cambia publicación hasta confirmación. |
| Historia | [C] Recursos con nombre inmutable por snapshot; acceso solo publicado previamente e íntegro. No sirve originales, candidatos ni preparaciones privadas. |
| Archivos | [C] exports privado bajo noBackupFilesDir, staging/snapshots/recovery; no se escribe Android/media de WhatsApp. |
| Estados | [C/E] Consumer/Business independientes; consulta is_whitelisted no prueba versión cargada. [WhitelistCheck](https://raw.githubusercontent.com/WhatsApp/stickers/main/Android/app/src/main/java/com/example/samplestickerapp/WhitelistCheck.java). |
| Retiro/actualización | [C/O] Retiro local, sin API de borrado remoto identificada; cambios anunciados por versión, no refresco garantizado. [README oficial](https://github.com/WhatsApp/stickers/blob/main/Android/README.md). |

**[H, conclusión de auditoría] No se justifica modificar el proveedor ni el modelo de exportación para resolver este incidente.** El selector de fuentes y el proveedor exportador son flujos independientes. Mantener la validación real de producción pendiente de Fase 6.

[O/E] La integración oficial entrega metadatos y recursos al cliente por ContentProvider; **no exige que la app exportadora copie archivos a WhatsApp Stickers**. [H] El cliente puede gestionar copias/cachés internas; su distribución física exacta no queda establecida por ese contrato. No se acredita que todos los paquetes agregados aparezcan en la carpeta pública ni que enumerarla reconstruya todo el selector.

[N] Se rechazan como criterio de éxito «debe aparecer inmediatamente un WebP en Android/media», «agregado implica última versión» y «retirar localmente elimina de WhatsApp». Consultas paralelas/cambio de puntero entre llamadas, caché y disponibilidad histórica conservan sus límites ya documentados en 3D.

No hace falta copiar a assets empaquetados ni añadir noCompress para archivos privados externos al APK: la muestra usa assets; nosotros abrimos descriptores de snapshots propios [C/E]. Esa diferencia no es una regresión del importador.

## 13. Auditoría de organización del proyecto

Inventario por find_files del IDE y Gradle; no se modifica ni elimina ningún componente. No se ejecutó un nuevo Lint ni un análisis de dependencias resueltas. Los candidatos a limpieza no equivalen a defectos de acceso.

| Source set | Contenido inspeccionado / necesidad |
| --- | --- |
| main | Aplicación, biblioteca, preferencias, importación/detección y exportación definitivas; manifiesto y recursos de producción. Necesario. |
| debug | Laboratorio, Activity privada, proveedor/recursos y punto de entrada debug. Necesario temporalmente para comparar el acceso real. |
| release | Solo WhatsAppLabEntry vacío y experimentalUsesTree=false. Es frontera deliberada de composición, no una clase vacía anticipada de negocio. Necesario mientras main invoque esos puntos por variante. |
| test | JUnit4 de lógica, DataStore temporal, ViewModels, sincronización y exportación. Necesario. |
| testDebug | PocLogicTest depende de tipos exclusivos debug. No llevarlo a test común mientras conserve esas referencias. |
| androidTest | Persistencia/migraciones, conversión, proveedor, trabajo y UI de producción. Necesario; compiladas previamente, ejecución pendiente. |
| androidTestDebug | PocProviderTest de generación/contrato experimental. Necesario mientras se conserve laboratorio; no mezclarlo con pruebas de proveedor definitivo. |

[C] No se encontraron otros source sets de fases. No crear uno para 3E. Un único módulo continúa siendo adecuado. Proveedores, temporales y snapshots separados tienen responsabilidades reales; no confundir separación de laboratorio con dos implementaciones de producción que deban unificarse ahora.

[C] JUnit4/Coroutines Test, Room testing y Compose tests tienen usos reales. WorkManager tiene función concreta; DataStore para apariencia y Room para relaciones/fuentes no duplican la misma verdad. Constructor DI permite fakes; no se necesita Hilt, otra capa de casos de uso ni otro repositorio de biblioteca.

[C] No se encontraron imports directos de androidx.test.espresso en nuestras fuentes. [H] La declaración directa espresso-core puede ser redundante respecto de la infraestructura Compose, pero no se demuestra innecesaria sin revisar grafo/runtime de tests. Room-ktx también es candidato a revisar por consolidación de APIs, no a retirar por su nombre. No añadir plugins para eliminar dos declaraciones sin necesidad.

## 14. Componentes que deberían conservarse

[H, recomendación fundamentada en C]

- Laboratorio completo, manifiesto/recursos debug, testDebug y androidTestDebug hasta resolver acceso y completar comparaciones reales. Retirarlo ahora elimina un control útil.
- SafDocuments y DocumentSource como frontera Android y contrato sustituible; SourceScanner para lotes y RoomSyncRepository para coordinación/decisiones. Sus responsabilidades son distintas.
- Importador de Biblioteca único, copia/hash e inspectMedia compartidos. No crear otro importador para WhatsApp.
- WorkManager, checkpoints, decisiones por hash y estados independientes por cliente.
- Proveedor, snapshots históricos, ExportFiles, conversor y pruebas de versiones/migración. No simplificar sacrificando URIs inmutables o privacidad.
- Esquemas Room 1–4 y migraciones explícitas. No tocar Room en esta investigación.
- Temas Compose de Color.kt: la búsqueda confirma Purple80/Purple40 usados por Theme.kt; no clasificarlos como restos sin uso.
- Previews, reglas de backup y aislamiento release. El laboratorio no debe entrar en release para facilitar diagnóstico.

## 15. Componentes potencialmente innecesarios

Todos **conservados** durante esta auditoría.

| Archivo/componente | Evidencia y propuesta |
| --- | --- |
| ExampleUnitTest.kt | [C] Solo 2+2=4. Candidato a retirar con autorización de limpieza; no valida producto. No cambiar el conteo histórico de 84. |
| ExampleInstrumentedTest.kt | [C] Solo packageName. Revisar si smoke de identidad aporta valor distinto al resto antes de retirar. No es prueba de integración. |
| main/res/values/colors.xml | [C] Colores heredados purple_*, teal_*, black/white; búsqueda no halló referencias externas a esas declaraciones en fuentes consultadas. [H] Confirmar con inspección de recursos/Lint antes de eliminación posterior. |
| sync_export_pending en sync_strings.xml | [C] Texto de 3C pendiente obsoleto; búsqueda solo encuentra declaración. Candidato claro de limpieza documental de recursos futura, no modificar ahora. |
| import java.util.TreeMap en SafDocuments.kt | [C] No se usa en ese archivo; la implementación de paginación usa nombre cualificado en DocumentSource.kt. Import sobrante de bajo impacto. |
| Lectores/cliente/proveedor experimentales | [C] Duplicación intencionada con producción. [H] Evaluar consolidación o retiro solo después de comparación real y Fase 6; no compartir cambios que destruyan el valor de control de 3A. |
| Declaraciones espresso-core/room-ktx | [H] Revisar grafo antes de clasificarlas como redundantes; no se demuestra que sobren por esta inspección. |

No se demuestra ninguna **clase funcional de producción completamente sin uso** en los componentes revisados. Las funciones release aparentemente vacías son utilizadas por composición. No se presenta una búsqueda textual como análisis completo de código muerto/reflexión.

[H] ExportManagerScreen es extenso (343 líneas), pero subdividir por fase o extraer repositorios no resuelve el incidente. Solo extraer composables con responsabilidad real cuando facilite un cambio autorizado. Mantener la arquitectura por funcionalidad.

Las pruebas de perfil, snapshots, migraciones, persistencia y proveedor se solapan en invariantes pero prueban capas diferentes: no son redundantes por repetir «versión» o «cantidad». No eliminar pruebas válidas para reducir números.

## 16. Cambios recomendados

Propuesta, **no implementada**:

1. Diagnóstico por etapas del selector y de acceso, con resultado vacío/cancelado separado de validación/lectura/listado.
2. Resolver cliente y candidatas; reutilizar concesiones reales, incluido ancestro adecuado, sin ampliar escaneo.
3. Añadir URI inicial oficial y guía breve por cliente, conservando selección manual secundaria.
4. Validar raíz y enumeración separadamente; errores recuperables y reintento de la operación original.
5. Mantener una fuente temporal utilizable para importación inmediata sin prometer revisiones duraderas.
6. Mostrar estados veraces por cliente y avance real del worker; diferenciar verificados/pendientes/parciales.
7. Ofrecer documentos guiados como salida inmediata al fallo de árbol.
8. Evaluar MediaStore con evidencia de cobertura antes de solicitar permisos o ampliar persistencia; compartir entrante como mejora independiente si se aprueba.

No se recomienda relajar MIME/URI solo porque existen diferencias entre 3A/3B: primero capturar el fallo real. Toda adaptación a proveedor debe conservar prueba de directorio y lectura concedida.

## 17. Cambios que no resultan necesarios

[H, conclusión de esta auditoría]

- Modificar ProductionStickerProvider, autoridad o protocolo exportador por un fallo del selector.
- Escribir archivos directamente en carpetas de WhatsApp para exportar.
- Cambiar biblioteca, relaciones, deduplicación o imponer límites de paquetes exportables a importados.
- Migrar Room, versiones de herramientas, minSdk o arquitectura solo para incorporar URI inicial.
- Añadir MANAGE_EXTERNAL_STORAGE, QUERY_ALL_PACKAGES, requestLegacyExternalStorage o permisos de escritura.
- Añadir servidores, cuentas, SDK de Sticker.ly, sesiones Web, root o APIs ocultas.
- Eliminar el laboratorio, crear source sets de cada fase o reemplazar MVVM/DI por frameworks.
- Dar como probado acceso a paquetes ajenos/favoritos internos o que toda animación es exportable porque puede importarse.

## 18. Riesgos y limitaciones

[H] El fallo real sigue sin causa confirmada hasta distinguir entrega de resultado y proveedor. SAF guiado mejora UX, pero no garantiza arreglar un selector estancado. No hay permiso legítimo que la app pueda inventar para omitir la confirmación.

[H] Rutas/nombres/volúmenes pueden cambiar; varias cuentas o clones no equivalen a una carpeta por paquete. Índice multimedia puede ser incompleto; un total cero debe explicarse sin afirmar ausencia de stickers en WhatsApp.

[C/H] Permisos persistidos son revocables y el guardado de Room no es la concesión. Cambiar una fuente actualmente elimina sus candidatos y conserva decisiones por hash; evitar reemplazos innecesarios para no reiniciar revisión/checkpoint. Los originales importados permanecen.

[C/H] Metadatos no son identidad; mantener validación por bytes al importar. Llamadas de proveedor pueden bloquear y demorar cancelación. Los presupuestos entre documentos no limitan cada lectura individual. Medir solo tras autorización puntual.

[H] MediaStore duradero implicaría decisiones adicionales: el modelo actual asume árbol y normalizedTree; **no se puede insertar una URI MediaStore como Source sin adaptar contrato/modelo**. Si se elige como nueva fuente persistente podría requerir migración Room futura y autorización específica. El arreglo SAF principal no la necesita.

[H] Añadir recepción de archivos amplía superficie de entrada: validar URI/grants/formato, copiar localmente y no reenviar intents arbitrarios. Una importación local no reconstruye metadatos de paquetes privados.

## 19. Diagnóstico reproducible en dispositivo y pruebas puntuales

**Procedimiento preparado, no ejecutado por el agente.** No instalar, iniciar emuladores ni exportar automáticamente. No repetir las suites generales aplazadas.

### Datos mínimos que faltan

- Fabricante/modelo, Android/API y versión/capa OEM; perfil personal/de trabajo o app clonada si aplica.
- Versión de WhatsApp y, si está instalado, Business.
- Versión/variante de Stickers Faciles usada.
- Nombre del selector/proveedor mostrado y si aparece confirmación después de «Usar esta carpeta».
- Mensaje literal si hay uno. Resultado del laboratorio y producción en **el mismo dispositivo y carpeta**.
- Permisos que muestra Ajustes de Android; distinguirlos de concesiones SAF, que pueden no aparecer allí.
- Resultado observable de Sticker.ly en ese mismo equipo, con versión y fecha.

### Prueba breve inicial (aproximadamente 2–5 minutos)

1. En producción, abrir Vincular; entrar en la carpeta ya localizada y pulsar una vez «Usar esta carpeta». Esperar unos segundos; registrar si surge diálogo de confirmación y qué actividad sigue visible.
2. Si se estanca, capturar **solo la pantalla del selector inmediatamente después de pulsar**, con botón y posible aviso. Un vídeo de 10–15 segundos desde antes de pulsar hasta el estancamiento distingue mejor transición/confirmación. Ocultar nombres ajenos; no incluir chats.
3. Salir con Atrás; registrar si la app vuelve sin error, con error o con fuente. No interpretar Atrás como autorización.
4. Desde laboratorio repetir **solo vinculación/comprobación de lectura** del mismo árbol, sin preparar/publicar paquetes. Registrar persistido/temporal/inaccesible; si funciona, un escaneo manual breve solo si el usuario decide hacerlo.
5. Control opcional: seleccionar una carpeta pequeña propia ya existente con un WebP propio. Si ambas pantallas fallan antes del retorno allí también, el problema es más amplio que la ruta WhatsApp. Ese control no valida la carpeta real.
6. Si enlaza legítimamente, importar un archivo propio/consentido y comprobar conservación/deduplicación; después cerrar/reabrir para comprobar persistencia. No hace falta esperar intervalos de WorkManager para diagnosticar selección.

No desinstalar ni borrar datos/cachés del sistema para esta prueba. No pedir acceso total ni sustituir el selector por apps con privilegios.

### Si la captura no basta

En Android Studio → Logcat, dispositivo físico elegido por el usuario, capturar **unos 15 segundos** alrededor de una única reproducción. Para el estancamiento del selector, un filtro solo por nuestro package puede perder el fallo: incluir el proceso de DocumentsUI/proveedor que esté visible y actividad del sistema relevante. Buscar SecurityException, Permission Denial, FileNotFoundException, error del proveedor o cierre inesperado. No solicitar un bugreport completo de entrada.

El código actual no emite trazas propias de cada hito: ausencia de logs **no demuestra** que no llegó callback. Después de autorizar implementación, añadir diagnóstico debug mínimo: cliente, launch/callback, resultCode, flags numéricos, URI presente/árbol/scheme/autoridad, etapa y tipo de error, concesión persistida antes/después y conteos. Sin URI completa, IDs de documento personales, nombres de archivos, imágenes ni mensajes crudos con datos privados. Puede usarse un breakpoint en el callback existente como alternativa sin editar código.

Si llega RESULT_OK:
- detener en callback de WhatsAppScreen;
- comprobar lectura ofrecida y árbol;
- detener en normalizedTree y SafDocuments.access;
- revisar MIME raíz, cursor vacío/null y concesión;
- solo después revisar enumeración y estados del escáner.

Si no llega hasta salir, investigar selector/confirmación/proveedor antes de cambiar validador o importador.

### Sticker.ly: observación mínima opcional, sin atribuirle capacidades

Si el usuario ya la tiene y decide compararla: anotar versión, abrir su entrada de crear/importar y describir si muestra fotos, selector de archivos o carpeta. Comprobar si un WebP propio ya recibido aparece **sin seleccionarlo manualmente** y si exige permisos. No usar el catálogo descargado como prueba de detección. No iniciar sesión, subir archivos privados ni agregar paquetes por cuenta del agente.

### Regresión focal para una implementación posteriormente aprobada

[H] JUnit4/Coroutines deterministas: cliente/candidatas/prioridad, concesión inválida, cancelación, retorno vacío, reintento real y estados independientes. Casos Android posteriores: proveedor válido/MIME ausente/documento no árbol, URI canónica/ancestro, persistencia/revocación, hijo añadido, .nomedia y documento individual. Mantener compilación de instrumentadas separada de ejecución.

Estas pruebas Android solo se ejecutarán con autorización puntual o en Fase 6. Exportación, migración instalada y pruebas generales de UI siguen en el plan acumulado existente.

## 20. Plan de implementación priorizado

**No autorizado todavía.** Los nombres de archivos nuevos son propuestas de ubicación, no clases creadas.

| Prioridad / resultado | Archivos a modificar o crear tras aprobación | Permisos/dependencias | Impacto y criterio de aceptación |
| --- | --- | --- | --- |
| P0 · Localizar bloqueo | WhatsAppScreen.kt, IntegrationViewModel.kt, SafDocuments.kt; diagnóstico debug acotado si hace falta; comparación sin alterar LabScreen/TreeSourceAccess inicialmente | Ninguno | Saber si callback se entrega, y distinguir lanzamiento/retorno/validación/persistencia/listado. Antes de corregir, reproducir el fallo o declarar que no se reprodujo. |
| P1 · Vincular con guía | WhatsAppScreen.kt, IntegrationViewModel.kt, SafDocuments.kt, RoomSyncRepository.kt para reutilización/validación; nuevo ClientSourceLocations.kt **solo si** separa resolución Android de UI; composición en StickersFacilesApplication.kt si requiere inyección | APIs de plataforma y dependencias existentes; sin permisos nuevos | Botones por cliente, concesión previa usada, sugerencia cercana y aceptación de ubicación elegida legítimamente. No escaneo global ni sustitución silenciosa de fuente. Sin migración Room para este alcance SAF. |
| P1 · Recuperar errores | IntegrationViewModel.kt, WhatsAppScreen.kt, sync_strings.xml; posible extensión de SyncModels.kt para estado de presentación sin persistencia adicional | Ninguno | Reintentar repite la operación correcta; cancelación no es error genérico; lectura temporal y cliente ausente comprensibles. Conservar candidatos y Biblioteca ante fallo. |
| P2 · Estado y seguimiento | WhatsAppScreen.kt, CandidatesScreen.kt, IntegrationViewModel.kt; SourceWork.kt si hace falta exponer estado real del trabajo, manteniendo nombres de workers | WorkManager existente | «En espera»/«escaneando» reales, conteos diferenciados, opt-in y bloqueo de automático sin persistencia. No exportación desde workers. |
| P2 · Importación puntual guiada | LibraryScreen.kt o un contrato pequeño de selección en feature/whatsapp; navegación/StickersFacilesApp.kt para pasar intención de importación | Ninguno | OpenMultipleDocuments con inicio sugerido y pipeline de Biblioteca único. No presentar selección puntual como fuente automática. |
| P3 · MediaStore opcional, decisión separada | Nuevo adaptador de acceso, DocumentSource/SyncModels y composición; evaluar diseño de Source antes de tocar SyncTables/LibraryDatabase/migraciones | Solo si se aprueba: READ_EXTERNAL_STORAGE max 32; READ_MEDIA_IMAGES 33+; gestión READ_MEDIA_VISUAL_USER_SELECTED 34+. Sin dependencia obligatoria nueva | Primero evidencia de archivos relevantes indexados; acceso parcial/denegado no rompe SAF. No incluir migración en P1. Requiere autorización específica por ampliar permisos/persistencia. |
| P3 · Compartir entrante opcional | MainActivity.kt, manifest main y coordinación de importación existente; recursos en español | Intent filters SEND/SEND_MULTIPLE, lectura URI concedida; sin permiso amplio | Archivos validados/copiados, sin reenvío de intents arbitrarios; no garantiza que WhatsApp lo ofrezca. Aprobar alcance antes. |
| P4 · Limpieza posterior | ExampleUnitTest, ExampleInstrumentedTest, colors.xml, sync_strings.xml, imports y dependencias solo tras comprobación | No agregar herramientas por adelantado | Eliminar únicamente lo demostrado innecesario con autorización; conservar laboratorio y pruebas funcionales. No objetivo de cantidad. |
| Cierre de corrección | PHASE_3E_AUDIT.md como evidencia, nuevo registro de validación si corresponde, PROGRESS y referencias actuales de README/ARCHITECTURE/ROADMAP | Ninguno | Build debug + JVM relevantes; compilar instrumentadas; aislamiento release si cambian variantes/manifests. Prueba puntual real solo autorizada, resto Fase 6. |

Orden sugerido de aprobación: **P0 + P1 + P2 SAF/importación puntual**, manteniendo proveedor y Room. MediaStore, compartir y limpieza se deciden por separado; no son prerequisitos para orientar el selector.

### Entregables reales de esta tarea y detención

- Creado este informe; actualizados PROGRESS y únicamente el párrafo de alcance de AGENTS.md.
- Auditado código local, diferencias 3A/3B, exportación, source sets, recursos y pruebas señaladas.
- Rama/estado inicial e historia comprobados. git diff --check: código 0, sin salida; git status confirma solo los tres archivos documentales indicados. Informe revisado: veinte apartados, bloques de bocetos equilibrados y sin espacios finales. No nueva compilación ni pruebas por ser cambios exclusivamente documentales.
- Las 84 unitarias y el build pertenecen a la evidencia previa de 3D y al informe del usuario, **no a una ejecución nueva de 3E**.
- Sin código funcional, Room, proveedor, permisos, dependencias, borrados, emuladores, instalaciones, pruebas generales ni exportaciones reales. Sin commits, merges ni push.
- Pendiente: identificar dispositivo/versiones y etapa exacta del fallo; validar las propuestas en equipo real después de autorización.
- **Detenerse aquí y esperar autorización expresa para implementar. No iniciar Fase 4.**

## Registro de fuentes consultadas

Todas consultadas **2026-12-08**; código público leído en main salvo guía sticker-convert en master. Enlaces mutables y documentación no equivalen a ejecución del cliente instalado.

| Grupo | Fuente primaria / uso |
| --- | --- |
| Android SAF | [Guía documentos](https://developer.android.com/training/data-storage/shared/documents-files), [Android 11](https://developer.android.com/about/versions/11/privacy/storage), [Intent](https://developer.android.com/reference/android/content/Intent#ACTION_OPEN_DOCUMENT_TREE), [DocumentsContract](https://developer.android.com/reference/android/provider/DocumentsContract#EXTRA_INITIAL_URI), [ContentResolver](https://developer.android.com/reference/android/content/ContentResolver#takePersistableUriPermission(android.net.Uri,%20int)). |
| Medios y volúmenes | [MediaStore](https://developer.android.com/training/data-storage/shared/media), [RELATIVE_PATH](https://developer.android.com/reference/android/provider/MediaStore.MediaColumns#RELATIVE_PATH), [.nomedia](https://developer.android.com/reference/android/provider/MediaStore#MEDIA_IGNORE_FILENAME), [StorageVolume](https://developer.android.com/reference/android/os/storage/StorageVolume#createOpenDocumentTreeIntent()). |
| Permisos multimedia | [Android 13](https://developer.android.com/about/versions/13/behavior-changes-13#granular-media-permissions), [Android 14](https://developer.android.com/about/versions/14/changes/partial-photo-video-access), [Photo Picker](https://developer.android.com/training/data-storage/shared/photo-picker), [política Play de acceso mínimo](https://support.google.com/googleplay/android-developer/answer/16935362). |
| Otras APIs | [Recibir contenido](https://developer.android.com/develop/ui/compose/sharing/receive), [visibilidad específica](https://developer.android.com/training/package-visibility/declaring), [ImageDecoder](https://developer.android.com/reference/android/graphics/ImageDecoder), [PeriodicWorkRequest](https://developer.android.com/reference/androidx/work/PeriodicWorkRequest). |
| Acceso total documental | [Android](https://developer.android.com/training/data-storage/manage-all-files), [política Play](https://support.google.com/googleplay/android-developer/answer/10467955). |
| WhatsApp oficial | [Repositorio](https://github.com/WhatsApp/stickers), [README Android](https://github.com/WhatsApp/stickers/blob/main/Android/README.md), [proveedor](https://raw.githubusercontent.com/WhatsApp/stickers/main/Android/app/src/main/java/com/example/samplestickerapp/StickerContentProvider.java), [alta](https://raw.githubusercontent.com/WhatsApp/stickers/main/Android/app/src/main/java/com/example/samplestickerapp/AddStickerPackActivity.java), [consulta](https://raw.githubusercontent.com/WhatsApp/stickers/main/Android/app/src/main/java/com/example/samplestickerapp/WhitelistCheck.java), [manifest](https://raw.githubusercontent.com/WhatsApp/stickers/main/Android/app/src/main/AndroidManifest.xml), [Gradle](https://raw.githubusercontent.com/WhatsApp/stickers/main/Android/app/build.gradle). |
| Sticker.ly | [Google Play, package exacto](https://play.google.com/store/apps/details?id=com.snowcorp.stickerly.android&hl=en), [sitio y recorrido oficial](https://sticker.ly/). Descripciones del editor, no código ni observación del binario. |
| WM Keyboard | [Pantalla](https://github.com/wasi-master/wmkeyboard/blob/main/app/src/main/java/com/wasimaster/wmkeyboard/app/WhatsAppStickerScreens.kt), [API pública usada para leerla](https://api.github.com/repos/wasi-master/wmkeyboard/contents/app/src/main/java/com/wasimaster/wmkeyboard/app/WhatsAppStickerScreens.kt?ref=main), [lector de intercambio](https://raw.githubusercontent.com/wasi-master/wmkeyboard/main/core/content/src/main/java/com/wasimaster/wmkeyboard/core/stickers/whatsapp/WaStickersFile.kt), [Gradle](https://raw.githubusercontent.com/wasi-master/wmkeyboard/main/app/build.gradle.kts), [licencia](https://raw.githubusercontent.com/wasi-master/wmkeyboard/main/LICENSE), [wiki](https://github.com/wasi-master/wmkeyboard/wiki/Stickers). |
| lolocomotive | [Repositorio](https://github.com/lolocomotive/stickers), [load_store](https://raw.githubusercontent.com/lolocomotive/stickers/main/lib/src/data/load_store.dart), [sticker_pack](https://raw.githubusercontent.com/lolocomotive/stickers/main/lib/src/data/sticker_pack.dart), [manifest](https://raw.githubusercontent.com/lolocomotive/stickers/main/android/app/src/main/AndroidManifest.xml), [Gradle](https://raw.githubusercontent.com/lolocomotive/stickers/main/android/app/build.gradle), [releases](https://github.com/lolocomotive/stickers/releases), [GPL-3.0](https://raw.githubusercontent.com/lolocomotive/stickers/main/LICENSE). |
| Referencias acotadas | [sticker-convert, guía](https://github.com/laggykiller/sticker-convert/blob/master/docs/en_US/guide_whatsapp.md), [NoahvdAa, README](https://github.com/NoahvdAa/WhatsApp-Sticker-Exporter). No incorporados. |
| Evidencia local | Archivos enlazados en secciones 2/12/13/15, manifest main/debug, app/build.gradle.kts y catálogo; validaciones anteriores. Referencia reproducible local: feature/phase-3, a81c645. |

Limitaciones de recuperación: ciertos archivos/páginas de GitHub y la guía web de WorkManager no se recuperaron por navegador; no se usaron como prueba cuando no había contenido. La pantalla WM se recuperó por API pública y la periodicidad por referencia oficial alternativa. No se copiaron implementaciones externas al proyecto.
