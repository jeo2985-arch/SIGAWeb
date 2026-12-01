package com.siga.web.controller;

import com.siga.web.service.Access;
import java.util.ArrayList;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class DirectorPanelController {
    private final JdbcTemplate jdbc;
    private final Access access;

    public DirectorPanelController(JdbcTemplate jdbc, Access access) {
        this.jdbc = jdbc;
        this.access = access;
    }

    @GetMapping("/direccion")
    public String panel(Authentication auth, Model model,
                        @RequestParam(required = false) Integer anioId) {
        access.require(auth, "DIRECTOR", "ADMINISTRADOR");
        model.addAttribute("anios", jdbc.queryForList(
            "SELECT AnioAcademicoId, Nombre FROM dbo.AniosAcademicos ORDER BY Nombre DESC"));
        model.addAttribute("anioId", anioId);
        model.addAttribute("nombreUsuario", auth.getName());
        model.addAttribute("navRoles", access.roles(auth));

        // Matrículas activas, sin contar dos veces al mismo estudiante.
        String yearFilter = anioId == null ? "" : " AND s.AnioAcademicoId = ?";
        List<Object> yearArgs = new ArrayList<>();
        if (anioId != null) yearArgs.add(anioId);
        String joins = " FROM dbo.Matriculas ma JOIN dbo.Secciones s ON s.SeccionId=ma.SeccionId";
        model.addAttribute("matriculados", jdbc.queryForObject(
            "SELECT COUNT(DISTINCT ma.EstudianteId)" + joins +
            " WHERE ma.Estado=N'ACTIVA'" + yearFilter,
            Integer.class, yearArgs.toArray()));
        model.addAttribute("docentes", jdbc.queryForObject(
            "SELECT COUNT(*) FROM dbo.Docentes", Integer.class));
        model.addAttribute("secciones", jdbc.queryForObject(
            "SELECT COUNT(DISTINCT ma.SeccionId)" + joins +
            " WHERE ma.Estado=N'ACTIVA'" + yearFilter,
            Integer.class, yearArgs.toArray()));

        // AVG por alumno y asignatura; sin notas todavía = sin evaluación.
        // El conteo representa alumnos con alguna asignatura bajo 70, no notas individuales.
        String calificaciones = """
            WITH Promedios AS (
                SELECT ma.EstudianteId, ma.MatriculaId, ad.AsignaturaId,
                       CAST(AVG(CAST(n.Nota AS DECIMAL(10,2))) AS DECIMAL(7,2)) AS Promedio
                FROM dbo.Calificaciones n
                JOIN dbo.Matriculas ma ON ma.MatriculaId=n.MatriculaId
                JOIN dbo.Secciones s ON s.SeccionId=ma.SeccionId
                JOIN dbo.AsignacionesDocentes ad ON ad.AsignacionId=n.AsignacionId
                                              AND ad.SeccionId=ma.SeccionId
                WHERE ma.Estado=N'ACTIVA'
            """ + yearFilter + """
                GROUP BY ma.EstudianteId, ma.MatriculaId, ad.AsignaturaId
            )
            SELECT COUNT(DISTINCT CASE WHEN Promedio < 70 THEN EstudianteId END) AS Reprobados,
                   CAST(AVG(Promedio) AS DECIMAL(7,2)) AS PromedioInstitucional
            FROM Promedios
            """;
        var indicadores = jdbc.queryForMap(calificaciones, yearArgs.toArray());
        model.addAttribute("reprobados", indicadores.get("Reprobados"));
        model.addAttribute("promedio", indicadores.get("PromedioInstitucional"));

        String porSeccion = """
            SELECT y.Nombre AS Anio, c.Nombre AS Curso, s.Nombre AS Seccion,
                   s.Jornada, COUNT(DISTINCT ma.EstudianteId) AS Matriculados
            FROM dbo.Matriculas ma
            JOIN dbo.Secciones s ON s.SeccionId=ma.SeccionId
            JOIN dbo.Cursos c ON c.CursoId=s.CursoId
            JOIN dbo.AniosAcademicos y ON y.AnioAcademicoId=s.AnioAcademicoId
            WHERE ma.Estado=N'ACTIVA'
            """ + yearFilter + """
            GROUP BY y.Nombre,c.Nombre,s.Nombre,s.Jornada
            ORDER BY y.Nombre DESC,c.Nombre,s.Nombre,s.Jornada
            """;
        model.addAttribute("filas", jdbc.queryForList(porSeccion, yearArgs.toArray()));
        return "direccion-panel";
    }
}
