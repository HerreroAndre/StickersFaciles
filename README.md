# Stickers Faciles

Aplicación Android personal y de portafolio para organizar una biblioteca local de stickers. Kotlin, Jetpack Compose, Material 3, MVVM y un único módulo Android. Mínimo Android 10 (API 29); namespace y applicationId com.dmc.stickersfaciles.

**Estado: Fase 2 aprobada documentalmente y Fase 3A preparada exclusivamente en debug.** Las POC de WhatsApp aún no están validadas en dispositivo. La validación general permanece aplazada hasta Fase 6; las comprobaciones puntuales de POC-01/POC-03 las realizará el usuario en su equipo físico. Fases 3B/3C/3D sin autorización.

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

Los editores, stickers sonoros funcionales, integración definitiva con WhatsApp, exportación de paquetes reales, fuentes de producción, ZIP y papelera siguen pendientes. El filtro Sonoros está disponible sin contenido ficticio. La eliminación de stickers se reserva para la papelera de 30 días de Fase 7.

## Laboratorio de WhatsApp (solo debug)

Desde WhatsApp → Laboratorio de WhatsApp:

- POC-01: tres figuras propias generadas al pulsar Preparar, proveedor aislado de lectura, alta/consulta por cliente y segunda versión experimental.
- POC-03: carpetas SAF independientes por cliente, lectura persistida/revocación, escaneo manual, comparación por SHA-256 e importación seleccionada mediante Fase 2.
- No se exportan paquetes de biblioteca ni se implementa sincronización automática. El laboratorio y proveedor no se incluyen en release.
- Procedimientos y tabla de resultados pendientes en [PHASE_3A_VALIDATION.md](docs/PHASE_3A_VALIDATION.md).

## Compilación y verificación

Android SDK con compileSdk 37; Gradle 9.6.0 y JDK 25 solicitado para el daemon. El proyecto conserva AGP 9.5.3, Kotlin/Compose plugin 2.2.10 y BOM 2026.02.01. local.properties es específico de cada equipo y no se publica.

```powershell
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:assembleDebugAndroidTest
```

Resultado final de Fase 2: build correcto; **30 passed, 0 skipped, 0 failed** en pruebas unitarias. El APK instrumentado se compiló, sin ejecutarlo. No se iniciaron emuladores ni se realizaron pruebas manuales/visuales, instalaciones o POC.

Fase 3A: build debug y APK instrumentado correctos, **38 pruebas JVM aprobadas**, sin ejecutar instrumentadas. La tarea `.\gradlew.bat :app:verifyReleasePocIsolation` construye y examina el APK release para comprobar ausencia del laboratorio; verificación superada. No se añadieron dependencias en Fase 3A.

Room 2.8.5 y KSP 2.3.15 se agregaron mediante el catálogo de versiones, sin cambiar versiones directas existentes. ImageDecoder es una API de plataforma disponible antes de nuestro mínimo y evita un motor multimedia adicional. Fuentes y licencias en [ARCHITECTURE.md](docs/ARCHITECTURE.md).

La biblioteca y los medios residen en noBackupFilesDir. Los huérfanos se apartan en recovery sin purga; su revisión y la gestión de espacio siguen pendientes. La app informa medios faltantes y permite repararlos reimportando el mismo contenido. No existe una transacción atómica conjunta entre disco y Room.

## Documentación

- [Requisitos](docs/REQUIREMENTS.md)
- [Arquitectura y modelo definitivo de Fase 2](docs/ARCHITECTURE.md)
- [Investigación histórica y POC propuestas](docs/TECHNICAL_RESEARCH.md)
- [Hoja de ruta y autorizaciones](docs/ROADMAP.md)
- [Progreso, inventario e informe de cierre](docs/PROGRESS.md)
- [Evidencia y pruebas acumuladas para Fase 6](docs/PHASE_2_VALIDATION.md)
- [POC-01/POC-03 y validación puntual de Fase 3A](docs/PHASE_3A_VALIDATION.md)
- [Instrucciones para agentes](AGENTS.md)

Fase 3A desarrollada en feature/phase-3, con las fases previas conservadas. Sin commits, push, publicación ni vinculación de cuentas. La licencia del código propio sigue pendiente antes de distribuirlo. Existe una implementación experimental, pero no se verificó su comportamiento con clientes reales. No se avanza a 3B, 3C ni 3D sin autorización.
