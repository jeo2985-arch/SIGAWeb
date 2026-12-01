# SIGAWeb — Revisión integral de formularios (versión de trabajo)

## Antes de instalar
Esta entrega integra el proyecto base y las actualizaciones existentes de matrícula, búsqueda por identidad y cuadrícula de notas. Es una **versión de prueba**, no una certificación de funcionamiento en Azure. Haz respaldo de tu proyecto y de la base de datos.

## Cambios
- Formularios CRUD genéricos: se sustituyen identificadores de relaciones por combos con nombres descriptivos, derivados de las claves foráneas de SQL Server.
- Listados: se muestran descripciones para relaciones en vez de números internos (hasta 1000 opciones consultadas por referencia).
- Matrículas: formulario especial por estudiante, año, curso y sección.
- Asignaciones: búsqueda de docentes por identidad; año, curso, sección, asignatura.
- Notas: cuadrícula de calificaciones por asignación y parcial.
- Tesorería: selección de colegiatura pendiente por estudiante, mes y saldo.
- Validaciones: se comprueba existencia de claves foráneas al guardar.
- Roles: se conservan restricciones de Spring Security.
- Seguridad: se evita exponer PasswordHash en listados genéricos.

## Instalación
1. Copia de seguridad de C:\SIGAWeb.
2. Copia el **contenido** de esta carpeta del proyecto en C:\SIGAWeb, respaldando los archivos que se sustituyen.
3. Mantén tu configuración actual de `application.properties` y variables `DB_*`; no subas credenciales al repositorio.
4. En NetBeans usa `Clean and Build` y luego `spring-boot:run`.
5. Verifica cada flujo: catálogo, estudiantes, docentes, matrículas, asignaciones, parciales, notas, asistencia, cargos y pagos.

## Limitaciones y pruebas pendientes
- No se comprobó acceso a tu servidor Azure SQL desde este entorno. No introducir datos reales hasta superar las pruebas locales.
- Los catálogos generales no equivalen todavía a un plan de estudios específico por curso; hace falta un modelo que relacione `Curso` con `Asignatura` si buscas esa restricción.
- El registro de pagos depende del procedimiento `sp_RegistrarPagoColegiatura` instalado en Azure.
- Revisa las reglas del negocio y autorizaciones antes de usarlo en producción (evaluación, pagos, privacidad, auditoría).
- Los listados pueden ser lentos con volúmenes grandes; se recomienda búsqueda/paginación en producción.
- Este paquete incluye código para adaptar, no una migración automática de los archivos que ya modificaste localmente. Conserva copia de tus personalizaciones antes de reemplazar.
