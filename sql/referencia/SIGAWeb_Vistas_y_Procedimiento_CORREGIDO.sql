/* SIGAWeb - COMPONENTES PENDIENTES, AZURE SQL DATABASE
   Ejecutar conectado a SIGA_DB; NO crea ni elimina tablas ni datos.
   Precondiciones: 20 tablas y las columnas indicadas en la revision.
   Incluye 5 vistas, 1 procedimiento y 3 triggers de validacion academica.
   Las vistas/procedimiento/triggers se crean o actualizan si ya existen.
   IMPORTANTE: el procedimiento de pago debe usarse en vez de INSERT directo.
*/
SET NOCOUNT ON;
GO
-- Verificar contexto y tablas antes de cambiar objetos
IF DB_NAME() <> N'SIGA_DB'
    THROW 52000, 'Debe conectarse a la base de datos SIGA_DB.', 1;
IF (SELECT COUNT(*) FROM sys.tables WHERE schema_id = SCHEMA_ID(N'dbo')) < 20
    THROW 52001, 'Faltan tablas: no ejecutar aun este archivo.', 1;
GO

-- VISTAS DE COLEGIATURAS Y ALERTAS
-- Los pagos anulados no reducen la deuda
CREATE OR ALTER VIEW dbo.vw_EstadoCuenta AS
SELECT c.CuentaId, c.MatriculaId, c.ConceptoId, cc.Nombre AS Concepto,
       c.PeriodoMes, c.FechaVencimiento, c.Monto,
       CAST(ISNULL(pa.TotalAbonado, 0) AS DECIMAL(12,2)) AS TotalAbonado,
       CAST(c.Monto - ISNULL(pa.TotalAbonado, 0) AS DECIMAL(12,2)) AS SaldoPendiente,
       CASE WHEN c.Monto <= ISNULL(pa.TotalAbonado, 0) THEN N'PAGADO'
            WHEN c.FechaVencimiento < CONVERT(DATE, (SYSUTCDATETIME() AT TIME ZONE 'UTC') AT TIME ZONE 'Central America Standard Time') THEN N'VENCIDO'
            WHEN ISNULL(pa.TotalAbonado, 0) > 0 THEN N'PARCIAL'
            ELSE N'PENDIENTE' END AS EstadoCuenta
FROM dbo.CuentasPorCobrar c
JOIN dbo.ConceptosCobro cc ON cc.ConceptoId = c.ConceptoId
OUTER APPLY (
    SELECT SUM(d.MontoAplicado) AS TotalAbonado
    FROM dbo.DetallePagos d
    JOIN dbo.Pagos p ON p.PagoId = d.PagoId AND p.Anulado = 0
    WHERE d.CuentaId = c.CuentaId
) pa
WHERE c.Anulada = 0;
GO

-- 7. VISTA PARA ALERTA INFORMATIVA EN EXAMENES: NUNCA BLOQUEA AUTOMATICAMENTE
CREATE OR ALTER VIEW dbo.vw_AlertasExamenHoy AS
SELECT m.MatriculaId, e.EstudianteId, e.CodigoEstudiante,
       CONCAT(e.Nombres, N' ', e.Apellidos) AS Estudiante,
       pe.PeriodoExamenId, pe.Nombre AS PeriodoExamen,
       COUNT(ec.CuentaId) AS MensualidadesVencidas,
       CAST(ISNULL(SUM(ec.SaldoPendiente), 0) AS DECIMAL(14,2)) AS SaldoVencido,
       CASE WHEN COUNT(ec.CuentaId) > 0 THEN N'ALERTA: SALDO VENCIDO'
            ELSE N'SIN DEUDA VENCIDA' END AS Alerta,
       N'PUEDE REALIZAR EXAMEN; NOTIFICAR A ADMINISTRACION SI EXISTE DEUDA' AS Indicacion
FROM dbo.Matriculas m
JOIN dbo.Estudiantes e ON e.EstudianteId = m.EstudianteId
JOIN dbo.Secciones s ON s.SeccionId = m.SeccionId
JOIN dbo.Parciales par ON par.AnioAcademicoId = s.AnioAcademicoId
JOIN dbo.PeriodosExamenes pe ON pe.ParcialId = par.ParcialId
    AND pe.Activo = 1
    AND CONVERT(DATE, (SYSUTCDATETIME() AT TIME ZONE 'UTC') AT TIME ZONE 'Central America Standard Time') BETWEEN pe.FechaInicio AND pe.FechaFin
LEFT JOIN dbo.vw_EstadoCuenta ec ON ec.MatriculaId = m.MatriculaId
    AND ec.SaldoPendiente > 0
    AND ec.FechaVencimiento < CONVERT(DATE, (SYSUTCDATETIME() AT TIME ZONE 'UTC') AT TIME ZONE 'Central America Standard Time')
    AND ec.ConceptoId IN (SELECT ConceptoId FROM dbo.ConceptosCobro WHERE EsMensualidad = 1)
WHERE m.Estado = N'ACTIVA'
GROUP BY m.MatriculaId, e.EstudianteId, e.CodigoEstudiante,
         e.Nombres, e.Apellidos, pe.PeriodoExamenId, pe.Nombre;
GO


-- PROCEDIMIENTO DE PAGO

-- Un pago se aplica a UNA cuenta; para varias cuentas invocar por separado.
-- NumeroRecibo debe ser unico y proporcionado por el backend.
-- Retorna el PagoId creado. Debe ejecutarse con el usuario SQL autorizado.
CREATE OR ALTER PROCEDURE dbo.sp_RegistrarPagoColegiatura
    @CuentaId BIGINT,
    @Monto DECIMAL(12,2),
    @NumeroRecibo NVARCHAR(40),
    @MetodoPago NVARCHAR(30),
    @RegistradoPorUsuarioId INT,
    @Referencia NVARCHAR(100) = NULL,
    @Observaciones NVARCHAR(250) = NULL
AS
BEGIN
    SET NOCOUNT ON;
    SET XACT_ABORT ON;
    IF @Monto IS NULL OR @Monto <= 0
        THROW 51001, 'El monto debe ser mayor que cero.', 1;
    IF @NumeroRecibo IS NULL OR LEN(TRIM(@NumeroRecibo)) = 0
        THROW 51002, 'El numero de recibo es obligatorio.', 1;
    IF @MetodoPago NOT IN (N'EFECTIVO', N'TRANSFERENCIA', N'TARJETA', N'DEPOSITO', N'OTRO')
       OR @MetodoPago IS NULL
        THROW 51003, 'Metodo de pago no valido.', 1;

    DECLARE @MatriculaId BIGINT, @MontoCargo DECIMAL(12,2),
            @Abonado DECIMAL(12,2), @PagoId BIGINT;
    BEGIN TRY
        BEGIN TRANSACTION;
        SELECT @MatriculaId = c.MatriculaId, @MontoCargo = c.Monto
        FROM dbo.CuentasPorCobrar c WITH (UPDLOCK, HOLDLOCK)
        WHERE c.CuentaId = @CuentaId AND c.Anulada = 0;
        IF @MatriculaId IS NULL
            THROW 51004, 'La cuenta no existe o esta anulada.', 1;
        SELECT @Abonado = COALESCE(SUM(d.MontoAplicado), 0)
        FROM dbo.DetallePagos d WITH (UPDLOCK, HOLDLOCK)
        INNER JOIN dbo.Pagos p ON p.PagoId = d.PagoId AND p.Anulado = 0
        WHERE d.CuentaId = @CuentaId;
        IF @Monto > (@MontoCargo - @Abonado)
            THROW 51005, 'El pago supera el saldo pendiente.', 1;
        IF NOT EXISTS (SELECT 1 FROM dbo.Usuarios WHERE UsuarioId = @RegistradoPorUsuarioId AND Activo = 1)
            THROW 51006, 'Usuario de cobro no existe o esta inactivo.', 1;
        INSERT dbo.Pagos (MatriculaId, NumeroRecibo, MontoTotal, MetodoPago,
                          Referencia, RegistradoPorUsuarioId, Observaciones)
        VALUES (@MatriculaId, @NumeroRecibo, @Monto, @MetodoPago,
                @Referencia, @RegistradoPorUsuarioId, @Observaciones);
        SET @PagoId = SCOPE_IDENTITY();
        INSERT dbo.DetallePagos (PagoId, CuentaId, MatriculaId, MontoAplicado)
        VALUES (@PagoId, @CuentaId, @MatriculaId, @Monto);
        COMMIT TRANSACTION;
        SELECT @PagoId AS PagoId, @CuentaId AS CuentaId, @Monto AS MontoAplicado;
    END TRY
    BEGIN CATCH
        IF @@TRANCOUNT > 0 ROLLBACK TRANSACTION;
        THROW;
    END CATCH
END;
GO


-- VISTAS ACADEMICAS Y VALIDACIONES DE INTEGRIDAD
-- Para panel y reportes
CREATE OR ALTER VIEW dbo.vw_EstudiantesMatriculados AS
SELECT e.EstudianteId, e.CodigoEstudiante,
       CONCAT(e.Nombres, N' ', e.Apellidos) AS Estudiante,
       m.MatriculaId, m.Estado AS EstadoMatricula,
       a.Nombre AS AnioAcademico, c.Nombre AS Curso,
       s.Nombre AS Seccion, s.Jornada
FROM dbo.Matriculas m
JOIN dbo.Estudiantes e ON e.EstudianteId = m.EstudianteId
JOIN dbo.Secciones s ON s.SeccionId = m.SeccionId
JOIN dbo.Cursos c ON c.CursoId = s.CursoId
JOIN dbo.AniosAcademicos a ON a.AnioAcademicoId = s.AnioAcademicoId;
GO

CREATE OR ALTER VIEW dbo.vw_ReporteCalificaciones AS
SELECT m.MatriculaId, e.CodigoEstudiante,
       CONCAT(e.Nombres, N' ', e.Apellidos) AS Estudiante,
       cu.Nombre AS Curso, se.Nombre AS Seccion,
       aa.Nombre AS AnioAcademico, asig.Nombre AS Asignatura,
       pa.Numero AS NumeroParcial, pa.Nombre AS Parcial,
       cal.Nota, cal.FechaRegistro
FROM dbo.Calificaciones cal
JOIN dbo.Matriculas m ON m.MatriculaId = cal.MatriculaId
JOIN dbo.Estudiantes e ON e.EstudianteId = m.EstudianteId
JOIN dbo.Secciones se ON se.SeccionId = m.SeccionId
JOIN dbo.Cursos cu ON cu.CursoId = se.CursoId
JOIN dbo.AniosAcademicos aa ON aa.AnioAcademicoId = se.AnioAcademicoId
JOIN dbo.Parciales pa ON pa.ParcialId = cal.ParcialId
JOIN dbo.AsignacionesDocentes ad ON ad.AsignacionId = cal.AsignacionId
JOIN dbo.Asignaturas asig ON asig.AsignaturaId = ad.AsignaturaId;
GO

CREATE OR ALTER VIEW dbo.vw_ResumenPagos AS
SELECT p.PagoId, p.NumeroRecibo, p.FechaPago, p.MontoTotal,
       p.MetodoPago, p.Referencia, p.Anulado,
       e.CodigoEstudiante, CONCAT(e.Nombres, N' ', e.Apellidos) AS Estudiante,
       u.NombreCompleto AS RecibidoPor
FROM dbo.Pagos p
JOIN dbo.Matriculas m ON m.MatriculaId = p.MatriculaId
JOIN dbo.Estudiantes e ON e.EstudianteId = m.EstudianteId
JOIN dbo.Usuarios u ON u.UsuarioId = p.RegistradoPorUsuarioId;
GO

-- 11. RESTRICCIONES EXTRA DE INTEGRIDAD ACADEMICA
-- Impide matricular al mismo estudiante en dos secciones del mismo ano.
CREATE OR ALTER TRIGGER dbo.trg_Matriculas_UnicaPorAnio
ON dbo.Matriculas
AFTER INSERT, UPDATE
AS
BEGIN
    SET NOCOUNT ON;
    IF EXISTS (
        SELECT 1
        FROM dbo.Matriculas m1
        JOIN dbo.Secciones s1 ON s1.SeccionId = m1.SeccionId
        JOIN dbo.Matriculas m2 ON m2.EstudianteId = m1.EstudianteId
              AND m2.MatriculaId <> m1.MatriculaId
        JOIN dbo.Secciones s2 ON s2.SeccionId = m2.SeccionId
              AND s2.AnioAcademicoId = s1.AnioAcademicoId
        WHERE m1.MatriculaId IN (SELECT MatriculaId FROM inserted)
    )
    BEGIN
        THROW 51010, 'Un estudiante no puede tener dos matriculas para el mismo ano academico.', 1;
    END
END;
GO

CREATE OR ALTER TRIGGER dbo.trg_Calificaciones_ValidarAsignacion
ON dbo.Calificaciones
AFTER INSERT, UPDATE
AS
BEGIN
    SET NOCOUNT ON;
    IF EXISTS (
        SELECT 1 FROM inserted i
        JOIN dbo.Matriculas m ON m.MatriculaId = i.MatriculaId
        JOIN dbo.Secciones s ON s.SeccionId = m.SeccionId
        JOIN dbo.AsignacionesDocentes ad ON ad.AsignacionId = i.AsignacionId
        JOIN dbo.Parciales pa ON pa.ParcialId = i.ParcialId
        WHERE ad.SeccionId <> s.SeccionId OR pa.AnioAcademicoId <> s.AnioAcademicoId
    ) THROW 51011, 'La nota debe pertenecer a la seccion y ano de la matricula.', 1;
END;
GO

CREATE OR ALTER TRIGGER dbo.trg_Asistencias_ValidarAsignacion
ON dbo.Asistencias
AFTER INSERT, UPDATE
AS
BEGIN
    SET NOCOUNT ON;
    IF EXISTS (
        SELECT 1 FROM inserted i
        JOIN dbo.Matriculas m ON m.MatriculaId = i.MatriculaId
        JOIN dbo.AsignacionesDocentes ad ON ad.AsignacionId = i.AsignacionId
        WHERE ad.SeccionId <> m.SeccionId
    ) THROW 51012, 'La asistencia debe corresponder a la seccion del estudiante.', 1;
END;
GO


-- Comprobaciones (no alteran datos)
SELECT name AS Vista FROM sys.views WHERE schema_id = SCHEMA_ID(N'dbo') ORDER BY name;
SELECT name AS Procedimiento FROM sys.procedures WHERE schema_id = SCHEMA_ID(N'dbo') ORDER BY name;
SELECT name AS TriggerSQL FROM sys.triggers WHERE parent_class = 1 ORDER BY name;
SELECT name, parent_object_id, is_disabled FROM sys.check_constraints WHERE parent_object_id IN (OBJECT_ID(N'dbo.Pagos'),OBJECT_ID(N'dbo.CuentasPorCobrar'),OBJECT_ID(N'dbo.DetallePagos'),OBJECT_ID(N'dbo.Calificaciones')) ORDER BY name;
GO
