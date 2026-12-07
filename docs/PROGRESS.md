# Progreso del proyecto

Actualizado: 2026-12-06 (America/Buenos_Aires).

## Estado y autorización vigente

**Fase actual: 2 — Administrador local implementado; revisión del usuario y validación general de dispositivo pendientes.**
El usuario revisó documentalmente Fase 1 y autorizó exclusivamente Fase 2. Por su decisión expresa, las pruebas generales manuales, visuales e instrumentadas de Fase 1 y siguientes quedan aplazadas hasta Fase 6. No se presentan como ejecutadas. Fase 3 y las POC siguen sin autorización.

Rama verificada antes de modificar archivos: feature/phase-2; árbol inicialmente limpio. No se realizaron commits ni push.

Implementados Room v1, almacenamiento privado con SHA-256 y recuperación conservadora de huérfanos, importación SAF cancelable, biblioteca, detalle, favoritos, etiquetas y paquetes. Resultado final: build correcto y **30 pruebas JVM aprobadas, 0 omitidas y 0 fallidas**. APK instrumentado compilado, sin ejecutarlo. Plan acumulado en [PHASE_2_VALIDATION.md](PHASE_2_VALIDATION.md).

## Informe de cierre de Fase 2

### Funcionalidades y criterios

| Criterio | Implementación y evidencia |
| --- | --- |
| Importación real individual/múltiple | OpenMultipleDocuments desde Biblioteca, copia privada, MIME/decodificación real, nombres y metadatos; recorrido con proveedores pendiente de Fase 6. |
| Deduplicación y consistencia | SHA-256 streaming; unicidad Room, publicación antes de transacción, temporales y cuarentena conservadora; JVM prueba hashes, rutas y publicación/reconciliación. Suite Android preparada para importación real con ContentResolver/Room. |
| Biblioteca y reproducción | LazyVerticalGrid, primer fotograma, vista de detalle con reproducir/detener y ciclo de vida; compatibilidad real, memoria y calidad pendientes de dispositivo. |
| Búsqueda y filtros | Nombre/etiqueta/paquete, tipo y favoritos combinables; lógica JVM ejecutada. Sonoros sin datos ficticios. |
| Favoritos y selección | Individual/múltiple por pulsación prolongada y estado Room; relaciones y favoritos en suite Android compilada, no ejecutada. |
| Etiquetas | Crear, renombrar, asignar/quitar y eliminar sin borrar stickers; normalización determinista probada en JVM. Unicidad SQL y cascadas en suite Android pendiente. |
| Paquetes | Crear, renombrar, cantidad, miniaturas, detalle, selector múltiple de contenido, quitar, ordenar y eliminar con confirmación. Relación muchos a muchos sin límites externos; suite Room preparada para conservación de stickers y bytes. |
| Persistencia | Seis tablas Room con índices, FK y transacciones, esquema v1 exportado; SQL/KSP verificados en build. Reapertura real de Room en suite instrumentada pendiente. |
| Errores y cancelación | Resumen por posiciones del lote, errores independientes, resultados completados preservados; pruebas JVM de fallo de lectura/escritura y cancelación a mitad de streaming y de lote. |
| Conservación de Fase 1 | Preferencias y tema sin cambios funcionales; sus 14 pruebas JVM originales continúan aprobadas. Suite Compose ajustada al nuevo acceso de importación y compilada. |
| Cadena y alcance | API 29, namespace, módulo, Kotlin/AGP/BOM conservados. Sin proveedores WhatsApp, editores, audio funcional, ZIP, purga ni permisos generales. |

Los criterios de comportamiento Android están implementados y compilados, pero no se declaran validados en dispositivo. Se respeta la postergación expresa a Fase 6.

### Modelo definitivo y decisiones

- MediaAsset: UUID físico, hash/ruta únicos, MIME, bytes, dimensiones, animación y duración codificada opcional.
- StickerEntity: UUID lógico, nombre/tipo, referencia visual, favorito y fechas; referencia audio nullable y desfase reservados sin implementar sonido.
- PackEntity y PackSticker: nombre/fechas, pertenencia múltiple y orden por relación; eliminar paquete solo borra relaciones.
- TagEntity y StickerTag: nombre visible, clave normalizada única y pertenencia múltiple; eliminar etiqueta conserva stickers.
- Un repositorio compartido de biblioteca evita duplicar coordinación transaccional entre funcionalidades. Constructor DI en Application/Activity, StateFlow y Lifecycle.
- Normalización de etiquetas: NFKC, trim, espacios consecutivos colapsados y lowercase Locale.ROOT; conserva acentos. Nombres visibles de hasta 120 caracteres.
- No se implementa borrado de stickers: se conserva el requisito de papelera de 30 días para Fase 7.
- Room v1 sin migraciones destructivas; esquema versionado preparado para migraciones explícitas futuras.

### Dependencias y almacenamiento

Room runtime/ktx/compiler/testing **2.8.5** y KSP **2.3.15**, ambos Apache-2.0, incorporados mediante libs.versions.toml para persistencia y generación. Licencias y fuentes en ARCHITECTURE.md. ImageDecoder/AnimatedImageDrawable son API de plataforma; no se añade Coil, Glide, Media3 ni motor nativo. No se cambiaron versiones directas existentes. dependencyInsight confirmó kotlin-stdlib **2.2.10** en debugRuntimeClasspath.

library.db y media viven en noBackupFilesDir. SHA-256/copia usan buffers de 64 KiB; se conserva el original íntegro, se publica antes de insertar referencias y se serializan importación/reconciliación. Se distinguen originals, thumbnails, derived, temporary y recovery. Miniaturas regenerables de 256 px y LRU de 16 MiB; animaciones de detalle con objetivo máximo de 1024 px. GIF/WebP guardan retardos codificados sin sustituirlos por valores inventados.

Huérfanos y temporales interrumpidos se apartan en recovery sin borrado; medios faltantes se notifican y la reimportación del mismo hash puede repararlos conservando identidad. El disco y Room no comparten una transacción atómica.

### Verificaciones reales

- Sincronización Gradle del IDE correcta.
- Primer build de incorporación resolvió Room/KSP y generó código; detectó recursos aún en incorporación. Se completaron antes del build siguiente.
- Compilaciones intermedias correctas: 15 s y 9 s en terminal, código 0; preceden a los ajustes finales.
- **Build final por MCP Gradle del IDE: :app:assembleDebug :app:testDebugUnitTest :app:assembleDebugAndroidTest --console=plain; Build finished successfully; 30 passed, 0 skipped, 0 failed.**
- Cobertura JVM nueva: LibraryLogicTest (8), AnimationTimingTest (4), LibraryViewModelTest (4). Sumadas a las 14 originales: 30.
- Una revisión final añadió la prueba de regresión que evita restablecer un conteo antiguo de archivos faltantes después de repararlos y recibir nuevas emisiones.
- LibraryPersistenceTest (6 casos) y FoundationsUiTest compilan en el APK instrumentado; **no ejecutados**.
- git diff --check correcto; advertencia local LF/CRLF en build.gradle.kts, sin errores de espacios.
- Revisión estática sin permisos generales, ContentProvider, migración destructiva ni lecturas completas de bytes en producción.
- No se ejecutaron emuladores, previews, pruebas manuales/visuales/instrumentadas, instalaciones, POC ni integración externa.

### Archivos creados

Bajo app/src/main/java/com/dmc/stickersfaciles/:

- core/library/LibraryModels.kt
- core/library/data/LibraryDatabase.kt
- core/library/data/RoomLibraryRepository.kt
- core/library/data/PrivateMediaStore.kt
- core/library/data/AnimationTiming.kt
- core/library/data/LocalImageLoader.kt
- feature/library/LibraryViewModel.kt
- feature/library/LibraryDialogs.kt
- feature/library/MediaPreview.kt

Pruebas y documentación:

- app/src/test/java/com/dmc/stickersfaciles/core/library/LibraryLogicTest.kt
- app/src/test/java/com/dmc/stickersfaciles/core/library/AnimationTimingTest.kt
- app/src/test/java/com/dmc/stickersfaciles/feature/library/LibraryViewModelTest.kt
- app/src/androidTest/java/com/dmc/stickersfaciles/LibraryPersistenceTest.kt
- app/schemas/com.dmc.stickersfaciles.core.library.data.LibraryDatabase/1.json
- docs/PHASE_2_VALIDATION.md

### Archivos modificados

- AGENTS.md, README.md, docs/ARCHITECTURE.md, docs/ROADMAP.md y docs/PROGRESS.md.
- build.gradle.kts, app/build.gradle.kts y gradle/libs.versions.toml.
- MainActivity.kt, StickersFacilesApplication.kt y navigation/StickersFacilesApp.kt.
- core/ui/ScreenPreviews.kt, feature/library/LibraryScreen.kt y feature/packs/PacksScreen.kt.
- app/src/main/res/values/strings.xml.
- app/src/androidTest/java/com/dmc/stickersfaciles/FoundationsUiTest.kt.

### Limitaciones y riesgos pendientes

- Los selectores/proveedores SAF, codecs, orientación, accesibilidad y reproducción deben validarse en API 29 y versiones recientes en Fase 6. Compilar SQL y suites no prueba su comportamiento Android.
- ImageDecoder y el recorrido estructural validan contenido básico; no se inspecciona perceptualmente cada fotograma. Retardos muy pequeños pueden ser ajustados por el reproductor.
- El snapshot carga todos los metadatos, aunque los bitmaps se cargan de forma diferida. Medir bibliotecas grandes antes de añadir paginación; la LRU no representa toda la memoria nativa del decoder.
- El progreso informa archivos completados; una llamada bloqueada del proveedor puede demorar la cancelación. El proceso no garantiza retomar automáticamente un lote tras muerte de la app: se conserva lo confirmado y se reconcilia el resto.
- recovery no se purga ni dispone todavía de una pantalla propia de revisión; evitar crecimiento indefinido al concretar la política segura de Fase 7.
- Los errores del lote señalan posiciones y orientación general sobre formato/acceso/espacio, sin diagnóstico exhaustivo por proveedor.
- No se garantiza atomicidad disco/DB frente a fallos físicos. Los registros faltantes se conservan para recuperación.
- Persisten advertencias heredadas de DataStore/Unsafe con JBR 25; sin fallos. Sin validación release ni ensayos de respaldo del sistema.
- Licencia del código propio pendiente antes de distribuir.

### Fase 6 y siguiente fase

Recorridos de Fase 1 y Fase 2 acumulados en PHASE_2_VALIDATION.md: temas y navegación, SAF/formato real y lotes, duplicados, errores/cancelación/espacio/interrupción, estados persistidos, reproducción, etiquetas, paquetes, rotación, fuente grande, TalkBack y memoria. Ejecutar entonces LibraryPersistenceTest y FoundationsUiTest con evidencia de dispositivo/Android/fecha.

Para Fase 3 se recomienda revisar el adaptador externo, mantener paquetes locales independientes de perfiles de exportación y aprobar expresamente POC-01/POC-03 antes de implementarlas. No se inicia Fase 3. Se espera autorización expresa del usuario.

## Registro histórico de Fase 1

El registro siguiente describe el cierre anterior; las decisiones de autorización y validación vigentes son las indicadas arriba.

## Git y punto de partida

- La carpeta dispone ahora de Git, a diferencia del registro histórico de Fase 0.
- Primera consulta: main, árbol limpio. Se informó la discrepancia antes de editar.
- La comprobación siguiente mostró feature/phase-1 ya existente y seleccionada; el intento de crearla no modificó la rama porque ya existía.
- Confirmado trabajo en feature/phase-1 con seguimiento origin/feature/phase-1, inicialmente limpio.
- Sin commits, push, publicación, vinculación de cuentas ni cambios de configuración global.

## Tareas completadas

| Área | Resultado real |
| --- | --- |
| Base técnica | Conservados applicationId/namespace, mínimo API 29, compile/target 37, AGP 9.5.3, Gradle 9.6.0, Kotlin 2.2.10, BOM 2026.02.01 y módulo único :app. |
| Arquitectura | Contrato de preferencias y modelos puros en core/settings; adaptador DataStore, ViewModel y pantalla de ajustes; composición por constructor en Application/Activity. Sin Hilt ni capas de relleno. |
| Navegación | Cuatro destinos inferiores, Biblioteca inicial, Ajustes desde su barra superior, Atrás delegado a Navigation, singleTop y guardado/restauración de destinos principales. |
| Biblioteca | Filtros visuales guardables, estado vacío, acciones de navegación a Crear e importación; búsqueda y favoritos deshabilitados. Sin medios ficticios. |
| Paquetes | Estado vacío y explicación de relaciones; creación futura deshabilitada. |
| Crear | Tres opciones con iconos y descripciones, identificadas como editores pendientes. |
| WhatsApp | Secciones para Consumer y Business, sin carpetas vinculadas; opciones futuras manual/automática y explicación de exportados. Sin consultas, permisos ni integración real. |
| Ajustes | Tema claro/oscuro/automático y colores dinámicos persistidos con DataStore; interruptor deshabilitado en API <31; información real de versión. |
| Estado y errores | Carga inicial diferenciada, reintento de lectura, errores de escritura sin anunciar éxito, controles desactivados durante guardado y propagación de preferencias mediante StateFlow. |
| Diseño | Material 3, paleta alternativa existente, recursos en español, espaciados compartidos, insets de Scaffold y estilos de barras según el tema efectivo. |
| Accesibilidad | Controles etiquetados, roles de radio/switch, iconos decorativos sin descripción duplicada, grupos seleccionables y avisos de guardado/error con región viva. |
| Privacidad | allowBackup=false, exclusiones XML para nube y transferencia, preferencias en noBackupFilesDir. Ningún permiso ni servicio remoto agregado. |
| Previews | Las cinco pantallas y el contenedor de navegación disponen de previews claras/oscuras, con color dinámico desactivado para reproducibilidad. |
| Documentación | README, arquitectura, roadmap, progreso e instrucciones de agentes actualizados. REQUIREMENTS y TECHNICAL_RESEARCH conservan el alcance y evidencia históricos. |

## Dependencias incorporadas

Todas mediante gradle/libs.versions.toml, gratuitas y con licencia Apache-2.0:

- Navigation Compose 2.9.5: destinos, back stack y restauración.
- Preferences DataStore 1.1.7: ajustes transaccionales locales.
- Lifecycle ViewModel Compose y Runtime Compose 2.9.4: ViewModel y colección con ciclo de vida.
- Coroutines Android y Test 1.9.0: Flow, operaciones suspendidas y pruebas deterministas.

Se eligieron versiones estables compatibles con Kotlin 2.2.10; Lifecycle/Coroutines siguen las líneas ya resueltas en la base. No se pretende que sean las últimas publicadas. No se agregaron Room, Hilt, motores multimedia, ML ni WorkManager. Las fuentes y decisiones de esta fase están en ARCHITECTURE.md.

## Pruebas y validación ejecutadas

1. Se utilizó el JBR de Android Studio con JAVA_HOME temporal para ejecutar:
   `.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:compileDebugAndroidTestKotlin --console=plain`.
2. El primer intento compiló la aplicación y detectó un import incorrecto en la suite instrumentada. Se corrigió y se ajustó la semántica del interruptor no compatible.
3. El segundo intento terminó **BUILD SUCCESSFUL in 4s; 49 tareas: 10 ejecutadas, 39 actualizadas; exit code 0**. Incluye compilación de la suite instrumentada, no ejecución.
4. Revisión visual por LayoutLib: Biblioteca clara y Ajustes oscuros renderizados correctamente. Se acortaron las etiquetas deshabilitadas de búsqueda/favoritos y se añadió la preview del contenedor principal.
5. Las invocaciones de terminal para comprobar esos cambios finales quedaron sin respuesta y sin sesión de shell activa; se cancelaron sus esperas. Se usó la integración Gradle del IDE como alternativa.
6. **Sincronización final correcta y build final correcto** para assembleDebug, testDebugUnitTest y compileDebugAndroidTestKotlin. Resultado informado por el IDE: **14 passed, 0 skipped, 0 failed**.
7. Preview final del contenedor completo de navegación (AppPreview) renderizada correctamente: barra superior, filtros, acciones y cuatro pestañas visibles. git diff --check no detectó errores de espacios; Git avisó de conversión LF/CRLF por configuración local.
8. No se iniciaron emuladores ni se ejecutaron pruebas instrumentadas, instalaciones, POC o integraciones externas.

### Cobertura disponible

- AppThemeTest: automático con ambos temas del sistema y las dos selecciones explícitas.
- DataStorePreferencesRepositoryTest: valores iniciales, cambios independientes, persistencia al cerrar/reabrir una nueva instancia y tema desconocido.
- SettingsViewModelTest: carga, actualización, fallo de lectura/reintento, fallo de escritura/reintento, cambios simultáneos durante guardado y emisiones del repositorio.
- ExampleUnitTest: prueba aritmética heredada de la plantilla.
- FoundationsUiTest (compilada, no ejecutada): pestañas y Atrás sin duplicados, acciones de Biblioteca, restauración de destino/filtro, selección de tema, interruptor no compatible y estados carga/error.
- ExampleInstrumentedTest: prueba heredada, no ejecutada.

## Inventario de archivos

### Creados

Bajo app/src/main/java/com/dmc/stickersfaciles/:

- StickersFacilesApplication.kt
- core/settings/AppPreferences.kt
- core/settings/PreferencesRepository.kt
- core/ui/AppIcons.kt
- core/ui/ScreenContent.kt
- core/ui/ScreenPreviews.kt
- navigation/StickersFacilesApp.kt
- feature/library/LibraryScreen.kt
- feature/packs/PacksScreen.kt
- feature/editor/CreateScreen.kt
- feature/whatsapp/WhatsAppScreen.kt
- feature/settings/SettingsScreen.kt
- feature/settings/SettingsViewModel.kt
- feature/settings/data/DataStorePreferencesRepository.kt

Pruebas:

- app/src/test/java/com/dmc/stickersfaciles/core/settings/AppThemeTest.kt
- app/src/test/java/com/dmc/stickersfaciles/feature/settings/DataStorePreferencesRepositoryTest.kt
- app/src/test/java/com/dmc/stickersfaciles/feature/settings/SettingsViewModelTest.kt
- app/src/androidTest/java/com/dmc/stickersfaciles/FoundationsUiTest.kt

### Modificados

- AGENTS.md y README.md.
- docs/ARCHITECTURE.md, docs/ROADMAP.md y docs/PROGRESS.md.
- gradle/libs.versions.toml y app/build.gradle.kts.
- app/src/main/AndroidManifest.xml.
- app/src/main/java/com/dmc/stickersfaciles/MainActivity.kt.
- app/src/main/java/com/dmc/stickersfaciles/ui/theme/Theme.kt (import sin uso).
- app/src/main/res/values/strings.xml.
- app/src/main/res/xml/backup_rules.xml y data_extraction_rules.xml.

## Verificación manual pendiente

Con un dispositivo conectado por decisión del usuario, sin iniciarlo automáticamente:

1. Abrir la app: Biblioteca inicial, cuatro destinos y ningún diálogo de permisos.
2. Cambiar un filtro, desplazarse y alternar pestañas; comprobar restauración de filtro/scroll. Pulsar una pestaña repetidamente y volver con Atrás: no debe recorrer duplicados; vuelve a Biblioteca.
3. Desde Biblioteca abrir Crear e importación. Confirmar que editores, selección de archivos y vinculación permanecen pendientes/deshabilitados.
4. Abrir Ajustes, cambiar claro/oscuro y comprobar aplicación inmediata y contraste de iconos de barras. Seleccionar automático y cambiar el tema del sistema.
5. En API 31+, alternar colores dinámicos; en API 29/30 comprobar paleta alternativa e interruptor deshabilitado.
6. Cerrar completamente, volver a abrir y rotar/redimensionar: tema y colores conservados. La prueba JVM ya comprueba el archivo persistido; falta el recorrido completo en Android.
7. Probar gestos y navegación de tres botones, orientación horizontal, fuente grande (al menos 150 %) y TalkBack; ningún control debe quedar tapado.
8. Revisar las reglas de privacidad y las exclusiones de transferencia en los dispositivos objetivo; no se ejecutaron ensayos de respaldo/restauración del sistema.

Suite disponible para ejecución manual:
`.\gradlew.bat :app:connectedDebugAndroidTest`.

## Limitaciones y pendientes

- El comportamiento interactivo de navegación, estado guardado y Material You aún requiere ejecución en dispositivo: compilación y previews no sustituyen esa evidencia.
- DataStore/protobuf emitió una advertencia de sun.misc.Unsafe en JBR 25; no produjo fallos. Revisar al actualizar dependencias o JDK en una fase posterior, sin cambios arbitrarios ahora.
- En el primer empaquetado debug se advirtió que dos bibliotecas nativas se incluían sin stripping; no bloqueó el APK. No se validó release ni se optimizó tamaño en esta fase.
- Errores de lectura persistentes, incluida corrupción, se muestran con reintento; no se borran preferencias silenciosamente.
- Biblioteca, búsqueda, favoritos, paquetes reales, medios, permisos, editores, sincronización, exportación, respaldo ZIP y papelera siguen pendientes según roadmap.
- No se ha reevaluado ni implementado la API sonora de WhatsApp: conserva el bloqueo documentado en Fase 0.
- Licencia del código propio pendiente antes de distribución pública.

## Próximo paso propuesto al cierre histórico de Fase 1

Realizar las comprobaciones manuales y revisar Fase 1. Tras aprobación expresa del usuario, se podrá iniciar Fase 2 (biblioteca y persistencia). No se avanzó a esa fase.
