# Stickers Faciles

Proyecto Android personal y de portafolio para crear y organizar una biblioteca local de stickers. La propuesta contempla imágenes, animaciones y composiciones con audio, con integración con WhatsApp y WhatsApp Business donde exista soporte técnico verificable.

**Estado: Fase 1 implementada, pendiente de revisión y comprobación manual en dispositivo.** La aplicación incluye navegación entre Biblioteca, Paquetes, Crear y WhatsApp, estados vacíos y ajustes de apariencia persistentes. El almacenamiento de stickers, los editores, los respaldos ZIP y las integraciones con WhatsApp todavía no están implementados.

## Enfoque

Kotlin, Jetpack Compose y Material 3, Android 10 o superior (API 29), un módulo Android y arquitectura propuesta MVVM + Clean Architecture por funcionalidades. Almacenamiento y procesamiento locales, sin publicidad, cuentas ni servidores propios.

La integración convencional se basará en paquetes. La exportación sonora está pendiente: el [repositorio oficial de WhatsApp](https://github.com/WhatsApp/stickers/issues/1163) indica que su API para terceros aún no está disponible (consulta: 2026-12-04). La reproducción sonora local se planifica independientemente.

## Compilación en Windows

Se necesita Android SDK compatible con compileSdk 37 y un JDK compatible con Gradle 9.6.0. El proyecto solicita Java 25 para el daemon; local.properties configura el SDK de cada equipo y no debe publicarse.

```powershell
# Si Java no está configurado, ajustar esta ruta al JDK local:
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest
```

La compilación debug y las pruebas unitarias de la Fase 1 finalizaron correctamente. Se prueban selección de temas, estado del ViewModel, errores y persistencia real de DataStore al cerrar y reabrir el archivo. También se compiló la suite instrumentada de navegación y UI, sin ejecutarla ni iniciar emuladores.

## Funcionalidades actuales

- Cuatro destinos inferiores, Biblioteca inicial y Ajustes accesibles desde su barra superior.
- Estado de filtros y scroll conservado al cambiar de sección; navegación con restauración y prevención de destinos duplicados.
- Temas claro, oscuro y automático; colores dinámicos desde Android 12, con paleta alternativa y selector persistente.
- Preferencias locales con DataStore, controles accesibles y tratamiento de errores de lectura/escritura.
- Estados vacíos coherentes y acciones futuras identificadas como pendientes o deshabilitadas.
- Interfaz en español, recursos Android, Material 3, edge-to-edge y previews claras/oscuras.
- Respaldo automático desactivado; exclusiones de nube y transferencia y preferencias en noBackupFilesDir.

Las pruebas manuales de Material You, Atrás, rotación, escala de fuente y reapertura están detalladas en [PROGRESS.md](docs/PROGRESS.md). Con un dispositivo conectado por decisión del usuario, la suite de UI puede ejecutarse con `.\gradlew.bat :app:connectedDebugAndroidTest`.

## Documentación

- [Requisitos](docs/REQUIREMENTS.md)
- [Arquitectura propuesta](docs/ARCHITECTURE.md)
- [Investigación y pruebas de concepto](docs/TECHNICAL_RESEARCH.md)
- [Fases y criterios de aceptación](docs/ROADMAP.md)
- [Avance, entorno y pendientes](docs/PROGRESS.md)
- [Instrucciones para agentes](AGENTS.md)

El proyecto dispone ahora de Git. La Fase 1 se desarrolló en feature/phase-1, con seguimiento de origin/feature/phase-1. No se realizaron commits, push ni publicaciones durante esta fase. El destino previsto es un portafolio público; la licencia del código propio queda pendiente de elección antes de distribuirlo y las dependencias conservarán sus avisos.
