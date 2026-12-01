package com.siga.web.controller;

import com.siga.web.service.Access;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Reportes académicos: filtros dependientes, cuadrícula e impresión por estudiante o por sección. */
@Controller
@RequestMapping("/reportes/cuadricula")
public class ReportesCuadriculaController {
    private final JdbcTemplate db;
    private final Access access;
    private static final Set<String> TIPOS=Set.of("matriculados","calificaciones","asistencia","acumulativos");
    public ReportesCuadriculaController(JdbcTemplate db, Access access){this.db=db;this.access=access;}
    private void permitir(Authentication auth){access.require(auth,"ADMINISTRADOR","DIRECTOR","SECRETARIA");}
    private void tipoValido(String tipo){if(!TIPOS.contains(tipo))throw new ResponseStatusException(HttpStatus.NOT_FOUND);}
    private Map<String,Object> seccion(int anioId,int cursoId,int seccionId,String jornada){
        var filas=db.queryForList("""
            SELECT s.SeccionId,s.Jornada,s.Nombre Seccion,c.Nombre Curso,a.Nombre Anio,
                a.AnioAcademicoId FROM dbo.Secciones s
            JOIN dbo.Cursos c ON c.CursoId=s.CursoId
            JOIN dbo.AniosAcademicos a ON a.AnioAcademicoId=s.AnioAcademicoId
            WHERE s.SeccionId=? AND s.CursoId=? AND s.AnioAcademicoId=? AND s.Jornada=?
        """,seccionId,cursoId,anioId,jornada);
        if(filas.isEmpty())throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Combinación de filtros inválida");
        return filas.get(0);
    }
    private List<Map<String,Object>> alumnos(int seccionId){
        return db.queryForList("""
            SELECT m.MatriculaId,e.CodigoEstudiante AS Codigo,e.Identidad,
            CONCAT(e.Apellidos,' ',e.Nombres) AS Estudiante,m.Estado
            FROM dbo.Matriculas m JOIN dbo.Estudiantes e ON e.EstudianteId=m.EstudianteId
            WHERE m.SeccionId=? AND m.Estado IN (N'ACTIVA',N'FINALIZADA')
            ORDER BY e.Apellidos,e.Nombres
        """,seccionId);
    }
    private String titulo(String tipo){return switch(tipo){
        case "matriculados" -> "Listado de matriculados";
        case "calificaciones" -> "Reporte de calificaciones";
        case "asistencia" -> "Reporte de asistencia";
        default -> "Reporte de acumulativos";
    };}
    @GetMapping("/{tipo}")
    public String buscar(Authentication auth,@PathVariable String tipo,Model m,
            @RequestParam(required=false) Integer anioId,@RequestParam(required=false) Integer cursoId,
            @RequestParam(required=false) Integer seccionId,@RequestParam(required=false) String jornada){
        tipoValido(tipo);permitir(auth);
        m.addAttribute("tipo",tipo);m.addAttribute("titulo",titulo(tipo));
        m.addAttribute("anios",db.queryForList("SELECT AnioAcademicoId,Nombre FROM dbo.AniosAcademicos ORDER BY Nombre DESC"));
        m.addAttribute("cursos",db.queryForList("SELECT CursoId,Nombre FROM dbo.Cursos ORDER BY Nombre"));
        m.addAttribute("secciones",db.queryForList("SELECT SeccionId,AnioAcademicoId,CursoId,Nombre,Jornada FROM dbo.Secciones ORDER BY Nombre,Jornada"));
        m.addAttribute("anioId",anioId);m.addAttribute("cursoId",cursoId);
        m.addAttribute("seccionId",seccionId);m.addAttribute("jornada",jornada);
        boolean ok=anioId!=null && cursoId!=null && seccionId!=null && jornada!=null && !jornada.isBlank();
        m.addAttribute("consultado",ok);
        if(ok){m.addAttribute("clase",seccion(anioId,cursoId,seccionId,jornada));
            var filas=alumnos(seccionId);m.addAttribute("alumnos",filas);m.addAttribute("total",filas.size());}
        return "reportes-cuadricula";
    }
    @GetMapping("/{tipo}/imprimir-todos")
    public String imprimirTodos(Authentication auth,@PathVariable String tipo,Model m,
            @RequestParam Integer anioId,@RequestParam Integer cursoId,
            @RequestParam Integer seccionId,@RequestParam String jornada){
        tipoValido(tipo);permitir(auth);
        m.addAttribute("tipo",tipo);m.addAttribute("titulo",titulo(tipo));
        m.addAttribute("clase",seccion(anioId,cursoId,seccionId,jornada));
        var filas=alumnos(seccionId);
        m.addAttribute("alumnos",filas);
        m.addAttribute("detalle",detalles(tipo,seccionId,filas,null));
        return "reportes-cuadricula-imprimir";
    }
    @GetMapping("/{tipo}/imprimir/{matriculaId}")
    public String imprimirUno(Authentication auth,@PathVariable String tipo,
            @PathVariable long matriculaId,Model m){
        tipoValido(tipo);permitir(auth);
        var filas=db.queryForList("""
            SELECT m.MatriculaId,m.SeccionId,s.AnioAcademicoId,s.CursoId,s.Jornada
            FROM dbo.Matriculas m JOIN dbo.Secciones s ON s.SeccionId=m.SeccionId
            WHERE m.MatriculaId=? AND m.Estado IN (N'ACTIVA',N'FINALIZADA')
        """,matriculaId);
        if(filas.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        var f=filas.get(0);int sec=((Number)f.get("SeccionId")).intValue();
        m.addAttribute("clase",seccion(((Number)f.get("AnioAcademicoId")).intValue(),
            ((Number)f.get("CursoId")).intValue(),sec,(String)f.get("Jornada")));
        var estudiantes=alumnos(sec).stream().filter(a->((Number)a.get("MatriculaId")).longValue()==matriculaId).toList();
        m.addAttribute("alumnos",estudiantes);m.addAttribute("detalle",detalles(tipo,sec,estudiantes,matriculaId));
        m.addAttribute("tipo",tipo);m.addAttribute("titulo",titulo(tipo));
        return "reportes-cuadricula-imprimir";
    }
    private Map<String,List<Map<String,Object>>> detalles(String tipo,int seccionId,
            List<Map<String,Object>> estudiantes,Long solo){
        // No consultar tablas adicionales para el listado de matriculados.
        Map<String,List<Map<String,Object>>> result=new HashMap<>();
        if(tipo.equals("matriculados"))return result;
        String consulta=switch(tipo){
            case "calificaciones" -> """
                SELECT cal.MatriculaId,asi.Nombre AS Concepto,
                   CONCAT('Parcial ',p.Numero) AS Detalle,CAST(cal.Nota AS NVARCHAR(40)) AS Valor
                FROM dbo.Calificaciones cal
                JOIN dbo.AsignacionesDocentes ad ON ad.AsignacionId=cal.AsignacionId
                JOIN dbo.Asignaturas asi ON asi.AsignaturaId=ad.AsignaturaId
                JOIN dbo.Parciales p ON p.ParcialId=cal.ParcialId
                WHERE ad.SeccionId=? AND (CAST(? AS BIGINT) IS NULL OR cal.MatriculaId=?)
                ORDER BY asi.Nombre,p.Numero
            """;
            case "asistencia" -> """
                SELECT asis.MatriculaId,asi.Nombre AS Concepto,
                    CONVERT(NVARCHAR(10),asis.Fecha,23) AS Detalle,
                    CONCAT(asis.Estado, CASE WHEN asis.Observacion IS NULL THEN '' ELSE CONCAT(' - ',asis.Observacion) END) AS Valor
                FROM dbo.Asistencias asis
                JOIN dbo.AsignacionesDocentes ad ON ad.AsignacionId=asis.AsignacionId
                JOIN dbo.Asignaturas asi ON asi.AsignaturaId=ad.AsignaturaId
                WHERE ad.SeccionId=? AND (CAST(? AS BIGINT) IS NULL OR asis.MatriculaId=?)
                ORDER BY asis.Fecha DESC,asi.Nombre
            """;
            default -> """
                SELECT n.MatriculaId,asi.Nombre AS Concepto,
                    CONCAT(p.Nombre,' / ',act.Nombre) AS Detalle,
                    CAST(n.Nota AS NVARCHAR(40)) AS Valor
                FROM dbo.NotasActividades n
                JOIN dbo.ActividadesEvaluacion act ON act.ActividadId=n.ActividadId
                JOIN dbo.AsignacionesDocentes ad ON ad.AsignacionId=act.AsignacionId
                JOIN dbo.Asignaturas asi ON asi.AsignaturaId=ad.AsignaturaId
                JOIN dbo.Parciales p ON p.ParcialId=act.ParcialId
                WHERE ad.SeccionId=? AND (CAST(? AS BIGINT) IS NULL OR n.MatriculaId=?)
                ORDER BY asi.Nombre,p.Numero,act.ActividadId
            """;
        };
        // Las tablas de acumulativos deben haberse instalado mediante la ampliación SQL.
        if(tipo.equals("acumulativos") && db.queryForObject(
              "SELECT COUNT(*) FROM sys.tables WHERE name IN ('ActividadesEvaluacion','NotasActividades')",Integer.class)<2)
            throw new ResponseStatusException(HttpStatus.PRECONDITION_REQUIRED,
                   "Debe instalarse el script de acumulativos para consultar este reporte");
        var datos=db.queryForList(consulta,seccionId,solo,solo);
        for(var d:datos){long id=((Number)d.get("MatriculaId")).longValue();
            result.computeIfAbsent(String.valueOf(id),k->new ArrayList<>()).add(d);}
        return result;
    }
}
