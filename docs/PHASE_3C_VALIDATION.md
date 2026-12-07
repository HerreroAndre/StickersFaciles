# Fase 3C — Exportación estática definitiva

Registro: 2026-12-07, America/Buenos_Aires. Rama comprobada antes de editar: feature/phase-3; árbol inicialmente limpio.

## Autorización y evidencia

Fase 3B revisada documentalmente y aprobada por el usuario. Autorización expresa exclusiva para implementar 3C y actualizar las referencias de alcance de AGENTS.md. Se conservan todas sus restricciones restantes. El informe satisfactorio del usuario sobre las pruebas puntuales de 3A permanece como evidencia comunicada, sin inventar dispositivo, Android ni versiones de clientes.

No se ejecutan exportaciones reales, instalaciones, emuladores, pruebas visuales ni instrumentadas. Las pruebas generales se acumulan para Fase 6. El proveedor de producción no se considera validado por la POC anterior.

Discrepancias informadas antes de editar: AGENTS.md limitaba a 3A y los documentos de cierre de 3B todavía indicaban 3C sin autorización. La instrucción actual las sustituye expresamente.

## Contrato y fuentes oficiales

Consulta puntual: **2026-12-07**, rama main pública mutable de [WhatsApp/stickers](https://github.com/WhatsApp/stickers). Revisión del mismo contrato utilizado en 3A; sin cambio sustancial observado en el perfil estático. No se copió código de la muestra.

- [README Android](https://github.com/WhatsApp/stickers/blob/main/Android/README.md): formato, cantidades, icono y exposición conservadora de hasta diez paquetes; adición individual por paquete, sin “agregar todos”.
- [Validador oficial](https://github.com/WhatsApp/stickers/blob/main/Android/app/src/main/java/com/example/samplestickerapp/StickerPackValidator.java): límites en bytes, metadatos, emojis y accesibilidad. Se conservan las diferencias documentadas entre recomendaciones del README y permisividad de la muestra.
- [ContentProvider oficial](https://github.com/WhatsApp/stickers/blob/main/Android/app/src/main/java/com/example/samplestickerapp/StickerContentProvider.java): endpoints, MIME, columnas y emojis separados por comas.
- [Manifest](https://github.com/WhatsApp/stickers/blob/main/Android/app/src/main/AndroidManifest.xml): permiso externo de lectura singular com.whatsapp.sticker.READ y proveedor exportado.
- [AddStickerPackActivity](https://github.com/WhatsApp/stickers/blob/main/Android/app/src/main/java/com/example/samplestickerapp/AddStickerPackActivity.java): intent oficial, extras y rechazo informado por validation_error.
- [WhitelistCheck](https://github.com/WhatsApp/stickers/blob/main/Android/app/src/main/java/com/example/samplestickerapp/WhitelistCheck.java): clientes Consumer/Business, autoridades específicas, consulta is_whitelisted y columna result.

El repositorio de referencia no certifica ninguna versión instalada. Los datos de dispositivo/cliente y el alta/envío efectivos siguen pendientes. No se investigan de nuevo sonido, animaciones ni acceso a datos internos.

## Perfil aplicado

| Recurso o dato | Perfil local de exportación |
| --- | --- |
| Stickers | WebP realmente estático, 512 × 512, máximo 102400 bytes; transparencia real. |
| Paquete | 3–30 estáticos, sin mezcla con animados o sonoros. |
| Icono | PNG estático, 96 × 96, máximo 51200 bytes. |
| Nombre/editor | Obligatorios, hasta 128 unidades UTF-16, sin controles; nombre dividido incluye sufijo dentro del límite. |
| Identificador externo | sf_ más UUID sin guiones, ASCII conservador y menor de 128 caracteres. |
| Emojis | 1–3 secuencias editables, separadas por comas; sintaxis local conservadora para bases, variantes, tonos, banderas regionales, keycaps y uniones ZWJ. No clasificación remota. |
| Accesibilidad | Nombre lógico limitado a 125 unidades UTF-16 como alternativa descriptiva. |
| Publicación | Hasta diez identidades publicadas por aplicación; preparado privado no consume una plaza. No se afirma que todas las versiones de ambos clientes impongan idéntico límite. |

Las restricciones pertenecen exclusivamente al adaptador de exportación. Biblioteca, fuentes y paquetes locales mantienen su comportamiento anterior y su cantidad sin límites externos.

## Flujo y pantallas

Un flujo común desde detalle individual, selección múltiple de Biblioteca, detalle de paquete local y WhatsApp → Exportaciones propias:

1. Seleccionar/completar desde Biblioteca, con tipos y cantidades. Se conserva orden inicial del paquete o de selección. Animados/sonoros se muestran excluidos y requieren confirmación explícita.
2. Revisar configuración: nombre, publisher inicialmente Stickers Faciles, emojis genéricos editables y un sticker como icono por parte. Vista previa de división y orden antes de preparar.
3. Preparar fuera del hilo principal. Progreso por recursos efectivamente terminados, con posición del elemento actual, errores y cancelación; no porcentaje temporal estimado.
4. Revisar imágenes derivadas reales, icono, cantidad, bytes y calidad mínima con pérdida cuando se utilizó. Los snapshots permanecen privados.
5. Confirmar exposición del paquete y elegir Consumer o Business. Cada paquete se agrega por separado mediante la acción oficial; no ACTION_SEND ni alta de un sticker aislado.

Menos de tres: completar con stickers reales de Biblioteca o cancelar. Más de treinta: seleccionar subconjunto o dividir; nunca duplicar relleno. Agregar a un paquete ya exportado requiere actualizarlo y se identifica explícitamente como pendiente de 3D, sin simularlo. Modificar configuración después de preparar genera otra identidad independiente.

La sección de exportaciones conserva preparados/publicados/recursos rotos y últimas observaciones por cliente. El contenido completo se despliega para revisarlo, además de la vista resumida. No hay preferencias nuevas.

## Pipeline nativo y calidad

StaticExportConverter es independiente del futuro editor. Accede a archivos originales resueltos por LibraryRepository, verifica primero su hash y nunca los abre para escritura.

- Inspección del contenido mediante ImageDecoder; PNG/JPEG/WebP estáticos exclusivamente. Rechaza animaciones y también chunks APNG acTL o WebP ANIM/ANMF, incluso cuando un decoder solo mostraría una imagen inicial.
- Decodificación software con tamaño objetivo acotado a 512 o 96, sRGB y rechazo de imágenes parciales. ImageDecoder aplica la orientación EXIF codificada.
- Si un WebP ya cumple dimensiones, tamaño, tipo y transparencia real, se copia byte a byte a su recurso independiente.
- En otro caso, lienzo ARGB transparente, ajuste proporcional centrado a un área de 480 px (icono 90 px). Se preserva todo el contenido, sin recorte, deformación ni eliminación de fondo.
- Primero se intenta WebP lossless en API 30+. Si no cabe, calidades con pérdida 100, 95, 90, 85, 80, 75 y 70 en orden descendente. API 29 usa el encoder WEBP disponible en esa API; no invoca los enums nuevos. Máximo ocho intentos en API 30+, siete en API 29.
- Se elige el primer intento que cabe. No se reduce la resolución contractual ni se baja de 70. Si no cabe, error específico; nunca se descarta parte del contenido.
- PNG del icono, a partir del sticker derivado seleccionado. Los bitmaps/streams se liberan en finally/use. Se sincronizan bytes de salida antes de moverlos.
- Se revalida el archivo generado, con formato detectado, dimensiones, animación, transparencia, bytes y hash. La calidad percibida requiere revisión humana: una cifra del encoder no garantiza equivalencia visual.
- Cancelación comprobada antes/después de decodificación/compresión y en copias/hash por bloques. Una llamada nativa en curso debe retornar antes de observar la cancelación.

Sin dependencias nuevas ni actualizaciones de versiones. Se utilizan APIs disponibles en el SDK mínimo o protegidas por versión; no libwebp externo, EXIF de terceros, FFmpeg, IA ni motores para fases futuras.

## División

Se forman partes de hasta treinta elementos; si la última contiene uno o dos, se transfieren al inicio de esa parte los últimos elementos de la anterior hasta alcanzar tres. Se mantiene exactamente la secuencia global.

Ejemplos: 31 → 28+3; 32 → 29+3; 33 → 30+3; 60 → 30+30; 61 → 30+28+3; 62 → 30+29+3.

Sufijos (parte/total), identidades externas independientes y una confirmación por parte. No se modifica el paquete local. Colecciones grandes pueden prepararse aunque el perfil conservador impida publicar todas las partes simultáneamente.

## Room v3 y snapshots

MIGRATION_2_3 crea cuatro tablas e índices, conservando las diez tablas v2. No hay fallback destructivo; se mantiene la cadena v1→v2→v3 y los tres esquemas exportados.

| Tabla | Responsabilidad |
| --- | --- |
| ExportPack | UUID interno, ID externo único y estable, origen local opcional, nombre/editor congelados, fecha y puntero a snapshot publicado. |
| ExportSnapshot | ID independiente, FK RESTRICT a exportable, versión única por paquete, icono/hash/bytes, generación y PREPARED/PUBLISHED/BROKEN. |
| ExportSticker | Snapshot/posición como PK, origen lógico opcional, nombre seguro único, hash/bytes/dimensiones, emojis, accesibilidad y calidad utilizada. |
| ExportObservation | PK paquete/cliente, último intento, momento observado, resultado, estado conocido/desconocido y versión del cliente consultada. |

El tipo es estático por construcción y validación; no se duplica en cada fila. Los metadatos del exportable no se editan después de preparar, por lo que creación también representa su modificación inicial. No se anticipan operaciones de actualización ni una segunda versión publicada. Las referencias de procedencia local no son FK con cascada: eliminar un paquete local no altera exportaciones.

## Almacenamiento, publicación y recuperación

Directorio exclusivo noBackupFilesDir/exports, separado de media y del laboratorio:

- staging/UUID por parte activa.
- snapshots/ID con archivos s_ID_000.webp y s_ID_icon.png; nombre inmutable vinculado al snapshot.
- recovery/UUID conserva temporales interrumpidos y directorios movidos sin registro confirmado.

Se construyen y validan todas las partes antes de insertar sus filas en una única transacción Room. Cada directorio se mueve atómicamente cuando el sistema lo soporta, con alternativa de movimiento en el mismo volumen. La confirmación DB final es no cancelable una vez comenzada; se completa o revierte. No se anuncia preparación parcial.

Un fallo antes de confirmar Room puede dejar directorios sin referencia; el siguiente inicio los aparta conservadoramente. Temporales activos se retiran al terminar bajo mutex. No se purgan snapshots preparados/publicados ni recovery. Preparación y publicación comparten mutex y Room confirma el estado/puntero juntos.

Publicar requiere otra validación completa y el límite conservador, tras confirmación del usuario. Al iniciar se comprueba integridad; si falta o está corrupto un recurso, el snapshot queda BROKEN y deja de exponerse, conservando sus archivos y datos. El proveedor también comprueba presencia/tamaño y valida el hash del recurso abierto.

No existe una transacción atómica conjunta entre Room y disco ni garantía frente a fallo físico. Una cancelación concurrente al commit puede dejar una preparación completa persistida, recuperable desde Exportaciones propias, sin alta automática.

## Proveedor de producción y seguridad

Autoridad fija **com.dmc.stickersfaciles.stickers**, distinta de com.dmc.stickersfaciles.poc.stickers. Disponible en main/debug/release.

Endpoints: metadata, metadata/ID, stickers/ID y stickers_asset/ID/nombre. Columnas y MIME del contrato oficial; icono PNG y stickers WebP. Lectura protegida por com.whatsapp.sticker.READ, sin redefinirlo. Escritura además protegida por permiso propio EXPORT_WRITE signature, y rechazada en los métodos incluso para llamadas locales. grantUriPermissions=false.

Validación exacta de esquema/autoridad/path codificados, segmentos e IDs; no query ni fragment; sin traversal, variantes codificadas, rutas arbitrarias, SQL de selección, argumentos, orden o columnas ajenas. Recursos resueltos exclusivamente por filas publicadas y nombres registrados, nunca por una ruta libre. No sirve originales, miniaturas, candidatos, DB, preferencias o recovery.

onCreate no abre Room ni convierte imágenes. Las consultas solo leen catálogo publicado, acotado a diez paquetes; cada llamada DB construye un snapshot consistente. El archivo abierto se verifica con un hash de como máximo 100 KiB. El Binder espera esa lectura local acotada, no una conversión ni un escaneo de biblioteca.

Se aplicó la guía android-permissions-security del IDE, respetando el contrato externo de lectura y la prohibición del usuario de concesiones amplias.

### Garantías entre llamadas

En 3C no se reemplaza el snapshot de una identidad publicada. Metadatos, lista y nombres apuntan siempre a los mismos bytes, incluso con peticiones paralelas o muerte del proceso. No se requiere fijación por UID ni sesiones en memoria. Los archivos publicados no se borran.

El contrato externo no ofrece una transacción global entre llamadas; corrupción/almacenamiento inaccesible puede hacer fallar lecturas posteriores. La futura actualización de una identidad requiere un diseño explícito en 3D; no se extrapola la solución experimental de sesiones por UID.

## Clientes y resultados

Visibilidad específica de com.whatsapp, com.whatsapp.w4b y sus dos proveedores de consulta. Sin QUERY_ALL_PACKAGES ni enumeración de contenido ajeno.

Intent explícito por cliente: com.whatsapp.intent.action.ENABLE_STICKER_PACK, con sticker_pack_id, sticker_pack_authority y sticker_pack_name. Sin datos personales ni concesiones URI generales.

Se distinguen no disponible, acción no resuelta, fallo al lanzar, pendiente, retorno, cancelación/sin confirmación, rechazo declarado y previamente agregado. Cada cliente tiene estado ADDED, NOT_ADDED, UNKNOWN o UNAVAILABLE independiente. Solo una consulta result=1 produce ADDED; ni launch ni RESULT_OK lo implican.

SavedStateHandle conserva correlación del intent y los IDs de la revisión preparada durante recreación. Si se pierde el resultado externo, persiste PENDING/UNKNOWN; Consultar estado permite recuperar una observación. La consulta no prueba envío ni refresco visual de caché. No se almacenan mensajes crudos de rechazo, conversaciones, cuentas ni información de contactos.

## Verificación automatizada

Registro intermedio: debug y APK instrumentado compilados; 64 pruebas JVM aprobadas. Se corrigió la invocación de AAPT2 y una incidencia de Lint/FIR evitando accesores Java sobre un parámetro implícito en el proveedor. Lint se mantiene habilitado.

**Comprobación final correcta** por MCP Gradle de Android Studio, después de los ajustes de recuperación, metadatos y selección:

`.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:assembleDebugAndroidTest :app:verifyReleasePocIsolation --console=plain`

Resultado: **Build finished successfully; 68 passed, 0 skipped, 0 failed**. Se conservan las 55 pruebas anteriores y se añaden 10 de ExportProfileTest y 3 de ExportFilesTest. Las 15 nuevas pruebas instrumentadas (2 migración, 6 conversión, 7 persistencia/proveedor) y las anteriores se compilaron, no se ejecutaron. Se construyó release y pasó Lint vital y el verificador del APK.

Se observó una lectura transitoria de JSON incompleto al exportar el esquema desde KSP debug/release simultáneamente durante su cambio. El esquema final se comprobó como JSON válido; se ordenaron las tareas de exportación con mustRunAfter para evitar esa carrera, sin cambiar dependencia ni formato. La secuencia posterior pasó.

git diff --check: código 0, sin salida. Rama feature/phase-3 conservada. Esquemas v1/v2 intactos según estado Git; esquema v3 generado por Room. No se realizaron commits/push ni operaciones reales de WhatsApp.

Pruebas preparadas:

- ExportProfileTest: cantidades 0/1/2/3/30/31, bytes/+1, dimensiones, formato, transparencia, integridad, intervención, metadatos, emojis, rutas, división y estados no inferidos.
- ExportFilesTest: copia/hash reales con temporales JVM, rutas, movimiento, integridad y reconciliación conservadora.
- ExportMigrationTest: conservación v2→v3 de biblioteca/favoritos/etiquetas/relaciones/fuentes/candidatos/decisiones/configuración, y cadena desde v1.
- StaticExportConversionTest: transparencia, proporciones/márgenes, EXIF, copia compatible, icono, corrupción, fallos del encoder, búsqueda acotada y cancelación.
- ExportPersistenceProviderTest: preparación privada, publicación completa, IDs estables, independencia, contrato, rutas/proyecciones/SQL/escritura, corrupción/recovery, cancelación, observaciones independientes y manifest.

Las tres últimas suites son instrumentadas: **solo compiladas, no ejecutadas**. Las suites anteriores de Fases 1/2/3A/3B se conservan.

verifyReleasePocIsolation inspecciona el APK release: clases/Activity/proveedor/autoridad/permiso/recursos del laboratorio ausentes. El intent y permiso oficial de producción dejan de ser falsos positivos. Además decodifica el manifest con AAPT2 y exige el proveedor definitivo habilitado/exportado, autoridad y permisos esperados y sin concesiones URI; sin QUERY_ALL_PACKAGES. No se desactivó Lint ni se relajó el aislamiento experimental.

## Criterios de aceptación al cierre

| Criterio | Implementación y evidencia |
| --- | --- |
| Entradas reales Biblioteca/Paquetes, metadatos y división | Implementadas; reglas JVM aprobadas. Recorrido visual e interacción pendientes. |
| Conversión estática, EXIF, proporciones, tamaño y originales | Implementados con APIs nativas; seis casos instrumentados compilados. Calidad y ejecución Android pendientes. |
| Cantidad insuficiente y contenido mixto | Completar desde Biblioteca/cancelar y exclusión confirmada. Agregar a un exportado se muestra pendiente de 3D. |
| Snapshots y Room v3 no destructivo | Implementados; archivos/hash/rutas/recovery JVM probados. Migración/Room real solo compilados. |
| Proveedor seguro de producción y aislamiento del laboratorio | Implementados; manifest/APK release comprobados. Contrato de ejecución/permiso externo pendiente en dispositivo. |
| Consumer/Business, resultado y consulta propios | Implementados, con desconocido explícito y datos separados. Alta/envío/consulta reales pendientes por cliente. |
| Conservación de fases anteriores | 55 pruebas previas siguen aprobadas; sin cambios en importador, sincronización ni dependencias. Regresión manual acumulada para Fase 6. |
| Compilación y pruebas unitarias | Secuencia solicitada completa correcta, 68/68 JVM. Instrumentadas solo compiladas. |

Inventario de cierre: 17 archivos nuevos (nueve Kotlin de exportación, dos suites JVM, tres instrumentadas, recurso XML, esquema v3 y este documento) y 16 modificados. Lista agrupada con rutas en PROGRESS.md; no se cambió código del laboratorio ni esquemas anteriores.

## Recorridos acumulados para Fase 6

Conservar todos los recorridos de PHASE_2_VALIDATION.md y PHASE_3B_VALIDATION.md, más:

1. Ejecutar las suites instrumentadas nuevas en API 29, API 30 y Android reciente; registrar fecha, modelo, Android/API y resultados.
2. Actualizar una instalación real v2 con favoritos, etiquetas, paquetes, ambas fuentes, candidatos, decisiones y opciones. Comprobar migración sin pérdida.
3. PNG transparente, JPEG con ocho orientaciones EXIF, WebP estático válido, imágenes grandes horizontales/verticales, archivos corruptos/APNG/animados. Comparar hashes originales antes/después.
4. Revisar cada derivado sobre fondos claros/oscuros y calidad al requerir compresión. Confirmar transparencia real, relación de aspecto y contenido íntegro; no aceptar pérdida perceptual por un umbral numérico.
5. Selección individual/múltiple, paquete vacío/1/2/3/30/31/32/33/60/61/62, subconjunto y mixtos con exclusión confirmada. Elegir icono por parte, emojis y nombres largos divididos.
6. Cancelar en copia/compresión, matar proceso antes/después del movimiento/commit, reabrir. Comprobar preparados completos recuperados, huérfanos conservados y ningún parcial expuesto.
7. Poco espacio, medios faltantes, corrupción de snapshot y reinicio. Mensaje recuperable, snapshot BROKEN no servido, sin purgar recursos anteriores.
8. Probar cada endpoint desde llamantes con/sin permisos; escrituras/modes, URIs codificadas, proyecciones y rutas maliciosas. Confirmar ausencia de acceso a originales y directorios privados.
9. Consultas paralelas y reinicio de proceso entre metadata/lista/archivos. Los mismos nombres deben devolver los mismos bytes.
10. Por separado en Consumer y Business: cliente ausente/deshabilitado/antiguo, acción ausente, cancelar, rechazo, retorno sin datos, pendiente y paquete ya agregado. Registrar versión y observación.
11. Confirmar manualmente alta, selector y envío como stickers de cada recurso real en un destino propio/consentido, sin incorporar conversaciones al repositorio.
12. Preparar más de diez paquetes; publicar hasta el perfil conservador y comprobar bloqueo del siguiente sin pérdida de preparados. No inferir el límite real del otro cliente.
13. Cambiar/reordenar/eliminar paquete local después de preparar/publicar; snapshot y bytes anteriores intactos. Reimportar/importar fuentes no debe modificarlo.
14. Rotación, proceso recreado durante intent, back, cambio de pestaña, tema, TalkBack, fuente grande, contraste, memoria y latencia Binder con catálogo completo.
15. Verificar release instalado solo por decisión del usuario: proveedor definitivo presente y laboratorio ausente. La inspección del APK no demuestra lectura externa real.

## Límites y puerta de Fase 3D

Implementación estática y validación automática no equivalen a aceptación de clientes reales. Continúan pendientes alta/envío, permisos IPC externos, calidad perceptual, OEM, espacio/interrupciones reales y ejecución de suites instrumentadas.

Sin actualización/reemplazo/borrado de paquetes publicados, purga, respaldo, editores, animaciones, audio ni nuevas POC. Incorporar a un paquete ya exportado se muestra pendiente porque implica actualizar su snapshot. El límite de diez puede requerir administración posterior; no se sortea eliminando recursos en uso.

Antes de comenzar 3D: revisión documental de 3C y autorización expresa; acordar versionado/refresco/caché, conservación de recursos en uso, política de retiro y recuperación de resultados. Mantener los límites de evidencia y los recorridos aplazados. No se inicia 3D.
