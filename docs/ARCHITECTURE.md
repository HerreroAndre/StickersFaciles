# Arquitectura propuesta

Estado: fundamentos de Fase 1 implementados (2026-12-05). El modelo multimedia y de biblioteca que se describe más adelante sigue siendo una propuesta para fases futuras.

## Implementación de Fase 1

- MainActivity conecta un SettingsViewModel con el tema y la navegación. La colección de estado usa collectAsStateWithLifecycle; el ViewModel sobrevive a cambios de configuración.
- StickersFacilesApplication compone una única instancia de DataStore por proceso e inyecta el repositorio mediante constructor. No se incorpora un framework de DI.
- core/settings contiene AppPreferences, AppTheme y el contrato PreferencesRepository, libres de Android.
- feature/settings/data implementa el contrato con Preferences DataStore. El nombre del enum se persiste como clave estable; valores desconocidos vuelven a automático sin descartar la preferencia de color.
- feature/settings contiene el ViewModel, su estado observable y la pantalla. La UI espera la primera lectura; muestra errores recuperables y no presenta como guardado un cambio rechazado.
- core/ui agrupa únicamente elementos compartidos reales: espaciados, contenedor de contenido desplazable, estado vacío, iconos vectoriales propios y previews.
- navigation contiene el NavHost y el Scaffold principal. Las cuatro secciones usan launchSingleTop, popUpTo/saveState y restoreState; volver desde otro destino principal conduce a Biblioteca. Ajustes se abre sobre Biblioteca y oculta la barra inferior.
- Cada pantalla de feature/library, packs, editor y whatsapp tiene una responsabilidad visual real. No contiene repositorios ficticios ni ViewModels vacíos. Filtros locales y scroll usan estado guardable; no representan almacenamiento de stickers.
- El tema Material 3 existente se conserva en ui/theme. Activity ajusta los estilos de barras del sistema a la selección clara/oscura efectiva usando ComponentActivity.enableEdgeToEdge.
- Scaffold entrega insets al contentPadding de los contenedores desplazables y se consumen una sola vez. No hay campos de entrada activos que requieran teclado en esta fase.

### Dependencias incorporadas

| Dependencia | Versión | Motivo |
| --- | --- | --- |
| Navigation Compose | 2.9.5 | Navegación solicitada, back stack y restauración; sin agregar serialización para cinco rutas internas sin argumentos. |
| Preferences DataStore | 1.1.7 | Preferencias pequeñas, transaccionales y locales. |
| Lifecycle ViewModel Compose / Runtime Compose | 2.9.4 | ViewModel y observación ligada al ciclo de vida; alineados con Lifecycle ya resuelto en la base Compose. |
| Coroutines Android / Test | 1.9.0 | Flow, operaciones suspendidas y pruebas deterministas; misma línea ya resuelta en el proyecto. |

Se eligieron versiones estables compatibles con la base Kotlin 2.2.10 y se validaron compilándolas. No son necesariamente las últimas disponibles; no se cambiaron AGP, Gradle, Kotlin, BOM, mínimo SDK ni número de módulos. Las dependencias son Apache-2.0 según las fuentes de licencias ya registradas en TECHNICAL_RESEARCH.md.

Consulta 2026-12-05: [Navigation](https://developer.android.com/jetpack/androidx/releases/navigation), [DataStore](https://developer.android.com/jetpack/androidx/releases/datastore) y [back stacks](https://developer.android.com/guide/navigation/backstack/multi-back-stacks). Navigation 2 está en mantenimiento; se respeta la tecnología pedida y cualquier migración queda fuera de esta fase.

### Pruebas de los fundamentos

JUnit4 y Coroutines Test verifican las seis combinaciones de tema/sistema, carga de preferencias, cambios, errores y bloqueo temporal durante guardado. Pruebas con archivos temporales reales de DataStore comprueban valores iniciales, conservación de preferencias independientes, valores desconocidos y reapertura con una nueva instancia.

La suite Compose en androidTest queda disponible para navegación, Atrás, restauración de destino/filtro, ajustes y estados de carga/error. Se compila sin ejecutarla automáticamente. No se agregaron Hilt, mocks, Robolectric, frameworks de capturas ni servicios: el contrato permite fakes de prueba por constructor y DataStore se verifica directamente en JVM.



## Principios y flujo

Un módulo :app; organización por funcionalidad, MVVM con flujo unidireccional y límites de Clean Architecture. Compose envía acciones al ViewModel; el ViewModel expone estado inmutable mediante StateFlow y usa repositorios o casos de uso cuando exista lógica que los justifique. Los adaptadores implementan contratos del dominio. El dominio no conoce ContentResolver, Room, Compose ni clientes de WhatsApp.

No crear un caso de uso por cada operación trivial ni una capa de mapeo sin necesidad. Las funcionalidades colaboran mediante contratos compartidos; ninguna pantalla consulta directamente tablas o archivos externos.

## Estructura objetivo

Bajo com.dmc.stickersfaciles, crear cada área al implementar su responsabilidad:

| Área | Responsabilidad |
| --- | --- |
| core | Modelos compartidos, contratos de acceso a medios, errores, hashes, utilidades realmente reutilizadas; más adelante persistencia y codecs locales. |
| navigation | Rutas, destinos y coordinación entre funcionalidades; transportar IDs, nunca bitmaps ni audios completos. |
| di | Composición e inyección de adaptadores; Hilt solo al justificar el grafo. |
| feature/library | Biblioteca, selección, búsqueda, favoritos, etiquetas e importación a la biblioteca. |
| feature/editor | Sesiones de edición, operaciones, borradores y renderizadores estático/animado/sonoro. No conoce WhatsApp. |
| feature/packs | Paquetes locales, orden y relaciones de pertenencia. |
| feature/whatsapp | Capacidades por cliente, validación de exportación, snapshots, proveedor, intents y estado de paquetes propios. Escaneo autorizado como adaptador de fuente externa. |
| feature/settings | Preferencias, temas y gestión de accesos concedidos. |
| feature/trash | Borrado lógico, restauración y purga diferida. |
| feature/backup | Manifiesto de respaldo, ZIP, validación y combinación transaccional. |

Usar presentation, domain y data dentro de una funcionalidad únicamente cuando tenga contenido suficiente. No duplicar repositorios ni entidades de negocio por pantalla. Evitar dependencias circulares: los contratos compartidos estables pueden vivir en core; sus implementaciones se conectan en di.

## Modelo conceptual de datos (Fase 2)

- MediaAsset: identificador, SHA-256 único, ruta privada relativa, MIME detectado, tamaño y propiedades técnicas. Un archivo por contenido.
- Sticker: identidad lógica, nombre generado si corresponde, tipo, favorito, fechas y referencia visual. El tipo sonoro podrá tener referencia de audio y desfase, sin inventar un formato WhatsApp.
- Pack y PackSticker: relación muchos a muchos, orden y unicidad por par. Borrar Pack no hace cascada sobre Sticker/MediaAsset.
- Tag y StickerTag: etiquetas compartidas y relaciones únicas.
- Draft: receta versionada, medios originales, estado y checkpoint. Recuperable tras muerte del proceso.
- Trash: marca temporal de eliminación; preservar relaciones necesarias para restauración. Purga tras 30 días, diferida hasta una ejecución disponible.
- AuthorizedSource/ImportCandidate: URI de árbol concedida, documentos conocidos y candidatos pendientes; no almacenar rutas privadas de terceros.
- ExportSnapshot: identidad estable de paquete externo, versión, cliente, lista inmutable de derivados y último resultado observado. El estado externo puede ser desconocido.

El hash evita duplicados de bytes, no detecta equivalencia visual ni variantes recomprimidas. Un sticker sonoro es una composición de referencias: deduplicar cada medio y, por separado, su receta. Restaurar puede combinar metadatos sin descartar etiquetas o pertenencias; propuesta: unión de favoritos/etiquetas y preservación de conflictos de nombre con aviso, a concretar en Fase 7.

## Archivos y consistencia

Originales privados e inmutables, derivados regenerables, miniaturas y temporales separados. Persistir bytes en staging, calcular hash en streaming y publicar con operación atómica antes de confirmar referencias; reconciliar huérfanos tras interrupciones. Una transacción Room no vuelve atómicas las operaciones del sistema de archivos.

No cargar videos enteros ni todas sus imágenes en memoria. Procesar lotes con límites, cancelación y progreso. Liberar reproductores al salir y detener reproducción cuando corresponda al ciclo de vida. El autoguardado conserva recetas y referencias, no capturas gigantes del estado de UI.

## Límite WhatsApp

El editor produce composiciones y medios locales. Un adaptador de exportación construye derivados ajustados a un perfil de capacidades; un validador puro genera errores concretos. El proveedor entrega exclusivamente snapshots aprobados para exportar, con rutas y nombres permitidos, sin exponer biblioteca, borradores, audios privados ni el resto del directorio de archivos.

La pertenencia local y el paquete exportado son conceptos separados: paquetes locales ilimitados pueden requerir división por tipo/tamaño/cantidad. Mantener identificadores de exportación al actualizar y aumentar la versión de datos. La biblioteca no recibe límites de WhatsApp.

Una futura interfaz de capacidades distinguirá estático, animado y sonoro por cliente y versión, incluyendo estado desconocido. Agregar audio a una composición local no habilita exportación sonora. El transporte oficial se sustituirá o ampliará detrás de este límite si aparece una API documentada.

## Privacidad y permisos

SAF para documentos/carpetas seleccionados; retener solo lectura para fuentes de WhatsApp. Ningún permiso de almacenamiento total. Micrófono solo al grabar, notificaciones solo al habilitar avisos y cuando la versión lo requiera. No agregar estos permisos en Fase 0.

En Fase 1 se configuró allowBackup=false, con exclusiones de todos los dominios utilizados por el respaldo y la transferencia entre dispositivos, y DataStore reside en noBackupFilesDir. No se añadieron permisos. El futuro ZIP manual es independiente de Auto Backup y todavía no está implementado. Configuración basada en la [documentación de Android](https://developer.android.com/identity/data/autobackup), consultada el 2026-12-05; su comportamiento OEM se revisará manualmente.

## Pruebas previstas

Dominio: filtros, nombres, hashes, relaciones y validación de perfiles. Persistencia: consultas, migraciones y transacciones. Multimedia: fixtures pequeñas con dimensiones, duración, alpha y tamaños extremos. Integración: contrato del proveedor y pruebas reales en ambos clientes. Recuperación: procesos interrumpidos, falta de espacio, permisos revocados y ZIP corrupto. Las POC se detallan en TECHNICAL_RESEARCH.md.
