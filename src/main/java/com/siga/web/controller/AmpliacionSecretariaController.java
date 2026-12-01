package com.siga.web.controller;

import com.siga.web.service.Access;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/ampliacion/secretaria")
public class AmpliacionSecretariaController {
 private final JdbcTemplate db; private final Access access;
 public AmpliacionSecretariaController(JdbcTemplate db,Access access){this.db=db;this.access=access;}
 private void permiso(Authentication a){access.require(a,"ADMINISTRADOR","SECRETARIA","DIRECTOR");}
 @GetMapping
 public String inicio(Authentication a,Model m,@RequestParam(required=false) String buscar,@RequestParam(required=false) Integer estudianteId){
  permiso(a);
  String q=buscar==null?"":buscar.trim();
  m.addAttribute("buscar",q);
  m.addAttribute("alumnos",q.isBlank()?List.of():db.queryForList("SELECT TOP 60 EstudianteId,CodigoEstudiante,Identidad,Nombres,Apellidos FROM dbo.Estudiantes WHERE CodigoEstudiante LIKE ? OR Identidad LIKE ? OR Nombres LIKE ? OR Apellidos LIKE ? ORDER BY Apellidos,Nombres", "%"+q+"%","%"+q+"%","%"+q+"%","%"+q+"%"));
  m.addAttribute("estudianteId",estudianteId);
  if(estudianteId!=null){
   m.addAttribute("documentos",db.queryForList("SELECT DocumentoId,Tipo,Titulo,Fecha FROM dbo.DocumentosInstitucionales WHERE EstudianteId=? ORDER BY DocumentoId DESC",estudianteId));
   m.addAttribute("historicos",db.queryForList("SELECT HistorialId,Anio,Curso,Asignatura,Nota FROM dbo.HistorialAcademico WHERE EstudianteId=? ORDER BY Anio,Curso,Asignatura",estudianteId));
   m.addAttribute("actuales",db.queryForList("SELECT y.Nombre Anio,c.Nombre Curso,s.Nombre Seccion,asi.Nombre Asignatura,CAST(AVG(n.Nota) AS DECIMAL(5,2)) Promedio FROM dbo.Matriculas ma JOIN dbo.Secciones s ON s.SeccionId=ma.SeccionId JOIN dbo.Cursos c ON c.CursoId=s.CursoId JOIN dbo.AniosAcademicos y ON y.AnioAcademicoId=s.AnioAcademicoId JOIN dbo.AsignacionesDocentes ad ON ad.SeccionId=s.SeccionId JOIN dbo.Asignaturas asi ON asi.AsignaturaId=ad.AsignaturaId LEFT JOIN dbo.Calificaciones n ON n.MatriculaId=ma.MatriculaId AND n.AsignacionId=ad.AsignacionId WHERE ma.EstudianteId=? GROUP BY y.Nombre,c.Nombre,s.Nombre,asi.Nombre ORDER BY y.Nombre,c.Nombre,asi.Nombre",estudianteId));
  }
  return "ampliacion-secretaria";
 }
 @PostMapping("/documento")
 public String documento(Authentication a,@RequestParam int estudianteId,@RequestParam String tipo,@RequestParam String titulo,@RequestParam String contenido,RedirectAttributes flash){
  permiso(a);
  if(!Set.of("ACTA_CONDUCTA","CONSTANCIA_ESTUDIOS","CONSTANCIA_MATRICULA","ACTA_COMPROMISO","CERTIFICACION").contains(tipo))throw new IllegalArgumentException("Tipo inválido");
  if(titulo.isBlank()||titulo.length()>200||contenido.isBlank()||contenido.length()>12000)throw new IllegalArgumentException("Revise título y contenido");
  db.update("INSERT INTO dbo.DocumentosInstitucionales(EstudianteId,Tipo,Titulo,Contenido,EmitidoPor) VALUES(?,?,?,?,?)",estudianteId,tipo,titulo.trim(),contenido.trim(),access.userId(a));
  flash.addFlashAttribute("ok","Documento guardado");return "redirect:/ampliacion/secretaria?estudianteId="+estudianteId;
 }
 @PostMapping("/historial")
 public String historial(Authentication a,@RequestParam int estudianteId,@RequestParam String anio,@RequestParam String curso,@RequestParam String asignatura,@RequestParam java.math.BigDecimal nota,RedirectAttributes flash){
  permiso(a);if(nota.compareTo(java.math.BigDecimal.ZERO)<0||nota.compareTo(new java.math.BigDecimal("100"))>0||anio.length()>30||curso.length()>150||asignatura.length()>150||anio.isBlank()||curso.isBlank()||asignatura.isBlank())throw new IllegalArgumentException("Datos históricos inválidos");
  db.update("INSERT INTO dbo.HistorialAcademico(EstudianteId,Anio,Curso,Asignatura,Nota,RegistradoPor) VALUES(?,?,?,?,?,?)",estudianteId,anio.trim(),curso.trim(),asignatura.trim(),nota,access.userId(a));
  flash.addFlashAttribute("ok","Nota histórica registrada");return "redirect:/ampliacion/secretaria?estudianteId="+estudianteId;
 }
 @GetMapping("/documento/{id}")
 public String imprimir(Authentication a,@PathVariable long id,Model m){
  permiso(a);var rows=db.queryForList("SELECT d.*,e.CodigoEstudiante,e.Nombres,e.Apellidos FROM dbo.DocumentosInstitucionales d JOIN dbo.Estudiantes e ON e.EstudianteId=d.EstudianteId WHERE d.DocumentoId=?",id);
  if(rows.isEmpty())throw new IllegalArgumentException("Documento inexistente");
  m.addAttribute("doc",rows.get(0));m.addAttribute("institucion",db.queryForMap("SELECT * FROM dbo.ConfiguracionInstitucional WHERE ConfiguracionId=1"));return "ampliacion-documento";
 }
 @GetMapping("/certificacion/{id}")
 public String certificacion(Authentication a,@PathVariable int id,Model m){
  permiso(a);
  m.addAttribute("alumno",db.queryForMap("SELECT * FROM dbo.Estudiantes WHERE EstudianteId=?",id));
  m.addAttribute("institucion",db.queryForMap("SELECT * FROM dbo.ConfiguracionInstitucional WHERE ConfiguracionId=1"));
  m.addAttribute("historicos",db.queryForList("SELECT Anio,Curso,Asignatura,Nota FROM dbo.HistorialAcademico WHERE EstudianteId=? ORDER BY Anio,Curso,Asignatura",id));
  m.addAttribute("actuales",db.queryForList("SELECT y.Nombre Anio,c.Nombre Curso,asi.Nombre Asignatura,CAST(AVG(n.Nota) AS DECIMAL(5,2)) Nota FROM dbo.Matriculas ma JOIN dbo.Secciones s ON s.SeccionId=ma.SeccionId JOIN dbo.Cursos c ON c.CursoId=s.CursoId JOIN dbo.AniosAcademicos y ON y.AnioAcademicoId=s.AnioAcademicoId JOIN dbo.AsignacionesDocentes ad ON ad.SeccionId=s.SeccionId JOIN dbo.Asignaturas asi ON asi.AsignaturaId=ad.AsignaturaId JOIN dbo.Calificaciones n ON n.MatriculaId=ma.MatriculaId AND n.AsignacionId=ad.AsignacionId WHERE ma.EstudianteId=? GROUP BY y.Nombre,c.Nombre,asi.Nombre ORDER BY y.Nombre,c.Nombre,asi.Nombre",id));
  return "ampliacion-certificacion";
 }
}
