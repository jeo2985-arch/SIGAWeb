package com.siga.web.controller;

import com.siga.web.service.Access;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** Boletas administrativas: consulta, selección de estudiantes e impresión. */
@Controller
@RequestMapping("/reportes/boletas")
public class BoletasPorSeccionController {
    private final JdbcTemplate db;
    private final Access access;

    public BoletasPorSeccionController(JdbcTemplate db, Access access) {
        this.db = db;
        this.access = access;
    }

    private void comprobarPermiso(Authentication auth) {
        access.require(auth, "ADMINISTRADOR", "DIRECTOR", "SECRETARIA");
    }

    /** Los combos leen el catálogo real de Azure SQL. */
    @GetMapping
    public String buscar(Authentication auth, Model model,
            @RequestParam(required = false) Integer anioId,
            @RequestParam(required = false) Integer cursoId,
            @RequestParam(required = false) Integer seccionId,
            @RequestParam(required = false) String jornada) {
        comprobarPermiso(auth);
        model.addAttribute("anios", db.queryForList("""
                SELECT AnioAcademicoId, Nombre FROM dbo.AniosAcademicos
                ORDER BY Nombre DESC
                """));
        model.addAttribute("cursos", db.queryForList("""
                SELECT CursoId, Nombre FROM dbo.Cursos ORDER BY Nombre
                """));
        model.addAttribute("secciones", db.queryForList("""
                SELECT SeccionId, AnioAcademicoId, CursoId, Nombre, Jornada
                FROM dbo.Secciones ORDER BY Nombre, Jornada
                """));
        model.addAttribute("anioId", anioId);
        model.addAttribute("cursoId", cursoId);
        model.addAttribute("seccionId", seccionId);
        model.addAttribute("jornada", jornada);
        model.addAttribute("consultado", false);

        // Exigimos los 4 filtros para no mostrar expedientes de otras secciones por error.
        if (anioId != null && cursoId != null && seccionId != null
                && jornada != null && !jornada.isBlank()) {
            Integer existe = db.queryForObject("""
                    SELECT COUNT(*) FROM dbo.Secciones
                    WHERE SeccionId=? AND AnioAcademicoId=? AND CursoId=? AND Jornada=?
                    """, Integer.class, seccionId, anioId, cursoId, jornada);
            if (existe == null || existe == 0) {
                model.addAttribute("error", "La sección no pertenece al curso, año y jornada seleccionados.");
            } else {
                List<Map<String,Object>> alumnos = db.queryForList("""
                        SELECT m.MatriculaId, e.CodigoEstudiante AS Codigo,
                               CONCAT(e.Apellidos, ' ', e.Nombres) AS Estudiante,
                               e.Identidad, m.Estado
                        FROM dbo.Matriculas m
                        JOIN dbo.Estudiantes e ON e.EstudianteId=m.EstudianteId
                        WHERE m.SeccionId=? AND m.Estado IN (N'ACTIVA', N'FINALIZADA')
                        ORDER BY e.Apellidos, e.Nombres, e.CodigoEstudiante
                        """, seccionId);
                model.addAttribute("alumnos", alumnos);
                model.addAttribute("total", alumnos.size());
                model.addAttribute("consultado", true);
            }
        }
        return "boletas-buscar";
    }

    /** Boleta imprimible de la matrícula identificada, sin exponer otros estudiantes. */
    @GetMapping("/{matriculaId}")
    public String boleta(Authentication auth, Model model, @PathVariable long matriculaId) {
        comprobarPermiso(auth);
        List<Map<String,Object>> datos = db.queryForList("""
                SELECT m.MatriculaId, e.CodigoEstudiante AS Codigo,
                       e.Identidad, CONCAT(e.Nombres, ' ', e.Apellidos) AS Estudiante,
                       c.Nombre AS Curso, s.Nombre AS Seccion, s.Jornada,
                       a.Nombre AS Anio, s.SeccionId, s.CursoId, a.AnioAcademicoId
                FROM dbo.Matriculas m
                JOIN dbo.Estudiantes e ON e.EstudianteId=m.EstudianteId
                JOIN dbo.Secciones s ON s.SeccionId=m.SeccionId
                JOIN dbo.Cursos c ON c.CursoId=s.CursoId
                JOIN dbo.AniosAcademicos a ON a.AnioAcademicoId=s.AnioAcademicoId
                WHERE m.MatriculaId=? AND m.Estado IN (N'ACTIVA', N'FINALIZADA')
                """, matriculaId);
        if (datos.isEmpty()) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.NOT_FOUND, "Matrícula no encontrada");
        }
        Map<String,Object> ficha = datos.get(0);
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
                """, matriculaId, ficha.get("AnioAcademicoId"), ficha.get("SeccionId")));
        model.addAttribute("promedioGeneral", db.queryForObject("""
                SELECT CAST(AVG(CAST(cal.Nota AS DECIMAL(10,2))) AS DECIMAL(5,2))
                FROM dbo.Calificaciones cal
                JOIN dbo.AsignacionesDocentes ad ON ad.AsignacionId=cal.AsignacionId
                JOIN dbo.Parciales p ON p.ParcialId=cal.ParcialId
                WHERE cal.MatriculaId=? AND ad.SeccionId=? AND p.AnioAcademicoId=?
                """, java.math.BigDecimal.class, matriculaId,
                ficha.get("SeccionId"), ficha.get("AnioAcademicoId")));
        return "boleta-imprimir";
    }

    /** Genera una boleta independiente por estudiante de la sección seleccionada. */
    @GetMapping("/imprimir-todas")
    public String imprimirTodas(Authentication auth, Model model,
            @RequestParam Integer anioId, @RequestParam Integer cursoId,
            @RequestParam Integer seccionId, @RequestParam String jornada) {
        comprobarPermiso(auth);
        Integer valido = db.queryForObject("""
                SELECT COUNT(*) FROM dbo.Secciones
                WHERE SeccionId=? AND AnioAcademicoId=? AND CursoId=? AND Jornada=?
                """, Integer.class, seccionId, anioId, cursoId, jornada);
        if (valido == null || valido == 0) {
            throw new org.springframework.web.server.ResponseStatusException(
                org.springframework.http.HttpStatus.BAD_REQUEST,"Filtros de sección inválidos");
        }
        var estudiantes = db.queryForList("""
                SELECT m.MatriculaId, e.CodigoEstudiante AS Codigo, e.Identidad,
                    CONCAT(e.Nombres, ' ', e.Apellidos) AS Estudiante,
                    c.Nombre AS Curso, s.Nombre AS Seccion, s.Jornada,
                    a.Nombre AS Anio, s.SeccionId, s.CursoId, a.AnioAcademicoId
                FROM dbo.Matriculas m
                JOIN dbo.Estudiantes e ON e.EstudianteId=m.EstudianteId
                JOIN dbo.Secciones s ON s.SeccionId=m.SeccionId
                JOIN dbo.Cursos c ON c.CursoId=s.CursoId
                JOIN dbo.AniosAcademicos a ON a.AnioAcademicoId=s.AnioAcademicoId
                WHERE m.SeccionId=? AND m.Estado IN (N'ACTIVA', N'FINALIZADA')
                ORDER BY e.Apellidos, e.Nombres
                """,seccionId);
        var boletas = new java.util.ArrayList<java.util.Map<String,Object>>();
        for (var ficha : estudiantes) {
            var registro = new java.util.LinkedHashMap<String,Object>();
            registro.put("ficha", ficha);
            registro.put("notas", notasDeMatricula((Number)ficha.get("MatriculaId"), anioId, seccionId));
            boletas.add(registro);
        }
        model.addAttribute("boletas",boletas);
        return "boletas-imprimir-todas";
    }

    private java.util.List<java.util.Map<String,Object>> notasDeMatricula(Number matriculaId,
            int anioId, int seccionId) {
        return db.queryForList("""
                SELECT asi.Codigo AS CodigoAsignatura, asi.Nombre AS Asignatura,
                    MAX(CASE WHEN p.Numero=1 THEN cal.Nota END) AS P1,
                    MAX(CASE WHEN p.Numero=2 THEN cal.Nota END) AS P2,
                    MAX(CASE WHEN p.Numero=3 THEN cal.Nota END) AS P3,
                    MAX(CASE WHEN p.Numero=4 THEN cal.Nota END) AS P4,
                    CAST(AVG(CAST(cal.Nota AS DECIMAL(10,2))) AS DECIMAL(5,2)) AS Promedio,
                    COUNT(cal.CalificacionId) AS ParcialesRegistrados
                FROM dbo.AsignacionesDocentes ad
                JOIN dbo.Asignaturas asi ON asi.AsignaturaId=ad.AsignaturaId
                LEFT JOIN dbo.Calificaciones cal ON cal.AsignacionId=ad.AsignacionId
                    AND cal.MatriculaId=? AND cal.ParcialId IN
                    (SELECT ParcialId FROM dbo.Parciales WHERE AnioAcademicoId=?)
                LEFT JOIN dbo.Parciales p ON p.ParcialId=cal.ParcialId
                WHERE ad.SeccionId=?
                GROUP BY asi.Codigo,asi.Nombre ORDER BY asi.Nombre
                """,matriculaId,anioId,seccionId);
    }
}
