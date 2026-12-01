package com.siga.web.controller;

import com.siga.web.service.Access;
import java.time.LocalDate;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
@RequestMapping("/ampliacion/reportes")
public class AmpliacionReportesController {
 private final JdbcTemplate db;private final Access access;
 public AmpliacionReportesController(JdbcTemplate db,Access access){this.db=db;this.access=access;}
 @GetMapping
 public String inicio(Authentication a,Model m){access.require(a,"ADMINISTRADOR","DIRECTOR","SECRETARIA","DOCENTE");
  String sql="SELECT ad.AsignacionId,c.Nombre Curso,s.Nombre Seccion,y.Nombre Anio,asi.Nombre Asignatura FROM dbo.AsignacionesDocentes ad JOIN dbo.Secciones s ON s.SeccionId=ad.SeccionId JOIN dbo.Cursos c ON c.CursoId=s.CursoId JOIN dbo.AniosAcademicos y ON y.AnioAcademicoId=s.AnioAcademicoId JOIN dbo.Asignaturas asi ON asi.AsignaturaId=ad.AsignaturaId JOIN dbo.Docentes d ON d.DocenteId=ad.DocenteId";
  if(access.has(a,"DOCENTE")&&!access.has(a,"ADMINISTRADOR","DIRECTOR","SECRETARIA"))m.addAttribute("clases",db.queryForList(sql+" WHERE d.UsuarioId=? ORDER BY y.Nombre DESC,c.Nombre",access.userId(a)));
  else m.addAttribute("clases",db.queryForList(sql+" ORDER BY y.Nombre DESC,c.Nombre"));
  return "ampliacion-reportes";
 }
 @GetMapping("/lista/{id}")
 public String lista(Authentication a,@PathVariable long id,@RequestParam(required=false) Integer mes,@RequestParam(required=false) Integer anio,Model m){
  permiso(a,id);var clase=clase(id);int month=mes==null?LocalDate.now().getMonthValue():mes;int year=anio==null?LocalDate.now().getYear():anio;
  if(month<1||month>12||year<2000||year>2100)throw new IllegalArgumentException("Período inválido");
  LocalDate ini=LocalDate.of(year,month,1),fin=ini.plusMonths(1);
  m.addAttribute("clase",clase);m.addAttribute("institucion",institucion());m.addAttribute("mes",month);m.addAttribute("anio",year);
  m.addAttribute("dias",java.util.stream.IntStream.rangeClosed(1,ini.lengthOfMonth()).boxed().toList());
  m.addAttribute("alumnos",db.queryForList("SELECT m.MatriculaId,e.CodigoEstudiante,e.Apellidos+' '+e.Nombres Estudiante FROM dbo.Matriculas m JOIN dbo.Estudiantes e ON e.EstudianteId=m.EstudianteId WHERE m.SeccionId=? AND m.Estado=N'ACTIVA' ORDER BY e.Apellidos,e.Nombres",clase.get("SeccionId")));
  m.addAttribute("registros",db.queryForList("SELECT MatriculaId,DAY(Fecha) Dia,Estado FROM dbo.Asistencias WHERE AsignacionId=? AND Fecha>=? AND Fecha<?",id,java.sql.Date.valueOf(ini),java.sql.Date.valueOf(fin)));
  return "ampliacion-lista-asistencia";
 }
 @GetMapping("/cuadro/{id}")
 public String cuadro(Authentication a,@PathVariable long id,@RequestParam(required=false) Integer parcialId,Model m){
  permiso(a,id);var clase=clase(id);m.addAttribute("clase",clase);m.addAttribute("institucion",institucion());
  m.addAttribute("parciales",db.queryForList("SELECT ParcialId,Nombre FROM dbo.Parciales WHERE AnioAcademicoId=? ORDER BY Numero",clase.get("AnioAcademicoId")));
  m.addAttribute("parcialId",parcialId);
  m.addAttribute("alumnos",db.queryForList("SELECT ma.MatriculaId,e.CodigoEstudiante,e.Apellidos+' '+e.Nombres Estudiante FROM dbo.Matriculas ma JOIN dbo.Estudiantes e ON e.EstudianteId=ma.EstudianteId WHERE ma.SeccionId=? AND ma.Estado=N'ACTIVA' ORDER BY e.Apellidos,e.Nombres",clase.get("SeccionId")));
  if(parcialId!=null){
   if(db.queryForObject("SELECT COUNT(*) FROM dbo.Parciales WHERE ParcialId=? AND AnioAcademicoId=?",Integer.class,parcialId,clase.get("AnioAcademicoId"))==0)throw new IllegalArgumentException("Parcial inválido");
   m.addAttribute("actividades",db.queryForList("SELECT ActividadId,Nombre,ValorMaximo FROM dbo.ActividadesEvaluacion WHERE AsignacionId=? AND ParcialId=? ORDER BY ActividadId",id,parcialId));
   m.addAttribute("notas",db.queryForList("SELECT n.MatriculaId,n.ActividadId,n.Nota FROM dbo.NotasActividades n JOIN dbo.ActividadesEvaluacion av ON av.ActividadId=n.ActividadId WHERE av.AsignacionId=? AND av.ParcialId=?",id,parcialId));
  }
  return "ampliacion-cuadro-horizontal";
 }
 @GetMapping("/estadisticas")
 public String estadisticas(Authentication a,@RequestParam(required=false) Integer anioId,Model m){access.require(a,"ADMINISTRADOR","DIRECTOR","SECRETARIA");
  m.addAttribute("anios",db.queryForList("SELECT AnioAcademicoId,Nombre FROM dbo.AniosAcademicos ORDER BY Nombre DESC"));m.addAttribute("anioId",anioId);
  String base="SELECT y.Nombre Anio,c.Nombre Curso,s.Nombre Seccion,COUNT(*) Matriculados FROM dbo.Matriculas ma JOIN dbo.Secciones s ON s.SeccionId=ma.SeccionId JOIN dbo.Cursos c ON c.CursoId=s.CursoId JOIN dbo.AniosAcademicos y ON y.AnioAcademicoId=s.AnioAcademicoId WHERE ma.Estado=N'ACTIVA'";
  m.addAttribute("filas",anioId==null?db.queryForList(base+" GROUP BY y.Nombre,c.Nombre,s.Nombre ORDER BY y.Nombre DESC,c.Nombre,s.Nombre"):db.queryForList(base+" AND s.AnioAcademicoId=? GROUP BY y.Nombre,c.Nombre,s.Nombre ORDER BY y.Nombre DESC,c.Nombre,s.Nombre",anioId));
  return "ampliacion-estadisticas";
 }
 private void permiso(Authentication a,long id){access.require(a,"ADMINISTRADOR","DIRECTOR","SECRETARIA","DOCENTE");if(access.has(a,"DOCENTE")&&!access.has(a,"ADMINISTRADOR","DIRECTOR","SECRETARIA")&&!access.assigned(a,id))throw new org.springframework.security.access.AccessDeniedException("Clase no asignada");}
 private Map<String,Object> clase(long id){return db.queryForMap("SELECT ad.SeccionId,s.AnioAcademicoId,c.Nombre Curso,s.Nombre Seccion,s.Jornada,y.Nombre Anio,asi.Nombre Asignatura,d.Nombres+' '+d.Apellidos Docente FROM dbo.AsignacionesDocentes ad JOIN dbo.Secciones s ON s.SeccionId=ad.SeccionId JOIN dbo.Cursos c ON c.CursoId=s.CursoId JOIN dbo.AniosAcademicos y ON y.AnioAcademicoId=s.AnioAcademicoId JOIN dbo.Asignaturas asi ON asi.AsignaturaId=ad.AsignaturaId JOIN dbo.Docentes d ON d.DocenteId=ad.DocenteId WHERE ad.AsignacionId=?",id);}
 private Map<String,Object> institucion(){return db.queryForMap("SELECT * FROM dbo.ConfiguracionInstitucional WHERE ConfiguracionId=1");}
}
