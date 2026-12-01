package com.siga.web.controller;

import com.siga.web.service.Access;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
@RequestMapping("/reportes")
public class ReportesAcademicosController {
    private final JdbcTemplate db;
    private final Access access;
    public ReportesAcademicosController(JdbcTemplate db,Access access){this.db=db;this.access=access;}
    private void catalogos(Model m){
        m.addAttribute("anios",db.queryForList("SELECT AnioAcademicoId,Nombre FROM dbo.AniosAcademicos ORDER BY Nombre DESC"));
        m.addAttribute("cursos",db.queryForList("SELECT CursoId,Nombre FROM dbo.Cursos ORDER BY Nombre"));
        m.addAttribute("secciones",db.queryForList("SELECT s.SeccionId,s.CursoId,s.AnioAcademicoId,s.Nombre,s.Jornada FROM dbo.Secciones s ORDER BY s.Nombre"));
        m.addAttribute("materias",db.queryForList("SELECT AsignaturaId,Nombre FROM dbo.Asignaturas ORDER BY Nombre"));
    }
    private void filtro(StringBuilder sql,List<Object> args,String col,Integer v){
        if(v!=null){sql.append(" AND ").append(col).append("=?");args.add(v);}
    }
    @GetMapping("/academico")
    public String academico(Authentication auth,Model m,
          @RequestParam(required=false) Integer anioId,
          @RequestParam(required=false) Integer cursoId,
          @RequestParam(required=false) Integer seccionId,
          @RequestParam(required=false) Integer asignaturaId,
          @RequestParam(defaultValue="todos") String resultado) {
        access.require(auth,"ADMINISTRADOR","DIRECTOR");
        if(!Set.of("todos","aprobados","reprobados").contains(resultado)) throw new IllegalArgumentException("Filtro inválido");
        catalogos(m);
        var q=new StringBuilder("""
            SELECT e.CodigoEstudiante AS Codigo,
                e.Apellidos+' '+e.Nombres AS Estudiante,
                c.Nombre AS Curso, s.Nombre AS Seccion,
                asi.Nombre AS Asignatura, CAST(AVG(CAST(n.Nota AS DECIMAL(10,2))) AS DECIMAL(5,2)) AS Promedio
            FROM dbo.Matriculas ma
            JOIN dbo.Estudiantes e ON e.EstudianteId=ma.EstudianteId
            JOIN dbo.Secciones s ON s.SeccionId=ma.SeccionId
            JOIN dbo.Cursos c ON c.CursoId=s.CursoId
            JOIN dbo.AsignacionesDocentes ad ON ad.SeccionId=s.SeccionId
            JOIN dbo.Asignaturas asi ON asi.AsignaturaId=ad.AsignaturaId
            LEFT JOIN dbo.Calificaciones n ON n.MatriculaId=ma.MatriculaId AND n.AsignacionId=ad.AsignacionId
            WHERE ma.Estado=N'ACTIVA'
            """);
        var args=new ArrayList<Object>();
        filtro(q,args,"s.AnioAcademicoId",anioId);filtro(q,args,"s.CursoId",cursoId);
        filtro(q,args,"s.SeccionId",seccionId);filtro(q,args,"asi.AsignaturaId",asignaturaId);
        q.append(" GROUP BY e.CodigoEstudiante,e.Apellidos,e.Nombres,c.Nombre,s.Nombre,asi.Nombre");
        if(resultado.equals("aprobados"))q.append(" HAVING AVG(n.Nota)>=70");
        if(resultado.equals("reprobados"))q.append(" HAVING AVG(n.Nota)<70");
        q.append(" ORDER BY c.Nombre,s.Nombre,asi.Nombre,e.Apellidos,e.Nombres");
        m.addAttribute("filas",db.queryForList(q.toString(),args.toArray()));
        m.addAttribute("tipo","academico");
        m.addAttribute("anioId",anioId);m.addAttribute("cursoId",cursoId);
        m.addAttribute("seccionId",seccionId);m.addAttribute("asignaturaId",asignaturaId);
        m.addAttribute("resultado",resultado);
        return "reportes-filtrados";
    }
    @GetMapping("/matriculados")
    public String matriculados(Authentication auth,Model m,
          @RequestParam(required=false) Integer anioId,
          @RequestParam(required=false) Integer cursoId,
          @RequestParam(required=false) Integer seccionId,
          @RequestParam(required=false) String nombre,
          @RequestParam(required=false) String identidad) {
        access.require(auth,"ADMINISTRADOR","DIRECTOR","SECRETARIA");
        catalogos(m);
        var q=new StringBuilder("""
            SELECT e.CodigoEstudiante AS Codigo,
                e.Identidad,e.Apellidos+' '+e.Nombres AS Estudiante,
                c.Nombre AS Curso,s.Nombre AS Seccion,y.Nombre AS Anio
            FROM dbo.Matriculas ma
            JOIN dbo.Estudiantes e ON e.EstudianteId=ma.EstudianteId
            JOIN dbo.Secciones s ON s.SeccionId=ma.SeccionId
            JOIN dbo.Cursos c ON c.CursoId=s.CursoId
            JOIN dbo.AniosAcademicos y ON y.AnioAcademicoId=s.AnioAcademicoId
            WHERE ma.Estado=N'ACTIVA'
            """);
        var args=new ArrayList<Object>();
        filtro(q,args,"s.AnioAcademicoId",anioId);filtro(q,args,"s.CursoId",cursoId);filtro(q,args,"s.SeccionId",seccionId);
        if(nombre!=null&&!nombre.isBlank()) {q.append(" AND (e.Nombres LIKE ? OR e.Apellidos LIKE ? OR (e.Nombres+' '+e.Apellidos) LIKE ?)");String n="%"+nombre.trim()+"%";args.add(n);args.add(n);args.add(n);}
        if(identidad!=null&&!identidad.isBlank()){q.append(" AND e.Identidad LIKE ?");args.add("%"+identidad.trim()+"%");}
        q.append(" ORDER BY y.Nombre DESC,c.Nombre,s.Nombre,e.Apellidos,e.Nombres");
        var filas=db.queryForList(q.toString(),args.toArray());
        m.addAttribute("filas",filas);m.addAttribute("total",filas.size());
        Map<String,Integer> totales=new LinkedHashMap<>();
        for(var fila:filas) {
            String clave=fila.get("Anio")+" | "+fila.get("Curso")+" | "+fila.get("Seccion");
            totales.merge(clave,1,Integer::sum);
        }
        m.addAttribute("totalesSeccion",totales);m.addAttribute("tipo","matriculados");
        m.addAttribute("anioId",anioId);m.addAttribute("cursoId",cursoId);m.addAttribute("seccionId",seccionId);
        m.addAttribute("nombre",nombre);m.addAttribute("identidad",identidad);
        return "reportes-filtrados";
    }
}
