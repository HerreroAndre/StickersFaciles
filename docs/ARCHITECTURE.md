# Arquitectura propuesta

Estado: diseño de Fase 0, sin creación de clases ni paquetes vacíos.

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

La plantilla activa allowBackup y reglas de respaldo de Android: revisar y ajustar en Fase 1 para cumplir almacenamiento exclusivamente local; no confundir el futuro ZIP elegido por el usuario con Auto Backup del sistema.

## Pruebas previstas

Dominio: filtros, nombres, hashes, relaciones y validación de perfiles. Persistencia: consultas, migraciones y transacciones. Multimedia: fixtures pequeñas con dimensiones, duración, alpha y tamaños extremos. Integración: contrato del proveedor y pruebas reales en ambos clientes. Recuperación: procesos interrumpidos, falta de espacio, permisos revocados y ZIP corrupto. Las POC se detallan en TECHNICAL_RESEARCH.md.
