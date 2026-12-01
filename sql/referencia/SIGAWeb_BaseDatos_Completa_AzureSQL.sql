/*
 SIGAWeb - BASE DE DATOS COMPLETA PARA AZURE SQL DATABASE
 VERSION: 2.0 - 2026-11-23
 EJECUCION: conectado directamente a SIGA_DB, base de datos VACIA.
 No incluye USE ni CREATE DATABASE (crear SIGA_DB desde Azure Portal).
 Requiere permiso para CREATE TABLE, VIEW y PROCEDURE.
 IMPORTANTE: NO ejecutar de nuevo sobre una base con las tablas creadas.
 */
SET NOCOUNT ON;
GO

-- 1. SEGURIDAD
CREATE TABLE dbo.Roles (
    RolId INT IDENTITY(1,1) NOT NULL CONSTRAINT PK_Roles PRIMARY KEY,
    Nombre NVARCHAR(40) NOT NULL CONSTRAINT UQ_Roles_Nombre UNIQUE,
    Descripcion NVARCHAR(200) NULL
);
GO
CREATE TABLE dbo.Usuarios (
    UsuarioId INT IDENTITY(1,1) NOT NULL CONSTRAINT PK_Usuarios PRIMARY KEY,
    NombreCompleto NVARCHAR(150) NOT NULL,
    Correo NVARCHAR(150) NOT NULL CONSTRAINT UQ_Usuarios_Correo UNIQUE,
    PasswordHash NVARCHAR(255) NOT NULL,
    Activo BIT NOT NULL CONSTRAINT DF_Usuarios_Activo DEFAULT (1),
    CreadoEn DATETIME2(0) NOT NULL CONSTRAINT DF_Usuarios_Creado DEFAULT (SYSUTCDATETIME())
);
GO
CREATE TABLE dbo.UsuarioRoles (
    UsuarioId INT NOT NULL,
    RolId INT NOT NULL,
    CONSTRAINT PK_UsuarioRoles PRIMARY KEY (UsuarioId, RolId),
    CONSTRAINT FK_UsuarioRoles_Usuario FOREIGN KEY (UsuarioId) REFERENCES dbo.Usuarios(UsuarioId),
    CONSTRAINT FK_UsuarioRoles_Rol FOREIGN KEY (RolId) REFERENCES dbo.Roles(RolId)
);
GO

-- 2. CATALOGOS ACADEMICOS
CREATE TABLE dbo.AniosAcademicos (
    AnioAcademicoId INT IDENTITY(1,1) NOT NULL CONSTRAINT PK_Anios PRIMARY KEY,
    Nombre NVARCHAR(30) NOT NULL CONSTRAINT UQ_Anios_Nombre UNIQUE,
    FechaInicio DATE NOT NULL,
    FechaFin DATE NOT NULL,
    Activo BIT NOT NULL CONSTRAINT DF_Anios_Activo DEFAULT (0),
    CONSTRAINT CK_Anios_Fechas CHECK (FechaFin >= FechaInicio)
);
GO
CREATE TABLE dbo.Cursos (
    CursoId INT IDENTITY(1,1) NOT NULL CONSTRAINT PK_Cursos PRIMARY KEY,
    Nombre NVARCHAR(100) NOT NULL CONSTRAINT UQ_Cursos_Nombre UNIQUE,
    Nivel NVARCHAR(60) NULL,
    Activo BIT NOT NULL CONSTRAINT DF_Cursos_Activo DEFAULT (1)
);
GO
CREATE TABLE dbo.Secciones (
    SeccionId INT IDENTITY(1,1) NOT NULL CONSTRAINT PK_Secciones PRIMARY KEY,
    CursoId INT NOT NULL,
    AnioAcademicoId INT NOT NULL,
    Nombre NVARCHAR(20) NOT NULL,
    Jornada NVARCHAR(30) NOT NULL,
    Capacidad INT NULL,
    CONSTRAINT CK_Secciones_Capacidad CHECK (Capacidad IS NULL OR Capacidad > 0),
    CONSTRAINT UQ_Secciones UNIQUE (CursoId, AnioAcademicoId, Nombre, Jornada),
    CONSTRAINT FK_Secciones_Curso FOREIGN KEY (CursoId) REFERENCES dbo.Cursos(CursoId),
    CONSTRAINT FK_Secciones_Anio FOREIGN KEY (AnioAcademicoId) REFERENCES dbo.AniosAcademicos(AnioAcademicoId)
);
GO
CREATE TABLE dbo.Asignaturas (
    AsignaturaId INT IDENTITY(1,1) NOT NULL CONSTRAINT PK_Asignaturas PRIMARY KEY,
    Codigo NVARCHAR(25) NOT NULL CONSTRAINT UQ_Asignaturas_Codigo UNIQUE,
    Nombre NVARCHAR(120) NOT NULL,
    Activa BIT NOT NULL CONSTRAINT DF_Asignaturas_Activa DEFAULT (1)
);
GO
CREATE TABLE dbo.Docentes (
    DocenteId INT IDENTITY(1,1) NOT NULL CONSTRAINT PK_Docentes PRIMARY KEY,
    Identidad NVARCHAR(25) NULL,
    Nombres NVARCHAR(100) NOT NULL,
    Apellidos NVARCHAR(100) NOT NULL,
    Correo NVARCHAR(150) NULL,
    Telefono NVARCHAR(25) NULL,
    UsuarioId INT NULL,
    Activo BIT NOT NULL CONSTRAINT DF_Docentes_Activo DEFAULT (1),
    CONSTRAINT FK_Docentes_Usuario FOREIGN KEY (UsuarioId) REFERENCES dbo.Usuarios(UsuarioId)
);
GO
CREATE UNIQUE INDEX UX_Docentes_Identidad ON dbo.Docentes(Identidad) WHERE Identidad IS NOT NULL;
CREATE UNIQUE INDEX UX_Docentes_Usuario ON dbo.Docentes(UsuarioId) WHERE UsuarioId IS NOT NULL;
GO
CREATE TABLE dbo.Estudiantes (
    EstudianteId INT IDENTITY(1,1) NOT NULL CONSTRAINT PK_Estudiantes PRIMARY KEY,
    CodigoEstudiante NVARCHAR(30) NOT NULL CONSTRAINT UQ_Estudiantes_Codigo UNIQUE,
    Identidad NVARCHAR(25) NULL,
    Nombres NVARCHAR(100) NOT NULL,
    Apellidos NVARCHAR(100) NOT NULL,
    FechaNacimiento DATE NULL,
    Sexo NVARCHAR(20) NULL,
    Direccion NVARCHAR(250) NULL,
    TelefonoResponsable NVARCHAR(25) NULL,
    NombreResponsable NVARCHAR(150) NULL,
    CorreoResponsable NVARCHAR(150) NULL,
    UsuarioId INT NULL,
    Activo BIT NOT NULL CONSTRAINT DF_Estudiantes_Activo DEFAULT (1),
    CONSTRAINT FK_Estudiantes_Usuario FOREIGN KEY (UsuarioId) REFERENCES dbo.Usuarios(UsuarioId)
);
GO
CREATE UNIQUE INDEX UX_Estudiantes_Usuario ON dbo.Estudiantes(UsuarioId) WHERE UsuarioId IS NOT NULL;
CREATE UNIQUE INDEX UX_Estudiantes_Identidad ON dbo.Estudiantes(Identidad) WHERE Identidad IS NOT NULL;
GO
CREATE TABLE dbo.Matriculas (
    MatriculaId BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT PK_Matriculas PRIMARY KEY,
    EstudianteId INT NOT NULL,
    SeccionId INT NOT NULL,
    FechaMatricula DATE NOT NULL CONSTRAINT DF_Matriculas_Fecha DEFAULT (CONVERT(DATE, SYSUTCDATETIME())),
    Estado NVARCHAR(20) NOT NULL CONSTRAINT DF_Matriculas_Estado DEFAULT (N'ACTIVA'),
    Observaciones NVARCHAR(300) NULL,
    CONSTRAINT CK_Matriculas_Estado CHECK (Estado IN (N'ACTIVA', N'RETIRADA', N'FINALIZADA')),
    CONSTRAINT UQ_Matriculas_EstudianteSeccion UNIQUE (EstudianteId, SeccionId),
    CONSTRAINT FK_Matriculas_Estudiante FOREIGN KEY (EstudianteId) REFERENCES dbo.Estudiantes(EstudianteId),
    CONSTRAINT FK_Matriculas_Seccion FOREIGN KEY (SeccionId) REFERENCES dbo.Secciones(SeccionId)
);
GO
CREATE TABLE dbo.AsignacionesDocentes (
    AsignacionId BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT PK_Asignaciones PRIMARY KEY,
    DocenteId INT NOT NULL,
    SeccionId INT NOT NULL,
    AsignaturaId INT NOT NULL,
    CONSTRAINT UQ_Asignaciones_SeccionMateria UNIQUE (SeccionId, AsignaturaId),
    CONSTRAINT FK_Asignaciones_Docente FOREIGN KEY (DocenteId) REFERENCES dbo.Docentes(DocenteId),
    CONSTRAINT FK_Asignaciones_Seccion FOREIGN KEY (SeccionId) REFERENCES dbo.Secciones(SeccionId),
    CONSTRAINT FK_Asignaciones_Materia FOREIGN KEY (AsignaturaId) REFERENCES dbo.Asignaturas(AsignaturaId)
);
GO
CREATE TABLE dbo.Parciales (
    ParcialId INT IDENTITY(1,1) NOT NULL CONSTRAINT PK_Parciales PRIMARY KEY,
    AnioAcademicoId INT NOT NULL,
    Numero TINYINT NOT NULL,
    Nombre NVARCHAR(60) NOT NULL,
    FechaInicio DATE NOT NULL,
    FechaFin DATE NOT NULL,
    CONSTRAINT CK_Parciales_Numero CHECK (Numero BETWEEN 1 AND 6),
    CONSTRAINT CK_Parciales_Fechas CHECK (FechaFin >= FechaInicio),
    CONSTRAINT UQ_Parciales_AnioNumero UNIQUE (AnioAcademicoId, Numero),
    CONSTRAINT FK_Parciales_Anio FOREIGN KEY (AnioAcademicoId) REFERENCES dbo.AniosAcademicos(AnioAcademicoId)
);
GO
CREATE TABLE dbo.Calificaciones (
    CalificacionId BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT PK_Calificaciones PRIMARY KEY,
    MatriculaId BIGINT NOT NULL,
    AsignacionId BIGINT NOT NULL,
    ParcialId INT NOT NULL,
    Nota DECIMAL(5,2) NOT NULL,
    FechaRegistro DATETIME2(0) NOT NULL CONSTRAINT DF_Calificaciones_Fecha DEFAULT (SYSUTCDATETIME()),
    CONSTRAINT CK_Calificaciones_Nota CHECK (Nota BETWEEN 0 AND 100),
    CONSTRAINT UQ_Calificaciones UNIQUE (MatriculaId, AsignacionId, ParcialId),
    CONSTRAINT FK_Calificaciones_Matricula FOREIGN KEY (MatriculaId) REFERENCES dbo.Matriculas(MatriculaId),
    CONSTRAINT FK_Calificaciones_Asignacion FOREIGN KEY (AsignacionId) REFERENCES dbo.AsignacionesDocentes(AsignacionId),
    CONSTRAINT FK_Calificaciones_Parcial FOREIGN KEY (ParcialId) REFERENCES dbo.Parciales(ParcialId)
);
GO
CREATE TABLE dbo.Asistencias (
    AsistenciaId BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT PK_Asistencias PRIMARY KEY,
    MatriculaId BIGINT NOT NULL,
    AsignacionId BIGINT NOT NULL,
    Fecha DATE NOT NULL,
    Estado NVARCHAR(20) NOT NULL,
    Observacion NVARCHAR(250) NULL,
    CONSTRAINT CK_Asistencias_Estado CHECK (Estado IN (N'PRESENTE', N'AUSENTE', N'TARDANZA', N'JUSTIFICADA')),
    CONSTRAINT UQ_Asistencias UNIQUE (MatriculaId, AsignacionId, Fecha),
    CONSTRAINT FK_Asistencias_Matricula FOREIGN KEY (MatriculaId) REFERENCES dbo.Matriculas(MatriculaId),
    CONSTRAINT FK_Asistencias_Asignacion FOREIGN KEY (AsignacionId) REFERENCES dbo.AsignacionesDocentes(AsignacionId)
);
GO

-- 3. FINANZAS: CUENTAS Y PAGOS (EN LEMPIRAS, O MONEDA CONFIGURADA)
CREATE TABLE dbo.ConceptosCobro (
    ConceptoId INT IDENTITY(1,1) NOT NULL CONSTRAINT PK_Conceptos PRIMARY KEY,
    Nombre NVARCHAR(100) NOT NULL CONSTRAINT UQ_Conceptos_Nombre UNIQUE,
    EsMensualidad BIT NOT NULL CONSTRAINT DF_Conceptos_EsMensualidad DEFAULT (0),
    Activo BIT NOT NULL CONSTRAINT DF_Conceptos_Activo DEFAULT (1)
);
GO
CREATE TABLE dbo.CuentasPorCobrar (
    CuentaId BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT PK_Cuentas PRIMARY KEY,
    MatriculaId BIGINT NOT NULL,
    ConceptoId INT NOT NULL,
    PeriodoMes DATE NULL, -- Primer dia del mes cuando se trata de colegiatura mensual
    Descripcion NVARCHAR(200) NULL,
    FechaEmision DATE NOT NULL CONSTRAINT DF_Cuentas_Emision DEFAULT (CONVERT(DATE, SYSUTCDATETIME())),
    FechaVencimiento DATE NOT NULL,
    Monto DECIMAL(12,2) NOT NULL,
    Anulada BIT NOT NULL CONSTRAINT DF_Cuentas_Anulada DEFAULT (0),
    CONSTRAINT CK_Cuentas_Monto CHECK (Monto > 0),
    CONSTRAINT CK_Cuentas_PeriodoMes CHECK (PeriodoMes IS NULL OR DAY(PeriodoMes) = 1),
    CONSTRAINT FK_Cuentas_Matricula FOREIGN KEY (MatriculaId) REFERENCES dbo.Matriculas(MatriculaId),
    CONSTRAINT FK_Cuentas_Concepto FOREIGN KEY (ConceptoId) REFERENCES dbo.ConceptosCobro(ConceptoId)
);
GO
-- Evita emitir dos cargos del mismo concepto y mes para una misma matricula.
CREATE UNIQUE INDEX UX_Cuentas_Mensuales
    ON dbo.CuentasPorCobrar(MatriculaId, ConceptoId, PeriodoMes)
    WHERE PeriodoMes IS NOT NULL AND Anulada = 0;
GO
CREATE TABLE dbo.Pagos (
    PagoId BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT PK_Pagos PRIMARY KEY,
    MatriculaId BIGINT NOT NULL,
    NumeroRecibo NVARCHAR(40) NOT NULL CONSTRAINT UQ_Pagos_Recibo UNIQUE,
    FechaPago DATETIME2(0) NOT NULL CONSTRAINT DF_Pagos_Fecha DEFAULT (SYSUTCDATETIME()),
    MontoTotal DECIMAL(12,2) NOT NULL,
    MetodoPago NVARCHAR(30) NOT NULL,
    Referencia NVARCHAR(100) NULL,
    RegistradoPorUsuarioId INT NOT NULL,
    Anulado BIT NOT NULL CONSTRAINT DF_Pagos_Anulado DEFAULT (0),
    Observaciones NVARCHAR(250) NULL,
    CONSTRAINT CK_Pagos_Monto CHECK (MontoTotal > 0),
    CONSTRAINT CK_Pagos_Metodo CHECK (MetodoPago IN (N'EFECTIVO', N'TRANSFERENCIA', N'TARJETA', N'DEPOSITO', N'OTRO')),
    CONSTRAINT FK_Pagos_Matricula FOREIGN KEY (MatriculaId) REFERENCES dbo.Matriculas(MatriculaId),
    CONSTRAINT FK_Pagos_Usuario FOREIGN KEY (RegistradoPorUsuarioId) REFERENCES dbo.Usuarios(UsuarioId),
    CONSTRAINT UQ_Pagos_IdMatricula UNIQUE (PagoId, MatriculaId)
);
GO
-- La matricula duplicada permite garantizar mediante FKs que el pago y el cargo son del mismo estudiante/matricula.
ALTER TABLE dbo.CuentasPorCobrar ADD CONSTRAINT UQ_Cuentas_IdMatricula UNIQUE (CuentaId, MatriculaId);
GO
CREATE TABLE dbo.DetallePagos (
    DetallePagoId BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT PK_DetallePagos PRIMARY KEY,
    PagoId BIGINT NOT NULL,
    CuentaId BIGINT NOT NULL,
    MatriculaId BIGINT NOT NULL,
    MontoAplicado DECIMAL(12,2) NOT NULL,
    CONSTRAINT CK_DetallePagos_Monto CHECK (MontoAplicado > 0),
    CONSTRAINT UQ_DetallePagos_PagoCuenta UNIQUE (PagoId, CuentaId),
    CONSTRAINT FK_DetallePagos_Pago FOREIGN KEY (PagoId, MatriculaId) REFERENCES dbo.Pagos(PagoId, MatriculaId),
    CONSTRAINT FK_DetallePagos_Cuenta FOREIGN KEY (CuentaId, MatriculaId) REFERENCES dbo.CuentasPorCobrar(CuentaId, MatriculaId)
);
GO

-- 4. EXAMENES Y ALERTAS
CREATE TABLE dbo.PeriodosExamenes (
    PeriodoExamenId INT IDENTITY(1,1) NOT NULL CONSTRAINT PK_PeriodosExamenes PRIMARY KEY,
    ParcialId INT NOT NULL,
    Nombre NVARCHAR(100) NOT NULL,
    FechaInicio DATE NOT NULL,
    FechaFin DATE NOT NULL,
    Activo BIT NOT NULL CONSTRAINT DF_PeriodosExamenes_Activo DEFAULT (1),
    CONSTRAINT CK_PeriodosExamenes_Fechas CHECK (FechaFin >= FechaInicio),
    CONSTRAINT FK_PeriodosExamenes_Parcial FOREIGN KEY (ParcialId) REFERENCES dbo.Parciales(ParcialId)
);
GO
CREATE TABLE dbo.AlertasFinancieras (
    AlertaId BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT PK_Alertas PRIMARY KEY,
    MatriculaId BIGINT NOT NULL,
    PeriodoExamenId INT NOT NULL,
    FechaGeneracion DATETIME2(0) NOT NULL CONSTRAINT DF_Alertas_Fecha DEFAULT (SYSUTCDATETIME()),
    SaldoVencidoAlGenerar DECIMAL(12,2) NOT NULL,
    Estado NVARCHAR(20) NOT NULL CONSTRAINT DF_Alertas_Estado DEFAULT (N'PENDIENTE'),
    Observaciones NVARCHAR(300) NULL,
    RevisadaPorUsuarioId INT NULL,
    FechaRevision DATETIME2(0) NULL,
    CONSTRAINT CK_Alertas_Saldo CHECK (SaldoVencidoAlGenerar >= 0),
    CONSTRAINT CK_Alertas_Estado CHECK (Estado IN (N'PENDIENTE', N'REVISADA', N'RESUELTA')),
    CONSTRAINT UQ_Alertas_MatriculaPeriodo UNIQUE (MatriculaId, PeriodoExamenId),
    CONSTRAINT FK_Alertas_Matricula FOREIGN KEY (MatriculaId) REFERENCES dbo.Matriculas(MatriculaId),
    CONSTRAINT FK_Alertas_Periodo FOREIGN KEY (PeriodoExamenId) REFERENCES dbo.PeriodosExamenes(PeriodoExamenId),
    CONSTRAINT FK_Alertas_Usuario FOREIGN KEY (RevisadaPorUsuarioId) REFERENCES dbo.Usuarios(UsuarioId)
);
GO

-- 5. INDICES PARA CONSULTAS HABITUALES
CREATE INDEX IX_Secciones_Anio ON dbo.Secciones(AnioAcademicoId);
CREATE INDEX IX_Matriculas_Seccion ON dbo.Matriculas(SeccionId);
CREATE INDEX IX_Asignaciones_Docente ON dbo.AsignacionesDocentes(DocenteId);
CREATE INDEX IX_Calificaciones_Asignacion ON dbo.Calificaciones(AsignacionId, ParcialId);
CREATE INDEX IX_Asistencias_Fecha ON dbo.Asistencias(Fecha, AsignacionId);
CREATE INDEX IX_Cuentas_MatriculaVencimiento ON dbo.CuentasPorCobrar(MatriculaId, FechaVencimiento) INCLUDE (Monto, Anulada, ConceptoId);
CREATE INDEX IX_Pagos_Matricula ON dbo.Pagos(MatriculaId, FechaPago);
CREATE INDEX IX_DetallePagos_Cuenta ON dbo.DetallePagos(CuentaId) INCLUDE (MontoAplicado, PagoId);
CREATE INDEX IX_PeriodosExamenes_Fechas ON dbo.PeriodosExamenes(FechaInicio, FechaFin);
GO

-- 6. VISTA DE SALDOS: pagos anulados no reducen la deuda
CREATE VIEW dbo.vw_EstadoCuenta AS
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
CREATE VIEW dbo.vw_AlertasExamenHoy AS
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

-- 8. CARGA BASICA DE ROLES Y CONCEPTO
IF NOT EXISTS (SELECT 1 FROM dbo.Roles WHERE Nombre = N'ADMINISTRADOR')
    INSERT INTO dbo.Roles(Nombre, Descripcion) VALUES (N'ADMINISTRADOR', N'Acceso general');
IF NOT EXISTS (SELECT 1 FROM dbo.Roles WHERE Nombre = N'DOCENTE')
    INSERT INTO dbo.Roles(Nombre, Descripcion) VALUES (N'DOCENTE', N'Gestion academica');
IF NOT EXISTS (SELECT 1 FROM dbo.Roles WHERE Nombre = N'TESORERIA')
    INSERT INTO dbo.Roles(Nombre, Descripcion) VALUES (N'TESORERIA', N'Cobros y estados de cuenta');
IF NOT EXISTS (SELECT 1 FROM dbo.Roles WHERE Nombre = N'DIRECTOR')
    INSERT INTO dbo.Roles(Nombre, Descripcion) VALUES (N'DIRECTOR', N'Consulta de indicadores y reportes academicos');
IF NOT EXISTS (SELECT 1 FROM dbo.Roles WHERE Nombre = N'SECRETARIA')
    INSERT INTO dbo.Roles(Nombre, Descripcion) VALUES (N'SECRETARIA', N'Registro de estudiantes y matriculas');
IF NOT EXISTS (SELECT 1 FROM dbo.Roles WHERE Nombre = N'ESTUDIANTE')
    INSERT INTO dbo.Roles(Nombre, Descripcion) VALUES (N'ESTUDIANTE', N'Consulta de notas, asistencia y saldo propio');
IF NOT EXISTS (SELECT 1 FROM dbo.ConceptosCobro WHERE Nombre = N'COLEGIATURA')
    INSERT INTO dbo.ConceptosCobro(Nombre, EsMensualidad) VALUES (N'COLEGIATURA', 1);
IF NOT EXISTS (SELECT 1 FROM dbo.ConceptosCobro WHERE Nombre = N'MATRICULA')
    INSERT INTO dbo.ConceptosCobro(Nombre, EsMensualidad) VALUES (N'MATRICULA', 0);
GO

-- 9. PROCEDIMIENTO DE REGISTRO DE PAGO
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

-- 10. VISTAS DE CONSULTA PARA PANEL Y REPORTES
CREATE VIEW dbo.vw_EstudiantesMatriculados AS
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

CREATE VIEW dbo.vw_ReporteCalificaciones AS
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

CREATE VIEW dbo.vw_ResumenPagos AS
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

-- 12. VERIFICACION DEL ESQUEMA
-- Tablas, vistas y roles instalados
SELECT Nombre FROM dbo.Roles ORDER BY Nombre;
SELECT Nombre, EsMensualidad FROM dbo.ConceptosCobro ORDER BY Nombre;
SELECT name AS Tabla FROM sys.tables ORDER BY name;
SELECT name AS Vista FROM sys.views ORDER BY name;
SELECT name AS Procedimiento FROM sys.procedures ORDER BY name;
GO

/* NOTAS IMPORTANTES:
 1) Registrar pagos llamando sp_RegistrarPagoColegiatura. Evitar INSERT directos desde Java
    sobre Pagos y DetallePagos; el procedimiento valida saldo y aplica pago atomico.
 2) Triggers validan la correspondencia de secciones/ano para notas y asistencia.
    En Java tambien validar existencia de docentes, permisos y fechas.
 3) Las alertas de vw_AlertasExamenHoy se calculan en tiempo de consulta; la tabla
    AlertasFinancieras conserva historiales solo cuando la aplicacion los inserte.
 4) Azure SQL generalmente usa UTC para GETDATE(). Para reglas con calendario de Honduras,
    las vistas deben tomar fecha local: CONVERT(date, SYSUTCDATETIME() AT TIME ZONE 'UTC'
    AT TIME ZONE 'Central America Standard Time') o usar fecha proporcionada desde Java.
 5) No guarde contrasenas en texto plano. Usuarios.PasswordHash contiene hashes
    BCrypt/Argon2 creados y verificados desde Java Spring Security.
 6) Las credenciales y secretos se almacenan en configuracion segura, nunca en SQL.
*/
