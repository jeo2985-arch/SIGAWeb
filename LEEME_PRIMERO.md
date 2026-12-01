# SIGAWeb integrado — versión de prueba

Este ZIP integra **una reconstrucción a partir de los archivos de proyecto y parches conservados en el chat**. No es una exportación de `C:\SIGAWeb` actual, así que pueden existir diferencias con tu versión local. **No está verificado por compilación Maven ni conexión a Azure SQL en este entorno.**

## Antes de ejecutar

1. Haz copia de seguridad de tu `C:\SIGAWeb` actual y de Azure SQL `SIGA_DB`.
2. Extrae este ZIP a **una carpeta distinta**, por ejemplo `C:\SIGAWeb_Prueba`. **No sobrescribas** tu proyecto que actualmente funciona.
3. Desde NetBeans: Archivo > Abrir proyecto, selecciona la carpeta que contiene `pom.xml`.
4. Configura `DB_URL`, `DB_USER` y `DB_PASSWORD` como variables de entorno **en tu equipo**, no guardes claves en los fuentes. Si ejecutas desde otra instancia de NetBeans, reiníciala para que herede las variables.
5. En Azure SQL **existente**, ejecuta solo `sql/01_ampliacion_siga.sql` y `sql/02_recuperacion_contrasena.sql` DESPUÉS de revisar sus efectos y de hacer respaldo. **No ejecutes** los scripts dentro de `sql/referencia/` sobre tu base existente: son documentación/bases de reconstrucción y pueden intentar recrear objetos.
6. NetBeans > Clean and Build, y luego Run (Spring Boot). Accede a http://localhost:8080/login.
7. Recuperación por correo: desactivada hasta configurar SMTP. El ojo para mostrar contraseña funciona sin SMTP.

## Comprobaciones sugeridas

- Login administrador y docente
- Matrículas: combos y edición
- Asignaciones: búsqueda por identidad, edición
- Docencia: resumen, cuadrícula de notas y asistencia
- Portal estudiante: ficha y boleta
- Reportes filtrados
- Nuevos módulos bajo `/ampliacion/secretaria`, `/ampliacion/admin`, `/ampliacion/acumulativos`, `/ampliacion/reportes`, `/ampliacion/horarios`.

## Limitaciones y precauciones

- El paquete incluye una versión funcional esperada por los controladores, pero no está compilado ni probado aquí. Si Clean and Build falla, usa el **primer error** de la consola para corregir el archivo correspondiente.
- Las funciones de promoción automática, cierres de parciales, importación Excel, QR, auditoría completa, respaldos automáticos y portal de padres en producción **no están terminadas** en esta integración.
- Los datos históricos oficiales no deben inventarse ni inferirse de años con notas incompletas.
- No habilites acceso a familiares sin proceso de verificación y autorización.
- No asignes contraseñas compartidas a alumnos en un entorno real.
- Los formularios deben validarse con cuentas de cada rol antes de usar datos reales.

## Rutas y estructura

- `src/main/java/com/siga/web`: controladores, servicios, configuración.
- `src/main/resources/templates`: interfaces Thymeleaf.
- `src/main/resources/application.properties`: configuración por variables de entorno.
- `sql/01_ampliacion_siga.sql`: tablas complementarias.
- `sql/02_recuperacion_contrasena.sql`: recuperación de contraseña.
- `sql/referencia`: SQL histórico, NO ejecutar sobre base productiva sin auditoría.

## Historial de integración
- SIGAWeb_Revision_Integral_Formularios.zip
- SIGAWeb_Correccion_Busqueda_Identidad.zip
- SIGAWeb_Cuadricula_Calificaciones.zip
- SIGAWeb_Parche_Docencia_Portal_Reportes.zip
- SIGAWeb_Parche_Olvido_Contrasena_Ojo.zip
- SIGAWeb_Ampliacion_Modular_Solo_Nuevos.zip
