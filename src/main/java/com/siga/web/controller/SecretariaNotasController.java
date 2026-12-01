package com.siga.web.controller;

import com.siga.web.service.Access;
import java.math.BigDecimal;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/secretaria/calificaciones")
public class SecretariaNotasController {
    private final JdbcTemplate db;
    private final Access access;
    private final TransactionTemplate tx;

    public SecretariaNotasController(JdbcTemplate db, Access access, TransactionTemplate tx) {
        this.db = db; this.access = access; this.tx = tx;
    }

    private void permiso(Authentication a) { access.require(a,"SECRETARIA","ADMINISTRADOR"); }

    @GetMapping
    public String ver(Authentication auth, Model m,
        @RequestParam(required=false) Integer anioId,
        @RequestParam(required=false) Integer cursoId,
        @RequestParam(required=false) Integer seccionId,
        @RequestParam(required=false) Long asignacionId,
        @RequestParam(required=false) Integer parcialId) {
        permiso(auth);
        m.addAttribute("anios", db.queryForList("SELECT AnioAcademicoId Id, Nombre FROM dbo.AniosAcademicos ORDER BY Nombre DESC"));
        m.addAttribute("cursos", db.queryForList("SELECT DISTINCT c.CursoId Id,c.Nombre FROM dbo.Cursos c JOIN dbo.Secciones s ON s.CursoId=c.CursoId "+(anioId==null?"":"WHERE s.AnioAcademicoId="+anioId+" ")+"ORDER BY c.Nombre"));
        m.addAttribute("secciones", db.queryForList("SELECT s.SeccionId Id, CONCAT(s.Nombre,' - ',s.Jornada) Nombre FROM dbo.Secciones s WHERE 1=1 "+(anioId==null?"":"AND s.AnioAcademicoId="+anioId+" ")+(cursoId==null?"":"AND s.CursoId="+cursoId+" ")+"ORDER BY s.Nombre,s.Jornada"));
        m.addAttribute("asignaciones", seccionId==null ? List.of() : db.queryForList("SELECT a.AsignacionId Id, asign.Nombre FROM dbo.AsignacionesDocentes a JOIN dbo.Asignaturas asign ON asign.AsignaturaId=a.AsignaturaId WHERE a.SeccionId=? ORDER BY asign.Nombre",seccionId));
        m.addAttribute("parciales", anioId==null ? List.of() : db.queryForList("SELECT ParcialId Id, Nombre FROM dbo.Parciales WHERE AnioAcademicoId=? ORDER BY Numero", anioId));
        m.addAttribute("anioId",anioId);m.addAttribute("cursoId",cursoId);m.addAttribute("seccionId",seccionId);
        m.addAttribute("asignacionId",asignacionId);m.addAttribute("parcialId",parcialId);
        boolean elegido = anioId!=null && cursoId!=null && seccionId!=null && asignacionId!=null && parcialId!=null;
        if (elegido) {
            Integer coincide = db.queryForObject("""
                SELECT COUNT(*) FROM dbo.AsignacionesDocentes a JOIN dbo.Secciones s ON s.SeccionId=a.SeccionId
                JOIN dbo.Parciales p ON p.ParcialId=? WHERE a.AsignacionId=? AND s.SeccionId=?
                AND s.CursoId=? AND s.AnioAcademicoId=? AND p.AnioAcademicoId=s.AnioAcademicoId
                """,Integer.class,parcialId,asignacionId,seccionId,cursoId,anioId);
            if(coincide==null || coincide!=1) throw new IllegalArgumentException("Selección académica inconsistente");
            m.addAttribute("alumnos",db.queryForList("""
               SELECT m.MatriculaId, e.CodigoEstudiante, CONCAT(e.Nombres,' ',e.Apellidos) Estudiante,
                 c.Nota
               FROM dbo.Matriculas m JOIN dbo.Estudiantes e ON e.EstudianteId=m.EstudianteId
               LEFT JOIN dbo.Calificaciones c ON c.MatriculaId=m.MatriculaId AND c.AsignacionId=? AND c.ParcialId=?
               WHERE m.SeccionId=? AND m.Estado=N'ACTIVA' ORDER BY e.Apellidos,e.Nombres
               """,asignacionId,parcialId,seccionId));
        } else m.addAttribute("alumnos",List.of());
        return "secretaria-calificaciones";
    }

    @PostMapping("/guardar")
    public String guardar(Authentication auth, RedirectAttributes flash,
        @RequestParam int anioId, @RequestParam int cursoId, @RequestParam int seccionId,
        @RequestParam long asignacionId, @RequestParam int parcialId,
        @RequestParam List<Long> matriculaIds, @RequestParam List<String> notas,
        @RequestParam String motivo) {
        permiso(auth);
        String volver = "redirect:/secretaria/calificaciones?anioId="+anioId+"&cursoId="+cursoId+
                "&seccionId="+seccionId+"&asignacionId="+asignacionId+"&parcialId="+parcialId;
        try {
            if(motivo==null || motivo.trim().length()<10 || motivo.length()>500)
                throw new IllegalArgumentException("El motivo debe tener entre 10 y 500 caracteres");
            if(matriculaIds.size()!=notas.size() || matriculaIds.size()>1500)
                throw new IllegalArgumentException("Filas inconsistentes o demasiadas filas");
            Integer valido=db.queryForObject("""
                SELECT COUNT(*) FROM dbo.AsignacionesDocentes a JOIN dbo.Secciones s ON s.SeccionId=a.SeccionId
                JOIN dbo.Parciales p ON p.ParcialId=? WHERE a.AsignacionId=? AND s.SeccionId=?
                AND s.CursoId=? AND s.AnioAcademicoId=? AND p.AnioAcademicoId=s.AnioAcademicoId
                """,Integer.class,parcialId,asignacionId,seccionId,cursoId,anioId);
            if(valido==null || valido!=1) throw new IllegalArgumentException("Asignatura/parcial no corresponden a la sección");
            var validIds=new HashSet<>(db.queryForList("SELECT MatriculaId FROM dbo.Matriculas WHERE SeccionId=? AND Estado=N'ACTIVA'",Long.class,seccionId));
            var seen=new HashSet<Long>();
            var entradas=new ArrayList<NotaEntrada>();
            for(int i=0;i<matriculaIds.size();i++) {
                long id=matriculaIds.get(i);
                if(!seen.add(id)||!validIds.contains(id)) throw new IllegalArgumentException("Matrícula inválida o repetida");
                String raw=notas.get(i)==null?"":notas.get(i).trim();
                if(raw.isEmpty()) continue;
                BigDecimal nota;
                try { nota=new BigDecimal(raw); }catch(NumberFormatException ex){throw new IllegalArgumentException("Nota inválida: fila "+(i+1));}
                if(nota.scale()>2 || nota.compareTo(BigDecimal.ZERO)<0 || nota.compareTo(new BigDecimal("100"))>0)
                    throw new IllegalArgumentException("Notas permitidas: 0 a 100, máximo dos decimales");
                entradas.add(new NotaEntrada(id,nota));
            }
            int usuarioId=access.userId(auth);
            int[] contadores=tx.execute(status -> {
                int nuevas=0,corregidas=0;
                for (NotaEntrada n: entradas) {
                    List<BigDecimal> actual=db.query(
                        "SELECT Nota FROM dbo.Calificaciones WITH (UPDLOCK,HOLDLOCK) WHERE MatriculaId=? AND AsignacionId=? AND ParcialId=?",
                        (rs,row)->rs.getBigDecimal(1),n.matriculaId,asignacionId,parcialId);
                    BigDecimal anterior=actual.isEmpty() ? null : actual.get(0);
                    if (anterior==null) {
                        db.update("INSERT INTO dbo.Calificaciones(MatriculaId,AsignacionId,ParcialId,Nota) VALUES(?,?,?,?)",
                            n.matriculaId,asignacionId,parcialId,n.nota);
                        nuevas++;
                    } else if (anterior.compareTo(n.nota)!=0) {
                        db.update("UPDATE dbo.Calificaciones SET Nota=? WHERE MatriculaId=? AND AsignacionId=? AND ParcialId=?",
                            n.nota,n.matriculaId,asignacionId,parcialId);
                        corregidas++;
                    } else {
                        continue; // No auditar si no hay cambio
                    }
                    db.update("INSERT INTO dbo.AuditoriaIngresoNotas(MatriculaId,AsignacionId,ParcialId,NotaAnterior,NotaNueva,Motivo,UsuarioId) VALUES(?,?,?,?,?,?,?)",
                        n.matriculaId,asignacionId,parcialId,anterior,n.nota,motivo.trim(),usuarioId);
                }
                return new int[]{nuevas,corregidas};
            });
            flash.addFlashAttribute("ok","Notas registradas: "+contadores[0]+". Notas corregidas: "+contadores[1]+". Cambios auditados.");
        } catch(Exception ex) {flash.addFlashAttribute("error","No se guardaron cambios: "+ex.getMessage());}
        return volver;
    }
    private record NotaEntrada(long matriculaId,BigDecimal nota) {}
}
