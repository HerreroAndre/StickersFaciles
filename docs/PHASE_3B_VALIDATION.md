# Fase 3B — Importación y detección de fuentes autorizadas

Inicio y registro del informe: 2026-12-06. Cierre documental: 2026-12-07 (America/Buenos_Aires). Rama comprobada: feature/phase-3, inicialmente limpia.

## Autorización y evidencia recibida

El usuario informa que las pruebas puntuales de Fase 3A fueron satisfactorias y autoriza exclusivamente Fase 3B. Es un informe del usuario, no observación del agente. No proporcionó modelos, Android/API, versiones de clientes, fecha de ejecución, tiempos ni resultados desglosados por cliente. Esos datos permanecen desconocidos en PHASE_3A_VALIDATION.md. El evento de build/run exitoso del IDE no permite completarlos.

Las pruebas generales manuales, visuales e instrumentadas siguen aplazadas hasta Fase 6. No se ejecutaron emuladores, instalaciones, POC adicionales ni interacciones reales con fuentes durante esta implementación.

## Funcionalidades implementadas

- Vinculación/cambio/desvinculación independientes mediante SAF para Consumer y Business.
- Lectura persistible cuando se concede; acceso temporal explícito y recuperación de revocación volviendo a seleccionar carpeta.
- Comprobación de acceso al abrir la aplicación y antes de escanear. Auto solo se habilita con concesión persistida; se puede desactivar aunque el proveedor sea inaccesible.
- Escaneo manual, al abrir según configuración y periódico con WorkManager. Nunca se importa automáticamente.
- Candidatos persistidos, comparación por contenido, miniaturas estáticas, filtros por fuente, selección individual/múltiple/todos, importación e ignorado.
- Opciones en Ajustes: automático por fuente, 15/30/60/180/360 minutos, avisos y revisión al abrir. Valor inicial 30 minutos; automático y avisos inicialmente desactivados.
- Aviso local agrupado sin nombres de carpeta, URI ni imágenes en pantalla de bloqueo; abre candidatos. Negar permiso no bloquea importación.
- Biblioteca y preferencias previas conservadas. Exportación definitiva pendiente de 3C y laboratorio solo debug.

## Room v2 y migración

MIGRATION_1_2 agrega únicamente tablas e índices; no cambia ni elimina las seis tablas de biblioteca existentes.

| Tabla | Responsabilidad y campos |
| --- | --- |
| AuthorizedSource | UUID; client único; URI de árbol normalizada y nombre; acceso/persistencia/automático; vinculación, último intento, último recorrido completo y checkpoint de documento. |
| ImportCandidate | UUID determinista por fuente/documento; relación FK CASCADE a fuente; URI/nombre, MIME, bytes/fecha, hash, detección/verificación, tipo animado y estado. Índice único sourceId/documentId y auxiliares hash/estado. |
| DetectedContent | SHA-256 como PK, decisión PENDING/IMPORTED/IGNORED y marca notified. Conserva decisiones por contenido aunque cambie el nombre o se desvincule una fuente. |
| SyncOptions | Fila única lógica id=0: intervalo, avisos y revisión al abrir. Única fuente de verdad de estas opciones; no se duplican en DataStore. |

Estados de candidatos: PENDING, IMPORTED, DUPLICATE, IGNORED, UNSUPPORTED, INACCESSIBLE y RETRY. Un hash tiene un representante pendiente estable entre fuentes; al desvincularlo puede promoverse otro documento del mismo contenido. Ignorar afecta el contenido equivalente; un hash nuevo puede volver a proponerse.

Se mantiene la ubicación library.db en noBackupFilesDir. Se exportó 2.json y se conserva 1.json. No hay fallback destructivo. SyncMigrationTest prepara un archivo v1 con medios, favorito, paquete, etiqueta y relaciones, ejecuta la migración y valida esquema/datos. **Compilado, no ejecutado.**

## Escaneo, lotes y consistencia

1. Cursor de DocumentsContract sobre archivos directos del árbol, sin recorrer subcarpetas. Solo URI concedidas; no se construyen rutas de disco hacia otras apps.
2. Ventanas de hasta 25 documentos ordenados por ID y un presupuesto entre documentos de 30 segundos. No hay máximo total de archivos ni tope artificial de bytes por archivo.
3. Como SAF no garantiza paginación ni orden, cada ventana puede volver a enumerar metadatos para elegir los siguientes IDs con memoria acotada. No se vuelven a copiar todos sus bytes.
4. Nuevos, modificados, metadatos desconocidos, fallos o hashes ausentes se leen/validan. Los no modificados con hash reciente reutilizan la verificación hasta 24 horas. La revisión manual fuerza revalidación de los documentos recorridos.
5. Los metadatos solo orientan la planificación: el SHA-256 real determina duplicados. La importación siempre vuelve a copiar, validar y calcular el hash.
6. Temporales privados en caché, copia/hash con buffer de 64 KiB y validación de Fase 2. Se comparan tamaño/fecha antes y después. Cambios, errores y contenido incompleto quedan para reintento o como no compatible.
7. Cada documento confirmado tiene identidad única persistida. Después se guarda el checkpoint. Una caída entre ambos puede repetir ese documento, con upsert idempotente y sin candidatos/notificaciones adicionales.
8. El checkpoint se conserva al cancelar o fallar. Solo al recorrer la última ventana se actualiza lastComplete y se limpia el checkpoint. Un parcial no sustituye el último recorrido completo.
9. Un mutex común coordina escaneos, cambios de fuente, importaciones seleccionadas y entrega de avisos. WorkManager aporta además una cadena única por fuente.
10. No se retiran candidatos por ausencia en un listado parcial. Si un documento desaparece después, su lectura/importación falla de forma recuperable.
11. Los temporales activos se eliminan en finally; los interrumpidos se limpian al inicializar bajo el mismo mutex, exclusivamente en su directorio de caché.

Los archivos añadidos con un ID anterior al checkpoint durante una enumeración se detectan en el siguiente recorrido. Un proveedor que cambie bytes sin actualizar metadatos puede demorar detección hasta la revalidación o revisión manual. Un recorrido reanudado continúa desde su checkpoint; para revalidar de nuevo todo, completarlo y solicitar otro recorrido manual.

## Importación, duplicados y miniaturas

Se reutiliza LibraryRepository/RoomLibraryRepository de Fase 2. importDetailed devuelve el hash realmente copiado junto con el resultado; import conserva su contrato Boolean para la UI anterior. No existe un segundo importador.

Si el contenido cambió entre escaneo y selección, se registra el hash efectivo del resultado, sin marcar como importado por suposición el anterior. Las transacciones ya confirmadas permanecen al cancelar. Si se interrumpe entre importar y actualizar el candidato, la reconciliación con MediaAsset lo reconoce como duplicado; no duplica bytes.

DetectedContent evita reconsiderar importados/ignorados del mismo contenido. La consulta de MediaAsset también reconoce importaciones manuales de Biblioteca. Un observador de esa tabla reconcilia candidatos y avisos cuando cambia la biblioteca.

Miniaturas de primer fotograma por ImageDecoder, objetivo máximo 192 px, cuatro decodificaciones simultáneas y LRU de 8 MiB. No se almacenan medios permanentes para candidatos ni se reproducen animaciones automáticamente. Son vistas orientativas de documentos mutables: al importar se vuelve a validar.

## WorkManager

Única dependencia nueva: androidx.work:work-runtime-ktx **2.10.5**, Apache-2.0, mediante libs.versions.toml. Línea estable compatible con la base existente; no se eligió por ser la última ni se cambiaron versiones directas previas.

- Periódico wa.periodic.UUID con ExistingPeriodicWorkPolicy.UPDATE: no duplica programación al ajustar intervalo.
- El periódico solicita una cadena wa.scan.UUID con KEEP, compartida con la revisión manual y al abrir. Solicitudes simultáneas se agrupan.
- Cada Worker procesa un lote. MORE agrega continuación mediante APPEND_OR_REPLACE; las dependencias impiden ejecución simultánea de sus lotes.
- Backoff exponencial desde 30 segundos; hasta cinco reintentos ante error transitorio, y luego revisión futura/manual. Revocación detiene trabajo automático.
- Deshabilitar o desvincular cancela periódico y cadena; Detener revisión actual cancela la cadena y conserva el checkpoint, manteniendo la configuración periódica.
- WorkerFactory por constructor mediante Configuration.Provider, sin Hilt. Se deshabilita únicamente el inicializador automático de WorkManager para usar esta configuración. Los nombres de clases Worker se conservan para el trabajo persistido.
- Inicialización restaura programación desde Room; WorkManager conserva trabajos frente al cierre normal y reinicio según Android. No se garantiza ejecución tras detención forzada hasta que el sistema permita reanudar.
- Revisión al abrir solo para fuentes automáticas autorizadas, con pausa de cinco minutos entre solicitudes salvo continuación pendiente.
- El trabajo periódico exige batería no baja; Android puede retrasarlo por Doze, restricciones o recursos. No hay servicios permanentes, red propia ni petición obligatoria de exclusión de batería.

Fuentes consultadas para la incorporación: [releases WorkManager](https://developer.android.com/jetpack/androidx/releases/work), [actualización de trabajo único](https://developer.android.com/develop/background-work/background-tasks/persistent/how-to/update-work), [migraciones Room](https://developer.android.com/training/data-storage/room/migrating-db-versions). La firma usada del helper se comprobó también en los sources locales de Room 2.8.5; la documentación actual puede describir otras líneas mayores.

## Avisos y permisos

- Canal detected_stickers, importancia baja; un ID agrupado con cantidad total pendiente.
- POST_NOTIFICATIONS en API 33+, solicitado solo tras activar avisos y confirmar la explicación. Se ofrece acceso a ajustes del sistema tras rechazo/bloqueo; no hay bucles ni solicitud al arrancar.
- Se comprueban permiso global y canal antes de publicar. Al regresar de ajustes se actualiza el estado y se revisan avisos pendientes.
- notified se reclama transaccionalmente por hash antes de publicar. No se vuelve a avisar de ese contenido por otro nombre/fuente. Si notify lanza error se revierte la marca.
- Si el proceso muere entre reclamar y publicar, puede omitirse ese aviso; el candidato sigue disponible. Se prioriza evitar repeticiones, sin prometer entrega exactamente una vez.
- Ignorar/importar/desvincular reconcilia o retira el aviso. Las importaciones manuales también activan esa reconciliación.
- PendingIntent explícito e inmutable; únicamente una acción fija abre candidatos. No transporta URI de origen ni ejecuta importaciones.
- Se consume la acción recibida para no volver a abrir candidatos por rotación. Pantalla de bloqueo pública con texto genérico.

Fuente: [permiso de notificaciones en Compose](https://developer.android.com/develop/ui/compose/notifications/notification-permission). No se comprobaron entrega, puntualidad, bloqueo ni navegación desde una notificación real en dispositivo.

Las concesiones de lectura se liberan solo cuando no las usa otra fuente ni el laboratorio debug. El laboratorio también respeta fuentes de producción antes de liberar una URI. No se redefine su proveedor ni se incorpora a release.

## Verificaciones automatizadas y límites de evidencia

- Build por MCP Gradle del IDE correcto para assembleDebug, testDebugUnitTest, assembleDebugAndroidTest y verifyReleasePocIsolation.
- **55 passed, 0 skipped, 0 failed** en pruebas unitarias: 38 previas + SyncPolicyTest (12) + IntegrationViewModelTest (5).
- Cobertura JVM: intervalos, condiciones de programación, nombres estables, pausa al abrir, revalidación/TTL, nuevos/cambiados/desconocidos, decisiones y duplicados, ventana ordenada recuperable con 1005 documentos, avisos ya reclamados, estado de VM, rechazo sin bloquear importación, errores/cancelación y opciones persistidas por contrato.
- Doce casos nuevos instrumentados preparados: SyncMigrationTest (1), SyncPersistenceTest (10) y SyncWorkTest (1), además de los existentes. **Compilados, no ejecutados.**
- Suite de persistencia preparada para checkpoint/cancelación, baseline, no releer bytes recientes, duplicados entre fuentes, ignorados, promoción estable, revocación/reintentos, desactivar sin acceso, importador real, desvincular conservando biblioteca y normalización.
- Suite Work preparada para inspeccionar trabajo único real, UPDATE y cancelación usando nombres de prueba aleatorios; no espera intervalos reales.
- Aislamiento release comprobado con el verificador existente, sin relajar sus comprobaciones. El laboratorio, proveedor, autoridad, permiso y recursos experimentales permanecen fuera del APK release.
- Esquema v2 exportado; esquema v1 conservado. Sin actualización destructiva.
- Resultado de terminal intermedio: BUILD SUCCESSFUL in 38s; 124 tareas, 24 ejecutadas y 100 actualizadas. La comprobación final posterior incorpora los últimos ajustes y queda registrada en PROGRESS.md.
- No se ejecutaron pruebas generales, instrumentadas, visuales, emuladores, instalaciones ni validación de periodicidad/notificaciones reales. La validación informada de 3A no se extrapola a 3B.

## Comprobaciones acumuladas para Fase 6

1. Actualizar una instalación con Room v1 y contenido real: biblioteca, favoritos, etiquetas, paquetes y preferencias conservados; ejecutar SyncMigrationTest.
2. Vincular ambos clientes; reiniciar app/dispositivo, comprobar nombre, lectura persistida o temporal y recuperación de revocación.
3. Usar la misma URI en ambos clientes y en laboratorio; desvincular sucesivamente y comprobar liberación sin interrumpir al propietario restante.
4. Probar carpeta no ofrecida por el selector y alternativa de importación manual. Ningún permiso general ni acceso directo a DB privadas.
5. Escanear carpetas de más de 25 y más de 1000 archivos; interrumpir entre lotes y durante copia, reabrir y continuar sin perder baseline ni duplicar candidatos.
6. Nuevos archivos, mismos bytes con nombres diferentes, duplicados entre fuentes, cambios con/sin metadatos, archivos incompletos, inaccesibles y falta de espacio.
7. Confirmar miniaturas estáticas, selección/todos/deselección/filtros, importar/ignorar, resumen real y conservación de originales.
8. Cambiar cada intervalo; comprobar un periódico y una cadena activa por fuente, cancelación, continuación y persistencia tras cierre normal.
9. Desactivar automático con permisos revocados; detener una revisión; desvincular conservando biblioteca. Ninguna importación sin selección explícita.
10. API 29–32 y 33+: autorización contextual, rechazo, bloqueo del canal, ajuste posterior, agrupación y ausencia de repetición por el mismo hash.
11. Abrir candidatos desde aviso en frío y con app activa; rotar, volver y comprobar que el evento consumido no vuelve a navegar.
12. Bloqueo de pantalla sin nombres, URI ni imágenes. Importaciones manuales/ignorados deben actualizar o retirar el resumen.
13. Doze, batería baja, restricciones OEM, cierre normal y detención forzada: registrar retrasos reales, sin garantía de tiempo real.
14. Ejecutar suites instrumentadas, accesibilidad, orientación, fuente grande y rendimiento, junto con pendientes de Fases 1/2.

| Área | Evidencia automática | Evidencia Android real de 3B |
| --- | --- | --- |
| Migración/persistencia | SQL/esquema y suite compilados | Pendiente |
| Lotes/decisiones/duplicados | Reglas JVM; suite Room preparada | Pendiente |
| Programación/cancelación | Compilación y reglas; suite Work preparada | Pendiente |
| Avisos/permiso/navegación | Reglas y compilación | Pendiente |
| Periodicidad/Doze/OEM | Sin prueba temporal | Pendiente |
| Conservación previa | 38 pruebas previas aprobadas | Pendientes generales de Fase 6 |

## Limitaciones y siguiente fase

- Escaneo directo, sin subcarpetas ni reconstrucción de favoritos, paquetes ajenos o conversaciones.
- Reenumeración de metadatos por ventana en proveedores sin paginación; medir en árboles muy grandes antes de optimizar.
- Metadatos y documentos remotos no son un snapshot atómico. Cancelación depende del retorno de llamadas bloqueantes de proveedor/decoder.
- Un archivo individual puede tardar más que el presupuesto entre documentos. WorkManager puede detenerlo y el siguiente intento releerlo; no hay límite artificial de formato/tamaño ni hash parcial serializado.
- Los candidatos ausentes de la carpeta no se borran por deducción; la siguiente lectura fallida los deja para reintento. No hay purga ni papelera.
- El listado mantiene metadatos completos en memoria; miniaturas acotadas. Medir colecciones grandes antes de introducir paginación de UI.
- Decisiones y marcas de aviso se conservan por hash para evitar repeticiones; política de conservación futura pendiente de Fase 7.
- No se migran automáticamente las carpetas experimentales a producción; deben confirmarse mediante el selector.
- La revisión automática rechazó editar AGENTS.md por considerar que modificaba restricciones del proyecto. Se dejó intacto; el alcance autorizado se documenta aquí, en PROGRESS y en el mensaje explícito del usuario.

Para Fase 3C: obtener autorización expresa, mantener snapshots/exportación independientes de estas fuentes y de los límites locales; aprovechar la evidencia informada de 3A sin inventar sus detalles y evaluar actualización/caché por cliente. No se implementó exportación definitiva ni administración general de 3D.
