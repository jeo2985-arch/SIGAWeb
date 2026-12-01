-- SIGAWeb: complemento. Ejecutar en SIGA_DB tras copia de seguridad.
-- Idempotente: no elimina ni modifica tablas existentes.
IF OBJECT_ID('dbo.ConfiguracionInstitucional','U') IS NULL
CREATE TABLE dbo.ConfiguracionInstitucional(
 ConfiguracionId INT NOT NULL PRIMARY KEY CHECK (ConfiguracionId=1),
 Nombre NVARCHAR(200) NOT NULL, Codigo NVARCHAR(80) NULL,
 Direccion NVARCHAR(350) NULL, Telefono NVARCHAR(50) NULL,
 Correo NVARCHAR(150) NULL, Director NVARCHAR(150) NULL,
 Secretaria NVARCHAR(150) NULL, LogoBase64 NVARCHAR(MAX) NULL,
 ActualizadoEn DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME()
);
GO
IF NOT EXISTS(SELECT 1 FROM dbo.ConfiguracionInstitucional WHERE ConfiguracionId=1)
 INSERT INTO dbo.ConfiguracionInstitucional(ConfiguracionId,Nombre)
 VALUES(1,N'Instituto Gubernamental Técnico José Castro López');
GO
IF OBJECT_ID('dbo.DocumentosInstitucionales','U') IS NULL
CREATE TABLE dbo.DocumentosInstitucionales(
 DocumentoId BIGINT IDENTITY PRIMARY KEY,
 EstudianteId INT NOT NULL REFERENCES dbo.Estudiantes(EstudianteId),
 Tipo NVARCHAR(40) NOT NULL CHECK(Tipo IN(N'ACTA_CONDUCTA',N'CONSTANCIA_ESTUDIOS',N'CONSTANCIA_MATRICULA',N'ACTA_COMPROMISO',N'CERTIFICACION')),
 Titulo NVARCHAR(200) NOT NULL, Contenido NVARCHAR(MAX) NOT NULL,
 Fecha DATE NOT NULL DEFAULT CONVERT(DATE,GETDATE()),
 EmitidoPor INT NOT NULL REFERENCES dbo.Usuarios(UsuarioId),
 CreadoEn DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME()
);
GO
IF OBJECT_ID('dbo.HistorialAcademico','U') IS NULL
CREATE TABLE dbo.HistorialAcademico(
 HistorialId BIGINT IDENTITY PRIMARY KEY,
 EstudianteId INT NOT NULL REFERENCES dbo.Estudiantes(EstudianteId),
 Anio NVARCHAR(30) NOT NULL, Curso NVARCHAR(150) NOT NULL,
 Asignatura NVARCHAR(150) NOT NULL, Nota DECIMAL(5,2) NOT NULL CHECK(Nota BETWEEN 0 AND 100),
 RegistradoPor INT NOT NULL REFERENCES dbo.Usuarios(UsuarioId),
 CreadoEn DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
 CONSTRAINT UQ_HistorialAcademico UNIQUE(EstudianteId,Anio,Curso,Asignatura)
);
GO
IF OBJECT_ID('dbo.ActividadesEvaluacion','U') IS NULL
CREATE TABLE dbo.ActividadesEvaluacion(
 ActividadId BIGINT IDENTITY PRIMARY KEY,
 AsignacionId BIGINT NOT NULL REFERENCES dbo.AsignacionesDocentes(AsignacionId),
 ParcialId INT NOT NULL REFERENCES dbo.Parciales(ParcialId),
 Nombre NVARCHAR(120) NOT NULL,
 ValorMaximo DECIMAL(5,2) NOT NULL CHECK(ValorMaximo>0 AND ValorMaximo<=100),
 CreadoPor INT NOT NULL REFERENCES dbo.Usuarios(UsuarioId),
 CreadoEn DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
 CONSTRAINT UQ_Actividad UNIQUE(AsignacionId,ParcialId,Nombre)
);
GO
IF OBJECT_ID('dbo.NotasActividades','U') IS NULL
CREATE TABLE dbo.NotasActividades(
 NotaActividadId BIGINT IDENTITY PRIMARY KEY,
 ActividadId BIGINT NOT NULL REFERENCES dbo.ActividadesEvaluacion(ActividadId),
 MatriculaId BIGINT NOT NULL REFERENCES dbo.Matriculas(MatriculaId),
 Nota DECIMAL(5,2) NOT NULL CHECK(Nota>=0),
 ActualizadaPor INT NOT NULL REFERENCES dbo.Usuarios(UsuarioId),
 ActualizadaEn DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
 CONSTRAINT UQ_NotaActividad UNIQUE(ActividadId,MatriculaId)
);
GO
IF OBJECT_ID('dbo.AvisosInstitucionales','U') IS NULL
CREATE TABLE dbo.AvisosInstitucionales(
 AvisoId BIGINT IDENTITY PRIMARY KEY,
 Titulo NVARCHAR(180) NOT NULL,
 Mensaje NVARCHAR(2000) NOT NULL,
 Destino NVARCHAR(30) NOT NULL CHECK(Destino IN (N'TODOS',N'ESTUDIANTE',N'DOCENTE',N'ENCARGADO')),
 PublicadoPor INT NOT NULL REFERENCES dbo.Usuarios(UsuarioId),
 PublicadoEn DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
 Activo BIT NOT NULL DEFAULT 1
);
GO
IF OBJECT_ID('dbo.EncargadosEstudiantes','U') IS NULL
CREATE TABLE dbo.EncargadosEstudiantes(
 UsuarioId INT NOT NULL REFERENCES dbo.Usuarios(UsuarioId),
 EstudianteId INT NOT NULL REFERENCES dbo.Estudiantes(EstudianteId),
 AutorizadoPor INT NOT NULL REFERENCES dbo.Usuarios(UsuarioId),
 CreadoEn DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
 CONSTRAINT PK_EncargadosEstudiantes PRIMARY KEY(UsuarioId,EstudianteId)
);
GO
IF OBJECT_ID('dbo.SolicitudesDocumentos','U') IS NULL
CREATE TABLE dbo.SolicitudesDocumentos(
 SolicitudId BIGINT IDENTITY PRIMARY KEY,
 EstudianteId INT NOT NULL REFERENCES dbo.Estudiantes(EstudianteId),
 Tipo NVARCHAR(50) NOT NULL,
 Estado NVARCHAR(20) NOT NULL DEFAULT N'PENDIENTE' CHECK(Estado IN (N'PENDIENTE',N'EN_PROCESO',N'ENTREGADO',N'RECHAZADO')),
 SolicitadoEn DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
 Observacion NVARCHAR(350) NULL
);
GO
IF OBJECT_ID('dbo.HorariosDocentes','U') IS NULL
CREATE TABLE dbo.HorariosDocentes(
 HorarioId BIGINT IDENTITY PRIMARY KEY,
 AsignacionId BIGINT NOT NULL REFERENCES dbo.AsignacionesDocentes(AsignacionId),
 Dia TINYINT NOT NULL CHECK(Dia BETWEEN 1 AND 7),
 Inicio TIME(0) NOT NULL, Fin TIME(0) NOT NULL,
 CONSTRAINT CK_Horario_Horas CHECK(Fin>Inicio),
 CONSTRAINT UQ_Horario UNIQUE(AsignacionId,Dia,Inicio)
);
GO
IF OBJECT_ID('dbo.BitacoraSIGA','U') IS NULL
CREATE TABLE dbo.BitacoraSIGA(
 BitacoraId BIGINT IDENTITY PRIMARY KEY,
 Tabla NVARCHAR(80) NOT NULL, RegistroId NVARCHAR(80) NOT NULL,
 Accion NVARCHAR(30) NOT NULL, Detalle NVARCHAR(1000) NULL,
 UsuarioId INT NOT NULL REFERENCES dbo.Usuarios(UsuarioId),
 Fecha DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME()
);
GO
-- Nota: las tablas nuevas no alteran las reglas de calificaciones vigentes.
