# Stickers Faciles

Aplicación Android personal y de portafolio para organizar una biblioteca local de stickers. Kotlin, Jetpack Compose, Material 3, MVVM y un único módulo Android. Mínimo Android 10 (API 29); namespace y applicationId com.dmc.stickersfaciles.

**Estado: Fase 2 implementada; compilación y pruebas JVM correctas. Validación general en dispositivo aplazada hasta Fase 6 por decisión del usuario.** Fase 1 revisada documentalmente. Fase 3 y las POC no están autorizadas.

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
- Procesamiento local, recursos en español, sin cuentas, publicidad, servidores ni permisos generales de almacenamiento. Auto Backup desactivado.

Los editores, stickers sonoros funcionales, integración/exportación a WhatsApp, carpetas vinculadas, ZIP y papelera siguen pendientes. El filtro Sonoros está disponible sin contenido ficticio. La eliminación de stickers se reserva para la papelera de 30 días de Fase 7.

## Compilación y verificación

Android SDK con compileSdk 37; Gradle 9.6.0 y JDK 25 solicitado para el daemon. El proyecto conserva AGP 9.5.3, Kotlin/Compose plugin 2.2.10 y BOM 2026.02.01. local.properties es específico de cada equipo y no se publica.

```powershell
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:assembleDebugAndroidTest
```

Resultado final de Fase 2: build correcto; **30 passed, 0 skipped, 0 failed** en pruebas unitarias. El APK instrumentado se compiló, sin ejecutarlo. No se iniciaron emuladores ni se realizaron pruebas manuales/visuales, instalaciones o POC.

Room 2.8.5 y KSP 2.3.15 se agregaron mediante el catálogo de versiones, sin cambiar versiones directas existentes. ImageDecoder es una API de plataforma disponible antes de nuestro mínimo y evita un motor multimedia adicional. Fuentes y licencias en [ARCHITECTURE.md](docs/ARCHITECTURE.md).

La biblioteca y los medios residen en noBackupFilesDir. Los huérfanos se apartan en recovery sin purga; su revisión y la gestión de espacio siguen pendientes. La app informa medios faltantes y permite repararlos reimportando el mismo contenido. No existe una transacción atómica conjunta entre disco y Room.

## Documentación

- [Requisitos](docs/REQUIREMENTS.md)
- [Arquitectura y modelo definitivo de Fase 2](docs/ARCHITECTURE.md)
- [Investigación histórica y POC propuestas](docs/TECHNICAL_RESEARCH.md)
- [Hoja de ruta y autorizaciones](docs/ROADMAP.md)
- [Progreso, inventario e informe de cierre](docs/PROGRESS.md)
- [Evidencia y pruebas acumuladas para Fase 6](docs/PHASE_2_VALIDATION.md)
- [Instrucciones para agentes](AGENTS.md)

Trabajo realizado en feature/phase-2. Sin commits, push, publicación ni vinculación de cuentas. La licencia del código propio sigue pendiente antes de distribuirlo. La compatibilidad real con WhatsApp conserva las incertidumbres de la investigación; no se implementó ni verificó ninguna integración externa en esta fase.
