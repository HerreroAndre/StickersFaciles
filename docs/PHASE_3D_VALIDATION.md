# Fase 3D — Administración de integraciones

Registro: 2026-12-07, America/Buenos_Aires. Rama feature/phase-3 comprobada antes de editar; árbol inicialmente limpio. Fase 3C revisada documentalmente y aprobada por el usuario. Autorización exclusiva para 3D y actualización del alcance de AGENTS.md. No se inicia Fase 4 ni nuevas POC.

## Contexto y discrepancias

Se revisaron requisitos, arquitectura, roadmap, progreso, investigación, validaciones 2/3A/3B/3C y las implementaciones de biblioteca, paquetes, sincronización, conversión, persistencia y proveedor.

El IDE informó una actualización externa de 3.json. El archivo leído mantiene el hash de identidad 398b7b1928649a894306cc37aa61802f y Git no lo muestra modificado. Se conserva sin sobrescribirlo. Las referencias de autorización todavía limitaban a 3C; se informó antes de editar y se actualizaron conforme a la autorización actual.

El informe satisfactorio del usuario sobre pruebas puntuales de 3A sigue siendo evidencia comunicada, sin inventar dispositivo, Android, versiones o desglose. No demuestra el comportamiento del proveedor definitivo ni el refresco de versiones de producción.

## Fuentes oficiales y capacidades

Consulta puntual: **2026-12-07**, rama pública main mutable de [WhatsApp/stickers](https://github.com/WhatsApp/stickers), limitada al alcance de administración. No se copió código de la muestra.

- [README Android](https://github.com/WhatsApp/stickers/blob/main/Android/README.md), apartados de proveedor, intent, consulta y versionado: identidad por autoridad/identifier; cambios anunciados mediante image_data_version; caché y límite conservador.
- [WhitelistCheck](https://github.com/WhatsApp/stickers/blob/main/Android/app/src/main/java/com/example/samplestickerapp/WhitelistCheck.java): consulta propia independiente por Consumer/Business; informa agregado o no agregado, no versión instalada.
- [AddStickerPackActivity](https://github.com/WhatsApp/stickers/blob/main/Android/app/src/main/java/com/example/samplestickerapp/AddStickerPackActivity.java): solicitud mediante el intent oficial y posibles rechazos/retornos.

| Categoría | Conclusión aplicada |
| --- | --- |
| Documentado | ID externo estable, versión de datos al cambiar contenido, alta confirmada por usuario y consulta binaria de paquetes propios. |
| Caché documentada | avoid_cache está obsoleto; el README indica que desde WhatsApp 2.25.9.78 se ignora. No se utiliza como mecanismo de invalidación. |
| Comunicado por usuario | Resultado global satisfactorio de las POC 3A. No se extrapola a versiones o dispositivos no proporcionados. |
| Pendiente de evidencia real | Latencia de refresco, efecto de reintentar el intent en un paquete agregado, cambios visibles y enviables, retirada y caché por cada cliente. |
| No ofrecido por el contrato revisado | Consulta de la versión realmente cargada por cliente, borrado remoto oficial o transacción compartida entre llamadas al proveedor. |

El reintento utiliza la acción de alta oficial con identidad estable; no se presenta como un nuevo protocolo de actualización garantizada. No se bloquea por estar agregado: ese dato no demuestra que esté actualizado.

## Administración y flujos

Desde WhatsApp → Administrar exportaciones:

- Resumen de preparados, publicados, cambios pendientes, retirados y dañados; plazas utilizadas/disponibles del perfil conservador de diez identidades activas.
- Búsqueda por nombre y filtros Todos/Preparados/Publicados/Con cambios/Retirados/Dañados.
- Tarjetas con icono, tipo estático, cantidad, versión propuesta/publicada, última modificación, estado local y observaciones independientes.
- Detalle de contenido, metadatos, generación/publicación, integridad, versiones históricas, origen local cuando existe y estados externos.
- Preparación de modificación, agregar/quitar/reordenar, emojis, nombre/editor e icono. Todos los cambios generan otra preparación privada.
- Confirmación explícita para publicar, restaurar como nueva versión, adoptar el origen completo, retirar o republicar.
- Comprobar integridad, reconstruir desde originales disponibles o reutilizar historia íntegra. Si no se dispone de recursos suficientes, se informa la limitación y se ofrece retiro.

Las entradas individuales/múltiples de Biblioteca y desde Paquetes conservan el flujo común de selección. Ahora permiten elegir un destino exportable, ver cantidad/plazas y abrir una propuesta combinada. IDs lógicos y hashes conocidos evitan agregar accidentalmente lo que ya está. El repositorio vuelve a comprobar duplicados por identidad, hash original o bytes derivados.

Si una propuesta supera treinta se conserva para que el usuario quite elementos, vuelva a preparar otro paquete o cancele. Si queda por debajo de tres no puede prepararse/publicarse; puede completarse con Biblioteca o retirarse explícitamente. No hay relleno ni límites sobre paquetes locales.

## Modelo Room v4

MIGRATION_3_4 amplía las cuatro tablas de exportación, sin cambiar ni eliminar las diez tablas anteriores. Cadena completa v1→v2→v3→v4, sin fallback destructivo. Esquemas anteriores conservados y 4.json generado por Room.

| Tabla | Campos de 3D y semántica |
| --- | --- |
| ExportPack | Identidad externa permanente, origen opcional, puntero publicado; modified y retiredAt. Los campos name/publisher representan la publicación actual o el nombre inicial antes de publicar. |
| ExportSnapshot | name/publisher congelados, publishedAt nullable, integrity UNKNOWN/VALID/BROKEN, sourceMode FULL/SUBSET y originName. Se conserva generación, versión única por identidad, icono/hash/bytes y estado de preparación/exposición. |
| ExportSticker | sourceHash identifica el contenido original que produjo el derivado; sourceName, sourceOrder y baselineHash registran el origen observado al aceptar la preparación. Se conservan nombres, hashes, orden, emojis y accesibilidad inmutables. |
| ExportObservation | attemptedVersion y attemptFinished separan el intento de la observación. Se conservan lastAttempt, observed, result, knownState y clientVersion por cliente. No hay una columna de versión externa instalada inventada. |

La migración congela los metadatos v3 existentes en su snapshot. La fecha histórica de publicación v3 no existía: publishedAt=0 identifica exposición previa con fecha desconocida, explícita en la UI. No se infiere su fecha a partir de generación.

Los fingerprints/órdenes históricos de origen v3 desconocidos quedan null y se tratan conservadoramente como subconjunto. No se reconstruye retrospectivamente una intención de sincronización. Se conserva el último resultado observado, sin atribuir una versión al intento antiguo.

Los snapshots migrados quedan UNKNOWN hasta revalidación; no se ofrecen en el catálogo o como históricos mientras no sean VALID. Es necesario abrir el administrador tras migrar para revalidarlos. Un intento de ampliar la frontera a UNKNOWN fue rechazado por revisión automática; se mantuvo la alternativa estricta, sin cambiar permisos ni debilitar controles.

## Diferencias con el origen

ExportManagement contiene reglas puras; el repositorio obtiene biblioteca, pertenencias y hashes reales fuera del hilo principal.

FULL solo se registra cuando el contenido y orden exportados representan el paquete local completo, o después de adoptar expresamente ese origen. En partes divididas, subconjuntos o selecciones modificadas, SUBSET conserva la selección aceptada.

Se distinguen incorporaciones/retiradas, orden relativo, nombres, nombre de origen, incompatibles, archivos ausentes y contenido efectivo. No se depende de fechas. Los elementos fuera del subconjunto se cuentan como informativos, sin marcar adiciones pendientes.

sourceOrder registra el orden del origen observado al preparar, separado del orden de exportación. Así un reordenamiento manual no crea inmediatamente un falso cambio pendiente. Un sticker añadido desde Biblioteca que nunca perteneció al origen no se considera retirado de él. baselineHash permite conservar deliberadamente un derivado histórico sin confundirlo con una actualización automática del original; sourceHash sigue sirviendo para reutilización segura.

Eliminar el paquete local no elimina exportaciones ni snapshots. Se informa origen ausente y continúa la administración independiente. Los snapshots jamás se sincronizan automáticamente. Adoptar el paquete completo requiere confirmación y revisión, y puede generar una propuesta incompatible o demasiado grande que habrá que ajustar.

## Preparación, versiones y publicación

ExportRepository conserva el único conversor/validador de 3C. Los originales solo se leen. Las nuevas versiones copian recursos previos después de verificar hash/perfil o convierten originales compatibles; el icono histórico se copia sin cambios al restaurar.

Número propuesto: máximo de todos los números persistidos más uno, incluidos privados. Nunca se reutiliza un número publicado. Los intentos interrumpidos sin registro no son versiones publicadas; sus directorios se conservan para reconciliación.

La preparación comprueba que el editor parta de la última preparación conocida. El mutex serializa operaciones y la transacción repite la comprobación, además del índice único paquete/versión. Una edición concurrente obsoleta falla como conflicto en vez de sobrescribir otra.

Tras generar, validar y mover todos los recursos, una transacción registra el snapshot completo. La confirmación local cambia el puntero y marca publicación en otra transacción. No se publican versiones históricas con un número inferior: Restaurar crea una nueva versión superior. Una republicación sin cambiar contenido puede reactivar la misma versión vigente, manteniendo ID, bytes y primera fecha de exposición.

Mientras haya un resultado externo correlacionado pendiente, la UI evita cambiar publicación o retirar hasta consultar el estado. Esto reduce interferencias propias; no impide solicitudes espontáneas del cliente.

No hay atomicidad conjunta disco/Room ni durabilidad garantizada frente a fallo físico. Cancelar antes del commit deja vigente la publicación anterior. Una cancelación durante el commit no cancelable puede dejar una preparación completa, recuperable en historial.

## Proveedor multiversión

Se mantienen autoridad, endpoints, permiso externo com.whatsapp.sticker.READ, permiso propio signature de escritura, rechazo de escritura y grantUriPermissions=false. Rutas codificadas estrictas, proyecciones oficiales y ningún acceso a originales/miniaturas/candidatos/DB/preferences/recovery.

Catálogo metadata/stickers: solo puntero activo no retirado y snapshot VALID que fue publicado. Cada llamada se resuelve con una transacción Room consistente; no se usa el snapshot más reciente privado.

Archivos: el nombre contiene el ID inmutable del snapshot. Se busca esa versión registrada del mismo paquete; debe haber sido publicada y tener integridad VALID. Esto sigue funcionando con un proveedor recreado, después de una actualización y tras un retiro local. Las preparaciones privadas nunca son accesibles externamente.

La apertura compara tamaño/hash y sirve exclusivamente los bytes registrados. Los recursos no se sobrescriben ni se purgan. La lectura binaria no decodifica ni convierte; el hash individual está acotado al perfil estático. La resolución de identidad/nombre utiliza índices y no recorre la biblioteca.

### Garantías y límites

- Un metadata y su cursor corresponden a una versión completa dentro de esa llamada.
- Una URI histórica autorizada no cambia de bytes aunque cambie el puntero o muera el proceso.
- Se conservan los recursos necesarios para solicitudes anteriores y paralelas, sin sesiones por UID.
- No existe un token de transacción externo que vincule metadata de una llamada con stickers de otra: un cambio entre ambas puede mostrar versiones diferentes. Los nombres inmutables evitan servir bytes equivocados para los nombres ya recibidos.
- La corrupción o inaccesibilidad posterior puede revocar una lectura. Revalidación retira del catálogo una versión BROKEN, conserva sus datos y permite reparar mediante otra versión.
- No se promete refresco inmediato ni coherencia global de varias llamadas externas. Se requiere prueba real por cliente.

La arquitectura del laboratorio debug no se reutiliza como sesión de producción. Su aislamiento y el verificador release permanecen intactos.

## Retiro, plazas e historia

Se cuentan identidades activas con puntero publicado y sin retiredAt, incluso si su versión está dañada. Una actualización de la misma identidad no consume otra plaza; una nueva publicación/republicación debe tener plaza. Los preparados no consumen plazas.

El retiro consulta estados disponibles, advierte consecuencias y requiere confirmación. Retira de metadata y stickers, libera una plaza local y conserva datos/archivos. No elimina el paquete del selector remoto. La UI indica usar el administrador de stickers del cliente para retirarlo manualmente, reconociendo que la ubicación varía según versión.

Tras retiro, se mantiene acceso histórico de lectura únicamente a recursos registrados de versiones publicadas y VALID, bajo el permiso oficial. Esto no garantiza que el cliente conserve funcionalidad si intenta consultar metadatos retirados. Republicar requiere validación y plaza; nunca se liberan plazas borrando archivos silenciosamente.

Historia: todas las preparaciones y versiones expuestas quedan registradas, con metadatos congelados, fechas, integridad y contenido. Se pueden revisar/restaurar versiones íntegras como nuevas. No se implementa purga; Fase 7 deberá acordar política, referencias en uso, recuperación y riesgo de clientes con caché antigua antes de cualquier eliminación.

## Recuperación

Inicialización/revalidación verifican recursos, secuencia de posiciones, cantidad y metadatos; una inconsistencia queda BROKEN. La reconciliación considera **todos** los snapshots, no solo el más reciente: nunca mueve a recovery una versión histórica referenciada.

Temporales/directorios sin registro se apartan conservadoramente a recovery; no se intenta publicarlos ni deducir su identidad. Los dañados se conservan. Revalidar puede recuperar el estado si los mismos recursos vuelven a ser íntegros.

Reconstruir usa originales disponibles mediante el mismo pipeline, crea otra versión y preserva los archivos dañados publicados. Restaurar historia íntegra también crea otra versión. Sin originales suficientes ni historia válida no se garantiza recuperación: completar selección, revisar o retirar explícitamente.

## Clientes, estados y pendientes

Consultas separadas al abrir/reabrir detalle, después de retornos y por acción manual. No se abren clientes automáticamente. La comparación/listado es local; exportar o reintentar siempre requiere gesto y confirmación. WorkManager de 3B no participa.

Se distinguen:
1. Estado local y retiro.
2. Versión local publicada.
3. Versión local intentada por cliente.
4. Resultado del intent (pendiente/retorno/cancelación/rechazo/error).
5. Última observación agregado/no agregado/desconocido/no disponible.
6. Versión del cliente consultado y fecha.
7. Versión realmente cargada: **desconocida**, porque la consulta no la ofrece.

Consultar no borra ni transforma un resultado de intent pendiente en éxito. SavedStateHandle conserva correlación durante recreación; Room conserva el intento aunque no llegue callback. Se puede consultar y reintentar sin bucles automáticos. Observaciones de al menos 24 horas se marcan antiguas; una observación reciente tampoco es definitiva.

## Dependencias y arquitectura

Ninguna dependencia nueva ni actualización de versiones. Se mantienen API 29, módulo único, Kotlin/Compose/Material 3, DataStore, WorkManager, Room y constructor DI.

ExportManagement separa reglas puras; ExportRepository coordina versiones/archivos/Room; StaticExportConverter y ExportFiles se reutilizan. ExportViewModel expone StateFlow y operaciones cancelables; ExportManagerScreen implementa administrador/detalle/editor de selección, sin editor multimedia. Navegación conserva pantallas anteriores y permite consultar el origen local. Todas las nuevas cadenas de interfaz son recursos en español.

## Evidencia automática

Registro intermedio: secuencia solicitada correcta con **83 pruebas JVM aprobadas** (68 previas + 15 ExportManagementTest). Debug, APK instrumentado, release/Lint y aislamiento correctos. No equivale a ejecución de APIs de dispositivo.

ExportManagementMigrationTest: 2 casos preparados, conservación v3→v4 y cadena completa. ExportVersioningTest: 11 casos preparados para preparación/publicación, historia, icono restaurado, agregado/quita/orden, cantidades/duplicados, cancelación/concurrencia, retiro/republicación, plazas, corrupción/reparación y observaciones. **Instrumentadas solo compiladas, no ejecutadas.** Se mantienen todas las suites anteriores.

Comprobación posterior a esos ajustes: secuencia completa correcta con **84 passed, 0 skipped, 0 failed** (68 previas + 16 ExportManagementTest). Trece nuevas pruebas instrumentadas (2 migración + 11 administración/proveedor) compiladas, no ejecutadas. Se confirma esquema v4 exportado y git diff --check correcto. **Comprobación final posterior a todos los ajustes correcta:** Build finished successfully; **84 passed, 0 skipped, 0 failed**, ejecutando por MCP Gradle del IDE :app:assembleDebug :app:testDebugUnitTest :app:assembleDebugAndroidTest :app:verifyReleasePocIsolation --console=plain. Incluye Lint vital release y comprobación del proveedor definitivo/ausencia de laboratorio en el APK. El verificador no se modificó ni se desactivó. Esquema v4 leído como JSON válido, 14 tablas, identidad e7ecfc80c703a2e7d00c5717a8748b68. git diff --check correcto. Sin commits/merge/push.

## Inventario

Ocho archivos creados: ExportManagement.kt, ExportManagerScreen.kt, export_management_strings.xml, esquema 4.json, ExportManagementTest.kt, ExportManagementMigrationTest.kt, ExportVersioningTest.kt y este documento.

Dieciocho modificados: AGENTS.md/README.md; PROGRESS.md/ARCHITECTURE.md/ROADMAP.md/TECHNICAL_RESEARCH.md; Application/LibraryDatabase; ExportTables/ExportRepository/ProductionStickerProvider/ExportProfile/ExportViewModel/ExportScreen; WhatsAppScreen/PacksScreen/navegación; export_strings.xml.

Rutas agrupadas completas en [PROGRESS.md](PROGRESS.md). No se modificaron conversor, ExportFiles, ExportClients, dependencias, importador, sincronización, esquemas anteriores ni código del laboratorio.

## Criterios y límites de evidencia

| Criterio | Implementación | Evidencia automática / pendiente |
| --- | --- | --- |
| Administrador, filtros, detalle e historial | Completa | Compilación; interacción/visual/accesibilidad pendientes de Fase 6. |
| Agregar/quitar/ordenar/metadatos/icono | Nueva preparación y revisión | Reglas JVM y casos instrumentados compilados; ejecución Android pendiente. |
| Diferencias conservadoras con el origen | FULL/SUBSET, baseline por identidad/hash/orden | 16 casos JVM incluyen partes, origen eliminado, edición manual y desconocidos. |
| Identidad, versiones, restauración y concurrencia | Conservación e incremento persistente, conflicto optimista | Reglas JVM; persistencia real cubierta por suite compilada, no ejecutada. |
| Proveedor multiversión seguro | Puntero por llamada, históricos autorizados, privados excluidos | Manifest/APK release y rutas JVM previas; comportamiento IPC/lecturas instrumentadas pendiente. |
| Clientes, reintentos y observaciones | Independientes, sin inferir refresco | Reglas y compilación; intent/consulta/caché real pendientes por cliente. |
| Retiro, plazas y republicación | Confirmados, conservadores, sin borrado remoto | Límite JVM; suite transaccional compilada; efectos externos pendientes. |
| Reparación, integridad e historia conservada | Revalidación/copia/reconstrucción, sin sobrescritura/purga | IO JVM previo conservado; casos Android preparados para Fase 6. |
| Migración y conservación anterior | v3→v4 explícita, cadena completa y snapshots congelados | Esquema exportado y suites compiladas; migración instalada pendiente. |
| Regresión y aislamiento | Funciones previas preservadas | 68 JVM previas + 16 nuevas aprobadas, build completo y release verificado. |


Administrador, detalle, selección/orden/metadatos, comparación conservadora, versiones, historia/restauración, proveedor multiversión, consulta/reintentos, retiro/plazas/republicación y reparación están implementados. Las reglas puras se prueban en JVM; Room/proveedor/conversión se compilan como instrumentadas. Compatibilidad externa, calidad visual, caché y alta/envío de producción siguen pendientes.

No se ejecutaron emuladores, instalaciones, POC-02/04, pruebas generales manuales/visuales/instrumentadas ni exportaciones/actualizaciones reales. Sin commits/merge/push, servidores, cuentas, protocolos no oficiales, acceso a conversaciones, respaldo, papelera, purga ni editores.

## Recorridos acumulados para Fase 6

Se conservan íntegros PHASE_2_VALIDATION.md y PHASE_3B_VALIDATION.md, más todos los recorridos de PHASE_3C_VALIDATION.md:

1. Ejecutar las suites instrumentadas antiguas y nuevas; registrar fecha, modelo, Android/API y versiones de ambos clientes.
2. Actualizar instalaciones v1/v2/v3 con biblioteca, favoritos, etiquetas, paquetes, fuentes, candidatos, opciones y exportaciones. Comprobar conservación y revalidación inicial de snapshots migrados.
3. Administrador: búsqueda/filtros/resumen, datos independientes, detalle e historial, origen presente/eliminado y navegación de regreso.
4. Origen completo/subconjunto/parte dividida/selección independiente y modificación manual. Nuevos ajenos al subconjunto no deben sincronizarse ni marcar cambios indebidamente. Nombres, orden, bytes y archivos ausentes deben diagnosticarse sin depender de fechas.
5. Incorporar desde las tres entradas, duplicados lógicos y por bytes, superar treinta, quedar con menos de tres, completar/cancelar/retirar. Biblioteca y originales intactos.
6. Publicar v1, preparar v2 sin publicarla, consultar proveedor; v1 debe seguir vigente y v2 privada. Publicar v2 y solicitar archivos v1; mismos hashes.
7. Reordenar/editar emojis/icono/nombre/editor; restaurar v1 como v3 o superior. Metadatos antiguos congelados, contador sin retroceso.
8. Muerte de proceso y cancelación durante copia/conversión/movimiento/commit, dos editores concurrentes, disco lleno y registros/directorios huérfanos. Sin parciales expuestos ni pérdida de historia.
9. Consultas paralelas, cambio entre metadata/lista/archivos, reinicio del proveedor y clientes con caché antigua. Registrar mezcla entre llamadas sin presentarla como transacción global.
10. Integridad: recurso/icono corrupto, ausente, versión incompleta, hash incorrecto. Revalidar, reconstruir, restaurar o retirar; no sobrescribir una URI publicada.
11. Alcanzar diez identidades, actualizar una activa, rechazar la undécima, retirar con confirmación y ocupar la plaza. Republicar sin plaza debe fallar conservando sus recursos.
12. Retirar un paquete agregado en cada cliente: catálogo local ausente, archivos históricos válidos conservados. Observar consecuencias reales y eliminación manual remota, sin asumir resultado idéntico en Business.
13. Solicitar alta/actualización por cliente explícito, cancelar/rechazar/retornar/sin callback, proceso recreado y consulta posterior. Agregado no debe mostrar versión cargada conocida.
14. Medir refresco/caché y envío de contenido actualizado en un destino propio/consentido. No adjuntar conversaciones al repositorio.
15. API 29/30 y versiones recientes, tema/colores, TalkBack/fuente grande, orientación, scroll, grandes colecciones, memoria, latencia Binder y batería.
16. Mantener las comprobaciones de importación/sincronización/WorkManager/avisos de 3B; ningún reintento exportador debe programar apertura automática de clientes.
17. Inspeccionar release instalado solo por decisión del usuario, permisos reales entre procesos y ausencia del laboratorio. Build/inspección estática no sustituyen esas pruebas.

## Cierre de toda la Fase 3

| Subfase | Implementación | Evidencia y pendiente |
| --- | --- | --- |
| 3A | Laboratorio debug POC-01/POC-03. | Informe satisfactorio global del usuario; sin desglose de dispositivo/versiones. No se extrapola a producción. |
| 3B | Fuentes SAF, candidatos, deduplicación, lotes recuperables, WorkManager y avisos. | Build y 55 JVM al cierre histórico. Periodicidad, permisos y avisos reales acumulados para Fase 6. |
| 3C | Conversión estática, snapshots independientes, exportación y proveedor definitivo. | Build y 68 JVM al cierre histórico. Conversión/proveedor/migraciones instrumentadas compiladas; alta/envío real pendiente. |
| 3D | Administración, versiones, historia, retiro/plazas, reparación, observaciones y reintentos. | Reglas y compilación según evidencia de esta sección. Caché/refresco/IPC y suites instrumentadas pendientes de Fase 6. |

Fase 3 cierra su implementación estática y documentación sin certificar compatibilidad real de producción. Para Fase 4: revisión y autorización expresa, reutilizar biblioteca/originales y límite de exportación, mantener ediciones como copias y no anticipar eliminación de fondo ni animaciones. No se inicia Fase 4.
