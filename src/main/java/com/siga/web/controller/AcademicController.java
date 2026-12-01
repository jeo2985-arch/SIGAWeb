package com.siga.web.controller;
import com.siga.web.service.Access;
import java.math.BigDecimal;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
@Controller
@RequestMapping("/docencia")
public class AcademicController {
 private final JdbcTemplate db;private final Access access;
 public AcademicController(JdbcTemplate db,Access access){this.db=db;this.access=access;}
 @GetMapping public String index(Model model,Authentication a){access.require(a,"ADMINISTRADOR","DOCENTE","DIRECTOR");int id=access.userId(a);
 String sql="SELECT a.AsignacionId,asig.Nombre Asignatura,s.Nombre Seccion,c.Nombre Curso,d.Nombres+' '+d.Apellidos Docente FROM dbo.AsignacionesDocentes a JOIN dbo.Asignaturas asig ON asig.AsignaturaId=a.AsignaturaId JOIN dbo.Secciones s ON s.SeccionId=a.SeccionId JOIN dbo.Cursos c ON c.CursoId=s.CursoId JOIN dbo.Docentes d ON d.DocenteId=a.DocenteId ";
 if(access.has(a,"DOCENTE")&&!access.has(a,"ADMINISTRADOR","DIRECTOR"))model.addAttribute("asignaciones",db.queryForList(sql+"WHERE d.UsuarioId=? ORDER BY a.AsignacionId DESC",id));else model.addAttribute("asignaciones",db.queryForList(sql+"ORDER BY a.AsignacionId DESC"));return "docencia";}
 @GetMapping("/{id}") public String clase(@PathVariable long id,Authentication a,Model model){access.require(a,"ADMINISTRADOR","DOCENTE","DIRECTOR");if(!access.has(a,"DIRECTOR")&&!access.assigned(a,id))throw new org.springframework.security.access.AccessDeniedException("Asignación ajena");
 model.addAttribute("id",id);model.addAttribute("estudiantes",db.queryForList("SELECT m.MatriculaId,e.CodigoEstudiante,e.Nombres,e.Apellidos FROM dbo.AsignacionesDocentes ad JOIN dbo.Matriculas m ON m.SeccionId=ad.SeccionId JOIN dbo.Estudiantes e ON e.EstudianteId=m.EstudianteId WHERE ad.AsignacionId=? AND m.Estado='ACTIVA' ORDER BY e.Apellidos",id));model.addAttribute("parciales",db.queryForList("SELECT p.ParcialId,p.Nombre FROM dbo.Parciales p JOIN dbo.Secciones s ON s.AnioAcademicoId=p.AnioAcademicoId JOIN dbo.AsignacionesDocentes a ON a.SeccionId=s.SeccionId WHERE a.AsignacionId=?",id));model.addAttribute("notas",db.queryForList("SELECT c.MatriculaId,c.ParcialId,c.Nota FROM dbo.Calificaciones c WHERE c.AsignacionId=?",id));return "clase";}
 @PostMapping("/{id}/nota") public String nota(@PathVariable long id,@RequestParam long matriculaId,@RequestParam int parcialId,@RequestParam BigDecimal nota,Authentication a,RedirectAttributes f){access.require(a,"ADMINISTRADOR","DOCENTE");if(!access.assigned(a,id))throw new org.springframework.security.access.AccessDeniedException("Asignación ajena");try{
 if(nota.compareTo(BigDecimal.ZERO)<0 || nota.compareTo(new BigDecimal("100"))>0)throw new IllegalArgumentException("La nota debe estar entre 0 y 100");
 if(db.queryForObject("SELECT COUNT(*) FROM dbo.Matriculas m JOIN dbo.AsignacionesDocentes ad ON ad.SeccionId=m.SeccionId JOIN dbo.Secciones s ON s.SeccionId=m.SeccionId JOIN dbo.Parciales p ON p.AnioAcademicoId=s.AnioAcademicoId WHERE m.MatriculaId=? AND ad.AsignacionId=? AND p.ParcialId=?",Integer.class,matriculaId,id,parcialId)!=1)throw new IllegalArgumentException("Matrícula y parcial no pertenecen a esta sección");
 int n=db.update("UPDATE dbo.Calificaciones SET Nota=?,FechaRegistro=SYSUTCDATETIME() WHERE MatriculaId=? AND AsignacionId=? AND ParcialId=? AND EXISTS(SELECT 1 FROM dbo.Matriculas m JOIN dbo.AsignacionesDocentes ad ON m.SeccionId=ad.SeccionId JOIN dbo.Secciones s ON s.SeccionId=m.SeccionId JOIN dbo.Parciales p ON p.AnioAcademicoId=s.AnioAcademicoId WHERE m.MatriculaId=? AND ad.AsignacionId=? AND p.ParcialId=?)",nota,matriculaId,id,parcialId,matriculaId,id,parcialId);
 if(n==0)db.update("INSERT INTO dbo.Calificaciones(MatriculaId,AsignacionId,ParcialId,Nota) SELECT ?,?,?,? WHERE EXISTS(SELECT 1 FROM dbo.Matriculas m JOIN dbo.AsignacionesDocentes ad ON m.SeccionId=ad.SeccionId JOIN dbo.Secciones s ON s.SeccionId=m.SeccionId JOIN dbo.Parciales p ON p.AnioAcademicoId=s.AnioAcademicoId WHERE m.MatriculaId=? AND ad.AsignacionId=? AND p.ParcialId=?)",matriculaId,id,parcialId,nota,matriculaId,id,parcialId);
 f.addFlashAttribute("ok","Calificación procesada");
 }catch(Exception e){f.addFlashAttribute("error",e.getMessage());}return "redirect:/docencia/"+id;}
 @PostMapping("/{id}/asistencia") public String asistencia(@PathVariable long id,@RequestParam long matriculaId,@RequestParam String fecha,@RequestParam String estado,Authentication a,RedirectAttributes f){access.require(a,"ADMINISTRADOR","DOCENTE");if(!access.assigned(a,id))throw new org.springframework.security.access.AccessDeniedException("Asignación ajena");try{
 if(!java.util.Set.of("PRESENTE","AUSENTE","TARDANZA","JUSTIFICADA").contains(estado))throw new IllegalArgumentException("Estado inválido");
 var day=java.sql.Date.valueOf(fecha);if(db.queryForObject("SELECT COUNT(*) FROM dbo.Matriculas m JOIN dbo.AsignacionesDocentes ad ON ad.SeccionId=m.SeccionId WHERE m.MatriculaId=? AND ad.AsignacionId=?",Integer.class,matriculaId,id)!=1)throw new IllegalArgumentException("Matrícula no pertenece a la sección");int n=db.update("UPDATE dbo.Asistencias SET Estado=? WHERE MatriculaId=? AND AsignacionId=? AND Fecha=?",estado,matriculaId,id,day);
 if(n==0)db.update("INSERT INTO dbo.Asistencias(MatriculaId,AsignacionId,Fecha,Estado) SELECT ?,?,?,? WHERE EXISTS(SELECT 1 FROM dbo.Matriculas m JOIN dbo.AsignacionesDocentes a ON a.SeccionId=m.SeccionId WHERE m.MatriculaId=? AND a.AsignacionId=?)",matriculaId,id,day,estado,matriculaId,id);f.addFlashAttribute("ok","Asistencia procesada");
 }catch(Exception e){f.addFlashAttribute("error",e.getMessage());}return "redirect:/docencia/"+id;}
}
