# Stickers Faciles

Aplicación Android personal y de portafolio para organizar una biblioteca local de stickers. Kotlin, Jetpack Compose, Material 3, MVVM y un único módulo Android. Mínimo Android 10 (API 29); namespace y applicationId com.dmc.stickersfaciles.

**Estado: Fase 3B implementada.** El usuario informa pruebas puntuales satisfactorias de 3A, sin proporcionar datos de dispositivo/versiones ni desglose. Las pruebas generales manuales, visuales e instrumentadas de 3B siguen aplazadas hasta Fase 6. Fases 3C/3D sin autorización.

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

## Fuentes de WhatsApp y WhatsApp Business

Desde WhatsApp puedes vincular carpetas independientes mediante SAF, comprobar su acceso, escanear, revisar/importar/ignorar candidatos y desvincular conservando Biblioteca. Se mantienen instrucciones y alternativa manual cuando el selector no expone una carpeta.

Ajustes permite activar detección por cliente, intervalo de 15/30/60/180/360 minutos, revisión al abrir y avisos. Intervalo inicial: 30 minutos; automático y avisos desactivados hasta elegirlos. Android puede retrasar las revisiones por batería, Doze y restricciones; no es detección en tiempo real. La detección nunca importa sin selección.

Room v2 migra explícitamente desde v1 y conserva los datos previos. Escaneos por lotes recuperables, hashes y decisiones persistidos, notificación agrupada opcional y miniaturas sin reproducción automática. La periodicidad y los avisos aún requieren las pruebas reales aplazadas.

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

Fase 3B: build debug y APK instrumentado correctos, **55 pruebas JVM aprobadas**, sin ejecutar instrumentadas. Se conserva la suite de Fases 1/2/3A. La tarea `.\gradlew.bat :app:verifyReleasePocIsolation` construye y examina el APK release para comprobar ausencia del laboratorio; verificación superada. Fase 3A no añadió dependencias. Fase 3B incorpora WorkManager 2.10.5, sin actualizar otras versiones directas.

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
- [Fase 3B: migración, detección y pruebas acumuladas](docs/PHASE_3B_VALIDATION.md)
- [Instrucciones para agentes](AGENTS.md)

Fase 3B desarrollada en feature/phase-3, conservando las fases previas y el laboratorio solo debug. Sin commits, push, publicación ni vinculación de cuentas. La licencia del código propio sigue pendiente antes de distribuirlo. El informe satisfactorio de 3A no se extrapola a las nuevas revisiones periódicas o avisos. No se avanza a 3C/3D sin autorización.
