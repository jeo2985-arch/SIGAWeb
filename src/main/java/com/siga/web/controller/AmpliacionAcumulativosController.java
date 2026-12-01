package com.siga.web.controller;

import com.siga.web.service.Access;
import java.math.BigDecimal;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.transaction.support.TransactionTemplate;

@Controller
@RequestMapping("/ampliacion/acumulativos")
public class AmpliacionAcumulativosController {
 private final JdbcTemplate db;private final Access access;private final TransactionTemplate tx;
 public AmpliacionAcumulativosController(JdbcTemplate db,Access access,TransactionTemplate tx){this.db=db;this.access=access;this.tx=tx;}
 private void permiso(Authentication a,long asignacion){access.require(a,"ADMINISTRADOR","DIRECTOR","DOCENTE");if(!access.assigned(a,asignacion)&&!access.has(a,"DIRECTOR"))throw new AccessDeniedException("Sin acceso a clase");}
 private void escribir(Authentication a,long id){permiso(a,id);if(!access.has(a,"ADMINISTRADOR","DOCENTE")||!access.assigned(a,id))throw new AccessDeniedException("No puede editar esta clase");}
 @GetMapping
 public String clases(Authentication a,Model m){access.require(a,"ADMINISTRADOR","DIRECTOR","DOCENTE");
  String q="SELECT ad.AsignacionId,asi.Nombre Asignatura,c.Nombre Curso,s.Nombre Seccion,y.Nombre Anio FROM dbo.AsignacionesDocentes ad JOIN dbo.Asignaturas asi ON asi.AsignaturaId=ad.AsignaturaId JOIN dbo.Secciones s ON s.SeccionId=ad.SeccionId JOIN dbo.Cursos c ON c.CursoId=s.CursoId JOIN dbo.AniosAcademicos y ON y.AnioAcademicoId=s.AnioAcademicoId JOIN dbo.Docentes d ON d.DocenteId=ad.DocenteId";
  if(access.has(a,"DOCENTE")&&!access.has(a,"ADMINISTRADOR","DIRECTOR"))m.addAttribute("clases",db.queryForList(q+" WHERE d.UsuarioId=? ORDER BY y.Nombre DESC,c.Nombre",access.userId(a)));
  else m.addAttribute("clases",db.queryForList(q+" ORDER BY y.Nombre DESC,c.Nombre"));
  return "ampliacion-clases";
 }
 @GetMapping("/{id}")
 public String ver(Authentication a,@PathVariable long id,@RequestParam(required=false) Integer parcialId,Model m){permiso(a,id);
  var clase=db.queryForMap("SELECT ad.SeccionId,s.AnioAcademicoId,c.Nombre Curso,s.Nombre Seccion,asi.Nombre Asignatura FROM dbo.AsignacionesDocentes ad JOIN dbo.Secciones s ON s.SeccionId=ad.SeccionId JOIN dbo.Cursos c ON c.CursoId=s.CursoId JOIN dbo.Asignaturas asi ON asi.AsignaturaId=ad.AsignaturaId WHERE ad.AsignacionId=?",id);
  int anio=((Number)clase.get("AnioAcademicoId")).intValue();
  m.addAttribute("parciales",db.queryForList("SELECT ParcialId,Nombre,Numero FROM dbo.Parciales WHERE AnioAcademicoId=? ORDER BY Numero",anio));
  m.addAttribute("clase",clase);m.addAttribute("id",id);m.addAttribute("parcialId",parcialId);m.addAttribute("editable",access.assigned(a,id)&&access.has(a,"ADMINISTRADOR","DOCENTE"));
  if(parcialId!=null){if(db.queryForObject("SELECT COUNT(*) FROM dbo.Parciales WHERE ParcialId=? AND AnioAcademicoId=?",Integer.class,parcialId,anio)==0)throw new IllegalArgumentException("Parcial no pertenece al año");
   m.addAttribute("actividades",db.queryForList("SELECT ActividadId,Nombre,ValorMaximo FROM dbo.ActividadesEvaluacion WHERE AsignacionId=? AND ParcialId=? ORDER BY ActividadId",id,parcialId));
   m.addAttribute("alumnos",db.queryForList("SELECT ma.MatriculaId,e.CodigoEstudiante,e.Apellidos+' '+e.Nombres Estudiante FROM dbo.Matriculas ma JOIN dbo.Estudiantes e ON e.EstudianteId=ma.EstudianteId WHERE ma.SeccionId=? AND ma.Estado=N'ACTIVA' ORDER BY e.Apellidos,e.Nombres",clase.get("SeccionId")));
   m.addAttribute("notas",db.queryForList("SELECT n.ActividadId,n.MatriculaId,n.Nota FROM dbo.NotasActividades n JOIN dbo.ActividadesEvaluacion av ON av.ActividadId=n.ActividadId WHERE av.AsignacionId=? AND av.ParcialId=?",id,parcialId));
  }
  return "ampliacion-acumulativos";
 }
 @PostMapping("/{id}/actividad")
 public String actividad(Authentication a,@PathVariable long id,@RequestParam int parcialId,@RequestParam String nombre,@RequestParam BigDecimal valor,RedirectAttributes flash){escribir(a,id);
  if(nombre.isBlank()||nombre.length()>120||valor.compareTo(BigDecimal.ZERO)<=0||valor.compareTo(new BigDecimal("100"))>0)throw new IllegalArgumentException("Actividad inválida");
  int ok=db.queryForObject("SELECT COUNT(*) FROM dbo.AsignacionesDocentes ad JOIN dbo.Secciones s ON s.SeccionId=ad.SeccionId JOIN dbo.Parciales p ON p.AnioAcademicoId=s.AnioAcademicoId WHERE ad.AsignacionId=? AND p.ParcialId=?",Integer.class,id,parcialId);
  if(ok==0)throw new IllegalArgumentException("Parcial incorrecto");
  BigDecimal total=db.queryForObject("SELECT COALESCE(SUM(ValorMaximo),0) FROM dbo.ActividadesEvaluacion WHERE AsignacionId=? AND ParcialId=?",BigDecimal.class,id,parcialId);
  if(total.add(valor).compareTo(new BigDecimal("100"))>0)throw new IllegalArgumentException("Los valores superan 100 puntos");
  db.update("INSERT INTO dbo.ActividadesEvaluacion(AsignacionId,ParcialId,Nombre,ValorMaximo,CreadoPor) VALUES(?,?,?,?,?)",id,parcialId,nombre.trim(),valor,access.userId(a));
  flash.addFlashAttribute("ok","Actividad agregada");return "redirect:/ampliacion/acumulativos/"+id+"?parcialId="+parcialId;
 }
 @PostMapping("/{id}/nota")
 public String nota(Authentication a,@PathVariable long id,@RequestParam int parcialId,@RequestParam long actividadId,@RequestParam long matriculaId,@RequestParam BigDecimal nota,RedirectAttributes flash){escribir(a,id);
  var rows=db.queryForList("SELECT av.ValorMaximo FROM dbo.ActividadesEvaluacion av JOIN dbo.AsignacionesDocentes ad ON ad.AsignacionId=av.AsignacionId JOIN dbo.Matriculas m ON m.SeccionId=ad.SeccionId WHERE av.ActividadId=? AND av.AsignacionId=? AND av.ParcialId=? AND m.MatriculaId=? AND m.Estado=N'ACTIVA'",actividadId,id,parcialId,matriculaId);
  if(rows.isEmpty()||nota.compareTo(BigDecimal.ZERO)<0||nota.compareTo((BigDecimal)rows.get(0).get("ValorMaximo"))>0)throw new IllegalArgumentException("Nota fuera de rango o estudiante inválido");
  tx.executeWithoutResult(s->{int n=db.update("UPDATE dbo.NotasActividades SET Nota=?,ActualizadaPor=?,ActualizadaEn=SYSUTCDATETIME() WHERE ActividadId=? AND MatriculaId=?",nota,access.userId(a),actividadId,matriculaId);
   if(n==0)db.update("INSERT INTO dbo.NotasActividades(ActividadId,MatriculaId,Nota,ActualizadaPor) VALUES(?,?,?,?)",actividadId,matriculaId,nota,access.userId(a));
   db.update("INSERT INTO dbo.BitacoraSIGA(Tabla,RegistroId,Accion,Detalle,UsuarioId) VALUES(N'NotasActividades',?,N'GUARDAR',?,?)",actividadId+":"+matriculaId,"Nota registrada/actualizada",access.userId(a));
  });flash.addFlashAttribute("ok","Calificación guardada");return "redirect:/ampliacion/acumulativos/"+id+"?parcialId="+parcialId;
 }
}
