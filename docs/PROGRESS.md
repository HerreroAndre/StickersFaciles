# Progreso del proyecto

Actualizado: 2026-12-05 (America/Buenos_Aires).

## Estado y autorización

**Fase actual: 1 — Fundamentos implementados para revisión.**
Fase 0 revisada y aprobada por el usuario. La autorización cubre exclusivamente Fase 1; no se inició Fase 2 ni se ejecutaron POC de WhatsApp. Queda pendiente la comprobación manual en dispositivo y la aprobación del usuario.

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

## Próximo paso propuesto

Realizar las comprobaciones manuales y revisar Fase 1. Tras aprobación expresa del usuario, se podrá iniciar Fase 2 (biblioteca y persistencia). No se avanzó a esa fase.
