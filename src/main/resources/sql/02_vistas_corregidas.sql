-- Ejecutar en SIGA_DB tras instalar el proyecto; conserva datos existentes.
-- Corrige la vista de matrículas con nombres y la vista de alertas para validar año académico.
CREATE OR ALTER VIEW dbo.vw_EstudiantesMatriculados AS
SELECT m.MatriculaId,m.EstudianteId,e.CodigoEstudiante,
 CONCAT(e.Nombres,N' ',e.Apellidos) AS Estudiante,
 m.SeccionId,s.Nombre AS Seccion,s.Jornada,c.Nombre AS Curso,a.Nombre AS AnioAcademico,
 m.FechaMatricula,m.Estado
FROM dbo.Matriculas m
JOIN dbo.Estudiantes e ON e.EstudianteId=m.EstudianteId
JOIN dbo.Secciones s ON s.SeccionId=m.SeccionId
JOIN dbo.Cursos c ON c.CursoId=s.CursoId
JOIN dbo.AniosAcademicos a ON a.AnioAcademicoId=s.AnioAcademicoId;
GO
CREATE OR ALTER VIEW dbo.vw_AlertasExamenHoy AS
SELECT m.MatriculaId,e.EstudianteId,e.CodigoEstudiante,
 CONCAT(e.Nombres,N' ',e.Apellidos) AS Estudiante,
 pe.PeriodoExamenId, pe.Nombre AS PeriodoExamen,
 COUNT(ec.CuentaId) AS MensualidadesVencidas,
 CAST(COALESCE(SUM(ec.SaldoPendiente),0) AS DECIMAL(14,2)) AS SaldoVencido,
 CASE WHEN COUNT(ec.CuentaId)>0 THEN N'ALERTA: SALDO VENCIDO' ELSE N'SIN DEUDA VENCIDA' END AS Alerta,
 N'PUEDE REALIZAR EXAMEN; NOTIFICAR A TESORERIA' AS Indicacion
FROM dbo.Matriculas m
JOIN dbo.Estudiantes e ON e.EstudianteId=m.EstudianteId
JOIN dbo.Secciones s ON s.SeccionId=m.SeccionId
JOIN dbo.Parciales p ON p.AnioAcademicoId=s.AnioAcademicoId
JOIN dbo.PeriodosExamenes pe ON pe.ParcialId=p.ParcialId
  AND pe.Activo=1 AND CAST(SYSDATETIMEOFFSET() AT TIME ZONE 'Central America Standard Time' AS DATE) BETWEEN pe.FechaInicio AND pe.FechaFin
LEFT JOIN dbo.vw_EstadoCuenta ec ON ec.MatriculaId=m.MatriculaId AND ec.SaldoPendiente>0
 AND ec.FechaVencimiento<CAST(SYSDATETIMEOFFSET() AT TIME ZONE 'Central America Standard Time' AS DATE)
 AND EXISTS(SELECT 1 FROM dbo.ConceptosCobro cc WHERE cc.ConceptoId=ec.ConceptoId AND cc.EsMensualidad=1)
WHERE m.Estado=N'ACTIVA'
GROUP BY m.MatriculaId,e.EstudianteId,e.CodigoEstudiante,e.Nombres,e.Apellidos,pe.PeriodoExamenId,pe.Nombre;
GO
