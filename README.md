# SIGAWeb — Sistema de Gestión Académica (Java Web)

Proyecto Maven Java 21 / Spring Boot 3.5.16 / Thymeleaf / JDBC / Microsoft Azure SQL. Abre directamente en Apache NetBeans.

## 1. Requisitos

- Java JDK 21; NetBeans con Maven, o Apache Maven 3.9+
- Base de datos **SIGA_DB** de Azure SQL creada según el esquema de 20 tablas del proyecto anterior.
- Las 6 funciones de roles deben existir en `dbo.Roles`: ADMINISTRADOR, DIRECTOR, DOCENTE, TESORERIA, SECRETARIA, ESTUDIANTE.
- Concepto `COLEGIATURA` con `EsMensualidad=1`.
- Procedimiento `dbo.sp_RegistrarPagoColegiatura` con los parámetros del archivo `src/main/resources/sql/01_procedimiento_pago.sql`.
- Las cinco vistas `vw_EstadoCuenta`, `vw_AlertasExamenHoy`, `vw_EstudiantesMatriculados`, `vw_ReporteCalificaciones`, `vw_ResumenPagos`.

**Este ZIP NO crea de nuevo las tablas** ni inserta alumnos o pagos ficticios.

## 2. Preparar Azure SQL

1. Confirma conectividad en Azure (regla de firewall de la IP pública de tu equipo).
2. Ejecuta `src/main/resources/sql/01_procedimiento_pago.sql` si no existe el procedimiento.
3. Ejecuta `src/main/resources/sql/02_vistas_corregidas.sql` para actualizar las vistas de matrículas y alertas. No elimina datos.
4. Comprueba los objetos con `src/main/resources/sql/03_verificar.sql`.
5. Crea un usuario SQL con los permisos mínimos que correspondan a los módulos que usará la aplicación; evita utilizar el administrador del servidor en producción.

## 3. Configurar credenciales SIN subirlas a GitHub

En PowerShell (Windows), antes de ejecutar NetBeans o Maven en ESA sesión:

```powershell
$env:DB_URL='jdbc:sqlserver://TU-SERVIDOR.database.windows.net:1433;databaseName=SIGA_DB;encrypt=true;trustServerCertificate=false;loginTimeout=30'
$env:DB_USER='TU_USUARIO_SQL'
$env:DB_PASSWORD='TU_CONTRASENA_SQL'
$env:ADMIN_EMAIL='admin@tu-institucion.edu.hn'
$env:ADMIN_PASSWORD='Cambia-Esta-Clave-Segura-2027!'
$env:ADMIN_NAME='Administrador General'
```

Sustituye todos los valores de ejemplo. El bootstrap crea la cuenta administrador solo cuando el correo no existe. **Después del primer inicio, borra ADMIN_PASSWORD y ADMIN_EMAIL del entorno y reinicia**. Para uso real, cambia la contraseña de ejemplo por una propia y considera un administrador creado previamente con un mecanismo de aprovisionamiento más seguro.

## 4. Ejecutar

```powershell
mvn clean package
mvn spring-boot:run
```

Desde NetBeans: File > Open Project > selecciona `SIGAWeb_Proyecto_Completo`. En el primer arranque Maven necesitará descargar dependencias. Navega a `http://localhost:8080/login`.

## 5. Funcionalidades entregadas

- Inicio de sesión (Spring Security, BCrypt, CSRF, sesiones), seis roles, alta de usuarios por administrador.
- Panel principal y módulos de catálogo para las 20 tablas (algunos son solo lectura por seguridad).
- Formularios de alta/edición en catálogos académicos, estudiantes, docentes, matrículas, asignaciones, parciales, conceptos y cuentas por cobrar.
- Docente: listado de sus clases, captura de notas y asistencia de sus secciones.
- Estudiante: consulta de sus notas, matrículas, saldos y alertas vinculadas a su usuario.
- Tesorería: saldos, historial, abonos mediante procedimiento almacenado de Azure; admite pagos parciales.
- Reportes de las vistas existentes, exportación CSV e impresión/PDF desde el navegador.
- Alertas financieras **solo informativas**, nunca bloquean exámenes automáticamente.

## 6. Limitaciones importantes

**Base funcional para instalación y adaptación, NO software certificado para producción.** No se dispone de acceso a tu servidor Azure y no se ha ejecutado una prueba de integración contra tus datos. El código coincide con el esquema SQL que construimos en la conversación, pero las modificaciones ejecutadas manualmente en Azure pueden diferir.

Antes de operar en una institución real, faltan: pruebas de integración con Azure, controles granulares de autorización por sección en todos los CRUD, validaciones de negocio exhaustivas, recuperación de contraseña, auditoría de cambios, respaldos, manejo de errores más detallado, recibos fiscales oficiales si aplican, paginación y reportes PDF maquetados (actualmente se usa la función Imprimir a PDF del navegador). Los formularios genéricos piden los IDs de relaciones; conviene sustituirlos por combos al adaptar el sistema a tu institución. No publiques este prototipo en Internet sin revisión de seguridad.

**Nota:** El botón de registro de pagos ejecuta operaciones reales. Usa registros de prueba en una base de pruebas primero.

## 7. Flujo de prueba recomendado

1. Ejecuta el script de verificación.
2. Crea el administrador con variables de entorno (sin publicarlas).
3. Crea un docente y usuario DOCENTE; vincula `Docentes.UsuarioId`.
4. Crea un estudiante y usuario ESTUDIANTE; vincula `Estudiantes.UsuarioId`.
5. Configura un parcial y su período de exámenes.
6. Crea una asignación docente y matrícula a la misma sección.
7. Introduce una nota y una asistencia desde `/docencia`.
8. Crea una cuenta por cobrar de concepto COLEGIATURA con `PeriodoMes` primer día del mes.
9. Ejecuta un pago de prueba desde `/pagos` usando Tesorería.
10. Comprueba la vista de estado de cuenta y el portal del estudiante.
11. En un período de exámenes activo, comprueba la alerta informativa.
12. Exporta un reporte en CSV o imprime a PDF desde el navegador.
