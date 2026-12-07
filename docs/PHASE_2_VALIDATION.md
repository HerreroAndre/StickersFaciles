# Validación de Fase 2

Fecha: 2026-12-06. Rama comprobada: feature/phase-2; árbol inicialmente limpio.

La Fase 1 fue revisada documentalmente y el usuario autorizó exclusivamente Fase 2. Las pruebas generales manuales, visuales e instrumentadas se aplazan por decisión expresa del usuario hasta Fase 6. No se ejecutan POC, emuladores ni integraciones.

## Evidencia final automática

- Sincronización Gradle correcta. Room 2.8.5 y KSP 2.3.15 resueltos sin cambiar versiones directas existentes; kotlin-stdlib 2.2.10 confirmado mediante dependencyInsight.
- Comando final por MCP Gradle del IDE: :app:assembleDebug :app:testDebugUnitTest :app:assembleDebugAndroidTest --console=plain.
- Resultado: **Build finished successfully. 30 passed, 0 skipped, 0 failed** en testDebugUnitTest.
- JUnit4: 14 pruebas originales más LibraryLogicTest (8), AnimationTimingTest (4) y LibraryViewModelTest (4).
- Cobertura nueva ejecutada: generación/normalización de nombres, filtros combinados, hashes y streaming, errores de lectura/escritura, cancelación durante copia/lote, rutas, publicación idempotente de huérfanos, reconciliación, tiempos GIF/WebP, errores/observación del ViewModel y regresión del conteo de medios reparados.
- Esquema Room v1 exportado en app/schemas.
- LibraryPersistenceTest (6 casos), FoundationsUiTest y prueba instrumentada de plantilla: **compiladas, no ejecutadas**.
- Suite Room preparada: importación con ContentResolver, deduplicación por contenido, reapertura, favoritos, etiquetas equivalentes y cascadas, varios paquetes, eliminación conservadora, orden, identidad lógica compartida, corrupción, huérfanos y reparación por reimportación.
- git diff --check correcto. Revisión de producción sin permisos generales, ContentProvider, migraciones destructivas ni carga completa de archivos en buffers.
- Compilaciones intermedias también correctas, antes del cierre; no sustituyen la evidencia final.
- No se realizaron pruebas manuales, visuales o instrumentadas ni se iniciaron emuladores. No se ejecutaron POC, instalaciones ni integración externa.

## Recorridos acumulados para Fase 6

1. Preservar temas, colores dinámicos, navegación, Atrás y preferencias tras cerrar/reabrir; API 29/30 y API 31+.
2. Importar PNG, JPEG orientado, WebP estático/animado y GIF animado desde varios proveedores SAF. Confirmar selección individual/múltiple, originales intactos y ausencia de permisos generales.
3. Repetir bytes con nombre/extensión diferentes: un medio físico y sticker importado omitido. Combinar archivos válidos, corruptos y no compatibles en el mismo lote.
4. Comprobar primer fotograma detenido en cuadrícula, reproducción solo al pulsar en detalle, detención, salida del detalle y paso de la app a segundo plano.
5. Buscar nombres, etiquetas y paquetes; combinar tipo, favoritos y filtros de pertenencia. Sonoros sin datos ficticios.
6. Seleccionar mediante pulsación prolongada; asignar/quitar favoritos, etiquetas y paquetes en lote. Verificar TalkBack y fuente grande.
7. Crear/renombrar/eliminar etiquetas equivalentes normalizadas; los stickers se conservan.
8. Crear/renombrar paquetes; agregar el mismo sticker a varios; ordenar; quitar y eliminar con confirmación; conservar biblioteca y archivos.
9. Cancelar durante copia y entre elementos; comprobar resultados parciales conservados, temporales y reconciliación tras terminar el proceso.
10. Simular proveedor inaccesible, poco espacio, originales privados faltantes y miniaturas no disponibles; confirmar mensajes y recuperación por reimportación.
11. Rotación, redimensionamiento, navegación de tres botones, teclado, contraste, orientación horizontal y rendimiento con biblioteca grande.
12. Ejecutar LibraryPersistenceTest y la suite Compose; registrar dispositivo, versión Android, resultado y fecha. Compilar sus APK no cuenta como ejecución.

Los recorridos generales pendientes de Fase 1 siguen vigentes, salvo la expectativa antigua de importación manual deshabilitada: en Fase 2 se abre el selector oficial desde Biblioteca. No se habilitan editores, carpetas de WhatsApp ni exportación.
