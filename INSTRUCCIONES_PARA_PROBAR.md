# SIGAWeb — proyecto integrado para pruebas

Esta carpeta es el **proyecto Maven completo reconstruido** a partir de la base de SIGAWeb y del parche más reciente de Reportes y Boletas. No reemplaces el proyecto local que ya funciona sin hacer un respaldo.

## Preparación
1. Extrae esta carpeta en `C:\ProyectosJava\SIGAWeb_Proyecto_Completo_Con_Reportes`.
2. En NetBeans, **Archivo > Abrir proyecto** y selecciona la carpeta que contiene `pom.xml`.
3. Configura las variables de entorno de tu sesión: `DB_URL`, `DB_USER`, `DB_PASSWORD` (no pegues credenciales en el repositorio). La URL debe señalar tu Azure SQL `SIGA_DB`.
4. **Antes de ejecutar scripts de base de datos**, haz respaldo y revisa qué tablas ya existen. El script `sql/01_ampliacion_siga.sql` es para la ampliación; `sql/02_recuperacion_contrasena.sql` es para recuperación por correo. Los scripts en `sql/referencia` son de referencia y **no deben ejecutarse sobre datos existentes como reinicialización**.
5. En NetBeans cambia la acción Run de `process-classes org.codehaus.mojo:exec-maven-plugin:3.1.0:exec` a `spring-boot:run`, en Propiedades > Acciones.
6. Ejecuta **Clean and Build** y después `spring-boot:run`.
7. Ingresa a `http://localhost:8080/login`, luego `http://localhost:8080/reportes`.

## Rutas nuevas que debes verificar
- `/reportes/boletas` — filtros por año/curso/sección/jornada, boleta individual y todas.
- `/reportes/cuadricula/matriculados` — imprimir alumno y sección.
- `/reportes/cuadricula/calificaciones` — imprimir alumno y sección.
- `/reportes/cuadricula/asistencia` — imprimir alumno y sección.
- `/reportes/cuadricula/acumulativos` — requiere tablas complementarias.
- `/ampliacion/secretaria`, `/ampliacion/admin`, `/ampliacion/acumulativos`, `/ampliacion/reportes`.

## Archivos integrados desde última corrección
- `src/main/resources/templates/reportes-cuadricula.html`
- `src/main/resources/templates/reports.html`
- `src/main/resources/templates/reportes-cuadricula-imprimir.html`
- `src/main/resources/templates/boletas-imprimir-todas.html`
- `src/main/resources/templates/boletas-buscar.html`
- `src/main/resources/templates/boleta-imprimir.html`
- `src/main/java/com/siga/web/controller/BoletasPorSeccionController.java`
- `src/main/java/com/siga/web/controller/ReportsController.java`
- `src/main/java/com/siga/web/controller/ReportesCuadriculaController.java`

## Alcance de validación
Se validó que los archivos fuente, rutas de plantillas y estructura XML estén presentes, y que el ZIP sea legible. **No se ejecutó Maven ni se conectó a Azure SQL** en el entorno de empaquetado. Si falla la ejecución, envía el primer `[ERROR]` de NetBeans; el proyecto actual de tu equipo puede diferir de esta reconstrucción.
