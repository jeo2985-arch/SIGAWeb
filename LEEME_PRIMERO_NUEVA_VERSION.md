# SIGAWeb — proyecto integrado para revisión en NetBeans

## Qué se corrigió en esta versión
- Al iniciar sesión con el rol exclusivo ESTUDIANTE, la ruta `/` redirige a `/portal`.
- Navegación principal filtrada según los roles autenticados.
- El portal muestra ficha, matrículas, acceso a boleta, pagos, asistencias y avisos, con mensajes cuando no existen registros.
- La protección de `/portal` y del CRUD genérico `/modulo/**` se reforzó desde SecurityConfig.
- Se conservaron los controladores y plantillas anteriores de boletas por sección, reportes, acumulativos, Secretaría y finanzas.

## Instalación segura
1. Respalda el proyecto y la base de datos actual. Descomprime este ZIP en carpeta nueva (NO sobrescribas la versión en producción).
2. Abre la carpeta que contiene `pom.xml` desde NetBeans.
3. Configura DB_URL, DB_USER y DB_PASSWORD **en tu propio equipo**; nunca los incluyas en archivos públicos o ZIPs.
4. Ejecuta Clean and Build y luego `spring-boot:run` (NO el perfil exec con ${start-class}).
5. Si la base solo contiene las 20 tablas originales, evalúa y respalda antes de ejecutar `sql/01_ampliacion_siga.sql` y `sql/02_recuperacion_contrasena.sql`; son ampliaciones de esquema, no debes aplicar scripts base que creen otra vez tus tablas ya existentes.
6. Ingresa con una cuenta de rol ESTUDIANTE y verifica `/portal` y `/portal/boleta`. Para reportes administrativos usa cuenta con autorización y `/reportes/boletas`.

## Alcance real
El paquete reproduce la integración de código que tenemos disponible. No contiene cuentas ni credenciales ni conexión funcional a la base de datos por sí solo. No se probó contra tu servidor Azure SQL. No se garantiza que módulos en desarrollo —promoción, QR, históricos, encargados— estén completos. No ejecutes cambios de producción sin revisar antes esquema y respaldo.

## Problema de la captura
`/portal` devuelve la ficha con datos. La ruta con dos asteriscos `/portal**` es distinta y da HTTP 404. Debes abrir `http://localhost:8080/portal` sin caracteres añadidos.
