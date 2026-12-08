# Fase 3E — Vinculación guiada y diagnóstico de acceso

Fecha: 2026-12-08 (America/Buenos_Aires). Rama comprobada: feature/phase-3. Auditoría PHASE_3E_AUDIT.md revisada y aprobada por el usuario; implementación autorizada exclusivamente para P0/P1/P2. Los tres cambios documentales de la auditoría estaban en staging al comenzar; se preservan sin commits ni cambios de índice.

## Cambios implementados

- Acciones Vincular WhatsApp y Vincular WhatsApp Business. Resolución del cliente dentro del perfil visible, fuentes previas, concesiones persistidas y ubicaciones candidatas modernas/heredadas.
- Reutilización de fuentes válidas sin reabrir el selector y sin destruir su identidad/candidatos/checkpoint. Ante necesidad de consentimiento, explicación breve y selector oficial con EXTRA_INITIAL_URI.
- Candidatas del proveedor externo estándar para los volúmenes montados identificados por StorageManager: primary solo si el volumen es primario; UUID para otros. Autoridad específica visible mediante queries, sin QUERY_ALL_PACKAGES y sin permisos de almacenamiento.
- Selección de otra sugerencia o de otra carpeta como alternativas secundarias. No se asegura que el selector respete la sugerencia ni que una carpeta exista antes de comprobar acceso.
- Navegación acotada dentro de un ancestro concedido mediante DocumentsContract. Solo se enumeran metadatos de los padres de una cadena candidata, no se recorren otras subcarpetas ni se inspeccionan sus archivos.
- URI de fuente conserva el árbol concedido y el documento efectivo cuando son distintos. Normalización, lectura de raíz, MIME de directorio y enumeración comprobadas antes del reemplazo. No se acepta un archivo como carpeta ni una ruta física como concesión.
- Persistencia solo de lectura cuando Android la ofrece. La lectura temporal permite importación inmediata; la detección periódica requiere persistencia vigente y elección del usuario. La liberación respeta otras fuentes y laboratorio que compartan el árbol.
- Estados de vinculación por cliente, errores específicos y reintentos de la operación fallida. La cancelación del selector no guarda una nueva fuente.
- Estado real del trabajo observado por nombre único de WorkManager: espera, ejecución, interrupción o fallo. Sin temporizadores que simulen escaneo. Los conteos de pendientes no se presentan como total de archivos encontrados.
- Importación puntual ACTION_OPEN_DOCUMENT, selección múltiple y ubicación inicial sugerida. ClipData/data se deduplican y pasan al LibraryViewModel existente, que conserva copia privada, validación multimedia y SHA-256. Sin crear fuente permanente ni modificar el origen.

## Diagnóstico del incidente original

El usuario informó que «Usar esta carpeta» dejaba el selector estancado y debía salir manualmente. No hay dispositivo, Android/API, versión de cliente ni reproducción directa del agente. **No se declara resuelto el incidente.**

Logcat debug, etiqueta StickerAccess: origen production/experiment, cliente, etapas fijas y flags numéricos. No se registran URI, IDs de documentos, nombres de archivos, conversaciones ni mensajes de excepciones.

Hitos: búsqueda/comprobación, lanzamiento del selector, resultado recibido/cancelación, URI y flags recibidos, URI validada, raíz leída, carpeta validada, enumeración, acceso temporal/persistido, fuente guardada, escaneo encolado/iniciado y error. SOURCE_SAVED y SCAN_QUEUED se emiten desde el repositorio después de las operaciones reales; SCAN_STARTED desde el worker. ROOT_READ/FOLDER_VALIDATED se emiten después de la consulta y validación correspondientes.

El laboratorio conserva su selector sin URI inicial, sus presupuestos y su escáner. Se añaden trazas comparables para lanzamiento/retorno/cancelación sin fusionarlo con producción; su único ajuste de acceso protege concesiones ancestro usadas por producción. Así se puede comparar el selector anterior y el guiado en el mismo equipo sin exportar paquetes.

Si hay SELECTOR_OPEN pero no RESULT_RECEIVED hasta volver con Atrás, el resultado no fue entregado todavía; esto no acredita por sí solo un defecto del sistema o de la aplicación. Si llega resultado válido, las etapas siguientes permiten localizar validación, consulta o enumeración fallida.

## Arquitectura y archivos

Room v4 y todos los esquemas/migraciones se conservan. No cambian tablas, DAO, proveedor de producción, exportación ni snapshots.

Nuevos Kotlin:
- feature/whatsapp/domain/SourceLinking.kt: políticas de ubicaciones y contrato de acceso/estados.
- feature/whatsapp/data/AndroidSourceLinkAccess.kt: resolución Android y navegación limitada a concesiones.
- feature/whatsapp/data/SourceDiagnostics.kt: trazas de valores cerrados, solo en aplicación depurable.
- feature/whatsapp/SourcePickers.kt: contratos de selección de árbol/documentos y extracción de resultados.

Modificados bajo app/src/main/java/com/dmc/stickersfaciles:
- MainActivity.kt: inyección del adaptador de acceso en IntegrationViewModel.
- feature/whatsapp/domain/SyncModels.kt: observación de estados de trabajos sin persistencia nueva.
- feature/whatsapp/data/SafDocuments.kt y RoomSyncRepository.kt: árbol concedido/directorio efectivo, comprobaciones y reemplazo conservador.
- feature/whatsapp/IntegrationViewModel.kt y WhatsAppScreen.kt: vinculación, reintentos, estados y selección puntual.
- feature/whatsapp/work/SourceWork.kt: observación de WorkInfo y diagnóstico de inicio.
- navigation/StickersFacilesApp.kt: compartir el LibraryViewModel existente con WhatsApp.

Además:
- main/AndroidManifest.xml: solo visibilidad específica del proveedor de documentos externo, sin cambiar permisos o proveedores.
- main/res/values/source_link_strings.xml nuevo y sync_strings.xml ajustado: textos en español y lectura temporal comprensible.
- debug/.../lab/LabScreen.kt, TreeSourceAccess.kt y debug/.../WhatsAppLabEntry.kt: diagnóstico y protección de concesiones compartidas por árbol normalizado.
- Pruebas nuevas SourceLinkingTest.kt y SourceAccessContractTest.kt; SyncPersistenceTest.kt ampliada.
- AGENTS.md, README.md, PROGRESS.md, ROADMAP.md y ARCHITECTURE.md actualizados para el alcance vigente.

El inventario final de Git es la referencia de cambios reales; cualquier ajuste adicional de revisión se registra en el cierre.

## Verificación automática

**Resultado final correcto**, posterior a los ajustes de diagnóstico del worker, acceso temporal y resultados múltiples mal formados. Herramienta Gradle MCP de Android Studio, secuencia completa:

`.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:assembleDebugAndroidTest :app:verifyReleasePocIsolation --console=plain`

**Build finished successfully; 97 passed, 0 skipped, 0 failed.** Se conservan las 84 JVM previas y se agregan 13 SourceLinkingTest. Debug y APK instrumentado compilados; release/Lint vital y aislamiento del laboratorio/proveedor definitivo comprobados. Los ocho casos Android nuevos (5 SourceAccessContractTest + 3 SyncPersistenceTest), junto con los anteriores, **compilados, no ejecutados**.

Las comprobaciones completas intermedias también fueron correctas. Se repitió la secuencia solo tras cambios de diagnóstico o pruebas y el manejo de elementos ClipData sin URI. La solicitud inicial de terminal no devolvió resultado ni sesión activa; se canceló su espera y se utilizó Gradle del IDE. No se atribuye a aquella solicitud una compilación comprobada.

Git confirmó sin diferencias los esquemas Room, LibraryDatabase, SyncTables, exportación, app/build.gradle.kts y catálogo de dependencias. Revisión final de espacios y estado del árbol documentada en PROGRESS.md. No se ejecutaron dispositivos ni se comprobó el selector real.

Cobertura preparada:
- JVM: clientes/rutas modernas y heredadas, IDs de volúmenes no primarios, límites de ancestros, reutilización, consentimiento, cancelación, resultado vacío/sin lectura, flags, acceso temporal, revocación, conservación de fuente por contrato, reintento real, independencia entre clientes y guía puntual sin fuente permanente.
- Android: URI inicial codificada, separación árbol/directorio efectivo, árboles inválidos, selección múltiple/ClipData y ausencia de escritura; conservación transaccional ante reemplazo fallido y al revincular la misma fuente.
- Se mantienen todas las pruebas previas; no se elimina ninguna ni se agregan frameworks.

## Compatibilidad y límites

| Android | Comportamiento esperado y límite |
| --- | --- |
| 10 / API 29 | SAF y URI inicial oficiales; sin depender del almacenamiento legacy. Acceso condicionado al proveedor y a la concesión. |
| 11–12 / API 30–32 | Se conservan restricciones de raíces/Download/data/obb. Android/media no se trata como una carpeta globalmente prohibida. |
| 13 / API 33 | SAF no requiere READ_MEDIA_IMAGES; notificaciones mantienen el flujo opcional de 3B. |
| 14+ | Se revalida permiso/lectura; no se usa autorización parcial de galería como concesión de carpeta. OEM, perfiles y volúmenes pueden variar. |

Las rutas son candidatas, no contratos de WhatsApp. Un selector puede ignorar EXTRA_INITIAL_URI, no exponer la carpeta o no devolver un resultado. No se añaden intentos para eludirlo. Las llamadas bloqueantes del proveedor pueden demorar cancelación; el trabajo periódico es diferible. Archivo nuevo no implica importación automática.

El acceso a una carpeta pública no reconstruye paquetes, favoritos o relaciones privadas. Cero pendientes puede significar duplicados/ignorados/errores, no cero archivos. La UI ofrece revisar otros estados.

## Procedimiento físico específico (pendiente del usuario)

No desinstalar ni borrar los datos actuales. Usar el dispositivo físico elegido por el usuario; no se inicia ni instala automáticamente.

1. Registrar fabricante/modelo, Android/API/capa OEM, versión de WhatsApp/Business y variante de Stickers Faciles.
2. Abrir WhatsApp en la app → Vincular WhatsApp. Comprobar explicación breve; Continuar. Registrar si el selector abre en la carpeta esperada.
3. Pulsar «Usar esta carpeta» y completar cualquier confirmación de Android. Si se estanca, capturar solo el selector durante 10–15 segundos, sin chats ni archivos personales.
4. En Logcat filtrar StickerAccess. Registrar el último hito antes del estancamiento y si RESULT_RECEIVED aparece solo al salir con Atrás. No hace falta un bugreport completo ni exportar contenido.
5. Comparar solamente selección y lectura en Laboratorio → Importación experimental, misma carpeta/cliente. No preparar/publicar el paquete experimental. Sus trazas llevan origin=experiment.
6. Si llega un resultado válido, comprobar fuente guardada, estado temporal/persistido, espera y ejecución reales del escaneo. Revisar los candidatos y seleccionar un sticker propio/consentido; comprobar resumen de importación y Biblioteca.
7. Cerrar/reabrir normalmente. Si el permiso persiste, Vincular debe reutilizarlo. Si es temporal/revocado, debe ofrecer autorización sin prometer sincronización permanente.
8. Cancelar el selector al intentar cambiar una fuente válida; la anterior y sus candidatos deben conservarse. Probar lectura fallida/revocada únicamente mediante controles legítimos del dispositivo.
9. Repetir por separado para Business si está instalado. Si falta, comprobar mensaje y alternativa de archivos.
10. Si el árbol sigue fallando, Importar stickers manualmente debe abrir documentos múltiples cerca de la candidata cuando sea posible; importar archivos elegidos no debe crear una fuente automática.

Resultado esperado para cerrar el incidente: retorno de selección, acceso real, lectura/listado, candidatos e importación puntual comprobados en el equipo del usuario. Si falla, documentar etapa y versión, conservando la alternativa viable. No extrapolar a todos los Android.

## Alternativas y propuestas pendientes

- Documentos individuales/múltiples oficiales con guía: implementados. Otra carpeta autorizada y otra ubicación sugerida: disponibles.
- Si el selector no expone archivos/carpetas, Biblioteca conserva importación desde otro proveedor legítimo. La app no concede permisos por conocer una ruta.
- MediaStore: no implementado; requeriría decisión separada sobre indexación/.nomedia, permisos y modelo de fuente.
- Recepción de archivos compartidos: no implementada ni nuevos intent filters.
- Limpieza general: no realizada. Se conservan laboratorio, source sets, clases, recursos y pruebas existentes.
- Exportación: intacta; su validación real y las pruebas generales/instrumentadas siguen aplazadas hasta Fase 6.

## Cierre de Fase 3

Recomendación: ejecutar solo el procedimiento puntual anterior, registrar evidencia de cada cliente y revisar este documento antes de dar por cerrado el fallo. La verificación automática demuestra compilación/reglas, no comportamiento del selector o aceptación de WhatsApp.

No se iniciaron emuladores, instalaciones, pruebas instrumentadas/generales ni exportaciones reales. Sin dependencias, permisos de almacenamiento, cambios Room, servidores, cuentas, acceso privado, commits/merges/push o Fase 4.

Se detiene el trabajo después de completar la verificación automática y documentación; pendiente de validación puntual del usuario.

Fuentes: se reutiliza la investigación fechada y enlazada de [PHASE_3E_AUDIT.md](PHASE_3E_AUDIT.md), en particular los contratos de DocumentsContract, SAF, StorageVolume y WorkManager. No se repite la auditoría ni se presenta documentación como prueba en dispositivo.
