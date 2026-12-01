package com.siga.web.controller;

import com.siga.web.service.Access;
import java.time.LocalDate;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/docencia/asistencia-cuadricula")
public class AsistenciaCuadriculaController {
    private final JdbcTemplate db;
    private final Access access;
    private final TransactionTemplate tx;
    public AsistenciaCuadriculaController(JdbcTemplate db, Access access, TransactionTemplate tx) {
        this.db=db;this.access=access;this.tx=tx;
    }
    private void permiso(Authentication auth, long asignacionId, boolean escritura) {
        if (escritura) access.require(auth,"ADMINISTRADOR","DOCENTE");
        else access.require(auth,"ADMINISTRADOR","DOCENTE","DIRECTOR");
        if (!access.has(auth,"ADMINISTRADOR","DIRECTOR") && !access.assigned(auth,asignacionId))
            throw new AccessDeniedException("Esta clase no está asignada a su usuario");
        if (escritura && !access.assigned(auth,asignacionId))
            throw new AccessDeniedException("No puede modificar esta clase");
    }
    private List<Map<String,Object>> clase(long id) {
        return db.queryForList("""
            SELECT a.AsignacionId,a.SeccionId, asi.Nombre Asignatura,
                   c.Nombre Curso,s.Nombre Seccion,s.Jornada, y.Nombre Anio
            FROM dbo.AsignacionesDocentes a
            JOIN dbo.Asignaturas asi ON asi.AsignaturaId=a.AsignaturaId
            JOIN dbo.Secciones s ON s.SeccionId=a.SeccionId
            JOIN dbo.Cursos c ON c.CursoId=s.CursoId
            JOIN dbo.AniosAcademicos y ON y.AnioAcademicoId=s.AnioAcademicoId
            WHERE a.AsignacionId=?
            """,id);
    }
    @GetMapping("/{id}")
    public String ver(@PathVariable long id,
            @RequestParam(required=false) LocalDate fecha,
            Authentication auth,Model model) {
        permiso(auth,id,false);
        if(fecha==null) fecha=LocalDate.now();
        var clases=clase(id);
        if(clases.isEmpty()) throw new IllegalArgumentException("Asignación inexistente");
        var clase=clases.get(0);
        var alumnos=db.queryForList("""
            SELECT m.MatriculaId,e.CodigoEstudiante,e.Nombres,e.Apellidos,
                   x.Estado,x.Observacion
            FROM dbo.Matriculas m
            JOIN dbo.Estudiantes e ON e.EstudianteId=m.EstudianteId
            LEFT JOIN dbo.Asistencias x ON x.MatriculaId=m.MatriculaId
                AND x.AsignacionId=? AND x.Fecha=?
            WHERE m.SeccionId=? AND m.Estado=N'ACTIVA'
            ORDER BY e.Apellidos,e.Nombres
            """,id,java.sql.Date.valueOf(fecha),clase.get("SeccionId"));
        model.addAttribute("clase",clase);
        model.addAttribute("fecha",fecha);
        model.addAttribute("filas",alumnos);
        model.addAttribute("editable",access.has(auth,"ADMINISTRADOR","DOCENTE") && access.assigned(auth,id));
        return "asistencia-cuadricula";
    }
    @PostMapping("/{id}")
    public String guardar(@PathVariable long id,@RequestParam LocalDate fecha,
            @RequestParam("matriculaId") List<Long> matriculas,
            @RequestParam(name="presentes",required=false) List<Long> presentes,
            @RequestParam("estadoEspecial") List<String> especiales,
            @RequestParam("observacion") List<String> observaciones,
            Authentication auth, RedirectAttributes flash) {
        permiso(auth,id,true);
        String destino="redirect:/docencia/asistencia-cuadricula/"+id+"?fecha="+fecha;
        try {
            if(matriculas.size()!=especiales.size() || matriculas.size()!=observaciones.size())
                throw new IllegalArgumentException("Lista incompleta");
            var filas=clase(id);
            if(filas.isEmpty()) throw new IllegalArgumentException("Asignación inexistente");
            var permitidas=new HashSet<>(db.queryForList("""
                SELECT m.MatriculaId FROM dbo.Matriculas m
                JOIN dbo.AsignacionesDocentes a ON a.SeccionId=m.SeccionId
                WHERE a.AsignacionId=? AND m.Estado=N'ACTIVA'
                """,Long.class,id));
            if(matriculas.size()!=permitidas.size() || !permitidas.equals(new HashSet<>(matriculas)))
                throw new IllegalArgumentException("La lista de estudiantes no coincide con la sección");
            Set<Long> marcados=presentes==null?Set.of():new HashSet<>(presentes);
            if(!permitidas.containsAll(marcados))throw new IllegalArgumentException("Casillas inválidas");
            var estados=new ArrayList<String>();
            for(int i=0;i<matriculas.size();i++) {
                var x=especiales.get(i);
                if(!Set.of("NORMAL","TARDANZA","JUSTIFICADA").contains(x))
                    throw new IllegalArgumentException("Estado de asistencia inválido");
                if(observaciones.get(i).length()>250)throw new IllegalArgumentException("Observación excede 250 caracteres");
                estados.add(x.equals("NORMAL")?(marcados.contains(matriculas.get(i))?"PRESENTE":"AUSENTE"):x);
            }
            final var dia=java.sql.Date.valueOf(fecha);
            tx.executeWithoutResult(s->{
                for(int i=0;i<matriculas.size();i++) {
                    long m=matriculas.get(i); String estado=estados.get(i),obs=observaciones.get(i);
                    int n=db.update("UPDATE dbo.Asistencias SET Estado=?,Observacion=? WHERE MatriculaId=? AND AsignacionId=? AND Fecha=?",
                            estado,obs,m,id,dia);
                    if(n==0) db.update("INSERT INTO dbo.Asistencias(MatriculaId,AsignacionId,Fecha,Estado,Observacion) VALUES(?,?,?,?,?)",
                            m,id,dia,estado,obs);
                }
            });
            flash.addFlashAttribute("ok","Asistencia guardada para "+matriculas.size()+" estudiantes");
        } catch(Exception ex){flash.addFlashAttribute("error","No se guardó la asistencia: "+ex.getMessage());}
        return destino;
    }
}
