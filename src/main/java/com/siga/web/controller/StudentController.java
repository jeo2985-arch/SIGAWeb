package com.siga.web.controller;

import com.siga.web.service.Access;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
@RequestMapping("/portal")
public class StudentController {
    private final JdbcTemplate db; private final Access access;
    public StudentController(JdbcTemplate db,Access access){this.db=db;this.access=access;}
    private void cargar(Authentication auth,Model model){
        access.require(auth,"ESTUDIANTE");
        int uid=access.userId(auth);
        var ficha=db.queryForList("""
            SELECT CodigoEstudiante,Identidad,Nombres,Apellidos,FechaNacimiento,
                NombreResponsable,TelefonoResponsable
            FROM dbo.Estudiantes WHERE UsuarioId=?
            """,uid);
        model.addAttribute("ficha",ficha.isEmpty()?null:ficha.get(0));
        model.addAttribute("matriculas",db.queryForList("""
            SELECT m.MatriculaId,s.Nombre Seccion,c.Nombre Curso,aa.Nombre Anio,m.Estado
            FROM dbo.Estudiantes e JOIN dbo.Matriculas m ON m.EstudianteId=e.EstudianteId
            JOIN dbo.Secciones s ON s.SeccionId=m.SeccionId JOIN dbo.Cursos c ON c.CursoId=s.CursoId
            JOIN dbo.AniosAcademicos aa ON aa.AnioAcademicoId=s.AnioAcademicoId WHERE e.UsuarioId=?
            ORDER BY aa.Nombre DESC
            """,uid));
        model.addAttribute("notas",db.queryForList("""
            SELECT a.Nombre Asignatura,p.Nombre Parcial,c.Nota
            FROM dbo.Estudiantes e JOIN dbo.Matriculas m ON m.EstudianteId=e.EstudianteId
            JOIN dbo.Calificaciones c ON c.MatriculaId=m.MatriculaId
            JOIN dbo.AsignacionesDocentes ad ON ad.AsignacionId=c.AsignacionId
            JOIN dbo.Asignaturas a ON a.AsignaturaId=ad.AsignaturaId
            JOIN dbo.Parciales p ON p.ParcialId=c.ParcialId
            WHERE e.UsuarioId=? ORDER BY a.Nombre,p.Numero
            """,uid));
        model.addAttribute("promedios",db.queryForList("""
            SELECT a.Nombre Asignatura,CAST(AVG(CAST(c.Nota AS DECIMAL(10,2))) AS DECIMAL(5,2)) Promedio
            FROM dbo.Estudiantes e JOIN dbo.Matriculas m ON m.EstudianteId=e.EstudianteId
            JOIN dbo.Calificaciones c ON c.MatriculaId=m.MatriculaId
            JOIN dbo.AsignacionesDocentes ad ON ad.AsignacionId=c.AsignacionId
            JOIN dbo.Asignaturas a ON a.AsignaturaId=ad.AsignaturaId
            WHERE e.UsuarioId=? GROUP BY a.Nombre ORDER BY a.Nombre
            """,uid));
        model.addAttribute("asistencias",db.queryForList("""
            SELECT x.Fecha,x.Estado,x.Observacion,a.Nombre Asignatura
            FROM dbo.Estudiantes e JOIN dbo.Matriculas m ON m.EstudianteId=e.EstudianteId
            JOIN dbo.Asistencias x ON x.MatriculaId=m.MatriculaId
            JOIN dbo.AsignacionesDocentes ad ON ad.AsignacionId=x.AsignacionId
            JOIN dbo.Asignaturas a ON a.AsignaturaId=ad.AsignaturaId
            WHERE e.UsuarioId=? ORDER BY x.Fecha DESC
            """,uid));
        model.addAttribute("saldos",db.queryForList("""
            SELECT ec.* FROM dbo.vw_EstadoCuenta ec
            JOIN dbo.Matriculas m ON m.MatriculaId=ec.MatriculaId
            JOIN dbo.Estudiantes e ON e.EstudianteId=m.EstudianteId
            WHERE e.UsuarioId=? ORDER BY ec.FechaVencimiento DESC
            """,uid));
        model.addAttribute("alertas",db.queryForList("""
            SELECT al.* FROM dbo.vw_AlertasExamenHoy al
            JOIN dbo.Matriculas m ON m.MatriculaId=al.MatriculaId
            JOIN dbo.Estudiantes e ON e.EstudianteId=m.EstudianteId WHERE e.UsuarioId=?
            """,uid));
    }
    @GetMapping public String inicio(Authentication auth,Model m){cargar(auth,m);return "portal";}
    /**
     * Boleta del alumno conectado. Se filtra por UsuarioId y no se aceptan
     * MatriculaId arbitrarios: solo la matrícula propia, verificada en SQL.
     * Si hay varios años, la pantalla permite elegir entre los suyos.
     */
    @GetMapping("/boleta")
    public String boleta(Authentication auth, Model model,
                         @RequestParam(required = false) Long matriculaId) {
        access.require(auth, "ESTUDIANTE");
        int usuarioId = access.userId(auth);

        var propias = db.queryForList("""
            SELECT m.MatriculaId, e.CodigoEstudiante AS Codigo,
                   e.Identidad, CONCAT(e.Nombres, ' ', e.Apellidos) AS Estudiante,
                   c.Nombre AS Curso, s.Nombre AS Seccion, s.Jornada,
                   aa.Nombre AS Anio, s.SeccionId, s.CursoId, aa.AnioAcademicoId
            FROM dbo.Estudiantes e
            INNER JOIN dbo.Matriculas m ON m.EstudianteId=e.EstudianteId
            INNER JOIN dbo.Secciones s ON s.SeccionId=m.SeccionId
            INNER JOIN dbo.Cursos c ON c.CursoId=s.CursoId
            INNER JOIN dbo.AniosAcademicos aa ON aa.AnioAcademicoId=s.AnioAcademicoId
            WHERE e.UsuarioId=? AND m.Estado IN (N'ACTIVA', N'FINALIZADA')
            ORDER BY aa.Nombre DESC, m.MatriculaId DESC
            """, usuarioId);
        model.addAttribute("matriculasDisponibles", propias);
        if (propias.isEmpty()) {
            model.addAttribute("ficha", null);
            model.addAttribute("notas", java.util.List.of());
            model.addAttribute("promedioGeneral", null);
            return "portal-boleta";
        }

        // Selección comprobada exclusivamente contra las matrículas del usuario.
        java.util.Map<String, Object> ficha = propias.get(0);
        if (matriculaId != null) {
            ficha = propias.stream()
                .filter(row -> ((Number) row.get("MatriculaId")).longValue() == matriculaId)
                .findFirst()
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.NOT_FOUND,
                    "La matrícula no pertenece al estudiante autenticado"));
        }
        model.addAttribute("ficha", ficha);
        model.addAttribute("notas", db.queryForList("""
            SELECT asi.Codigo AS CodigoAsignatura, asi.Nombre AS Asignatura,
                   MAX(CASE WHEN p.Numero=1 THEN cal.Nota END) AS P1,
                   MAX(CASE WHEN p.Numero=2 THEN cal.Nota END) AS P2,
                   MAX(CASE WHEN p.Numero=3 THEN cal.Nota END) AS P3,
                   MAX(CASE WHEN p.Numero=4 THEN cal.Nota END) AS P4,
                   CAST(AVG(CAST(cal.Nota AS DECIMAL(10,2))) AS DECIMAL(5,2)) AS Promedio,
                   COUNT(cal.CalificacionId) AS ParcialesRegistrados
            FROM dbo.AsignacionesDocentes ad
            JOIN dbo.Asignaturas asi ON asi.AsignaturaId=ad.AsignaturaId
            LEFT JOIN dbo.Calificaciones cal
                ON cal.AsignacionId=ad.AsignacionId AND cal.MatriculaId=?
                AND cal.ParcialId IN (SELECT ParcialId FROM dbo.Parciales WHERE AnioAcademicoId=?)
            LEFT JOIN dbo.Parciales p ON p.ParcialId=cal.ParcialId
            WHERE ad.SeccionId=?
            GROUP BY asi.Codigo,asi.Nombre
            ORDER BY asi.Nombre
            """, ficha.get("MatriculaId"), ficha.get("AnioAcademicoId"), ficha.get("SeccionId")));

        model.addAttribute("promedioGeneral", db.queryForObject("""
            SELECT CAST(AVG(CAST(cal.Nota AS DECIMAL(10,2))) AS DECIMAL(5,2))
            FROM dbo.Calificaciones cal
            JOIN dbo.AsignacionesDocentes ad ON ad.AsignacionId=cal.AsignacionId
            JOIN dbo.Parciales p ON p.ParcialId=cal.ParcialId
            WHERE cal.MatriculaId=? AND ad.SeccionId=? AND p.AnioAcademicoId=?
            """, java.math.BigDecimal.class, ficha.get("MatriculaId"),
            ficha.get("SeccionId"), ficha.get("AnioAcademicoId")));
        return "portal-boleta";
    }
}
