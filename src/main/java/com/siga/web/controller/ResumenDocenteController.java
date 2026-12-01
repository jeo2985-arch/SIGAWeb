package com.siga.web.controller;

import com.siga.web.service.Access;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
@RequestMapping("/docencia/resumen")
public class ResumenDocenteController {
    private final JdbcTemplate db; private final Access access;
    public ResumenDocenteController(JdbcTemplate db,Access access){this.db=db;this.access=access;}
    @GetMapping
    public String ver(Authentication auth,Model m,
          @RequestParam(required=false) Integer anioId,
          @RequestParam(required=false) Integer cursoId,
          @RequestParam(required=false) Integer seccionId){
        access.require(auth,"ADMINISTRADOR","DIRECTOR","DOCENTE");
        m.addAttribute("anios",db.queryForList("SELECT AnioAcademicoId,Nombre FROM dbo.AniosAcademicos ORDER BY Nombre DESC"));
        m.addAttribute("cursos",db.queryForList("SELECT CursoId,Nombre FROM dbo.Cursos ORDER BY Nombre"));
        m.addAttribute("secciones",db.queryForList("SELECT SeccionId,CursoId,AnioAcademicoId,Nombre,Jornada FROM dbo.Secciones ORDER BY Nombre"));
        var q=new StringBuilder("""
            SELECT a.AsignacionId, y.Nombre AS Anio,c.Nombre AS Curso,s.Nombre AS Seccion,
                   asi.Nombre AS Asignatura,
                   (SELECT COUNT(*) FROM dbo.Matriculas ma WHERE ma.SeccionId=a.SeccionId AND ma.Estado=N'ACTIVA') AS Matriculados,
                   (SELECT COUNT(*) FROM (
                        SELECT n.MatriculaId FROM dbo.Calificaciones n
                        JOIN dbo.Matriculas ma ON ma.MatriculaId=n.MatriculaId
                        WHERE n.AsignacionId=a.AsignacionId AND ma.Estado=N'ACTIVA'
                        GROUP BY n.MatriculaId HAVING AVG(n.Nota)<70
                   ) r) AS Reprobados
            FROM dbo.AsignacionesDocentes a
            JOIN dbo.Secciones s ON s.SeccionId=a.SeccionId
            JOIN dbo.Cursos c ON c.CursoId=s.CursoId
            JOIN dbo.AniosAcademicos y ON y.AnioAcademicoId=s.AnioAcademicoId
            JOIN dbo.Asignaturas asi ON asi.AsignaturaId=a.AsignaturaId
            JOIN dbo.Docentes d ON d.DocenteId=a.DocenteId
            WHERE 1=1
            """);
        var params=new ArrayList<Object>();
        if(access.has(auth,"DOCENTE")&&!access.has(auth,"ADMINISTRADOR","DIRECTOR")) {
            q.append(" AND d.UsuarioId=?");params.add(access.userId(auth));
        }
        if(anioId!=null){q.append(" AND s.AnioAcademicoId=?");params.add(anioId);}
        if(cursoId!=null){q.append(" AND s.CursoId=?");params.add(cursoId);}
        if(seccionId!=null){q.append(" AND s.SeccionId=?");params.add(seccionId);}
        q.append(" ORDER BY y.Nombre DESC,c.Nombre,s.Nombre,asi.Nombre");
        var filas=db.queryForList(q.toString(),params.toArray());
        m.addAttribute("filas",filas);
        m.addAttribute("totalClases",filas.size());
        m.addAttribute("totalReprobaciones",filas.stream()
            .mapToInt(row -> ((Number)row.get("Reprobados")).intValue()).sum());
        m.addAttribute("totalMatriculasPorClase",filas.stream()
            .mapToInt(row -> ((Number)row.get("Matriculados")).intValue()).sum());
        m.addAttribute("anioId",anioId);m.addAttribute("cursoId",cursoId);m.addAttribute("seccionId",seccionId);
        return "resumen-docente";
    }
}
