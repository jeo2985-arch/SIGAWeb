package com.siga.web.service;

import java.util.*;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** Catálogos de claves foráneas y presentación de referencias. */
@Service
public class FormOptionsService {
    public record Choice(String id,String label) {}
    private final JdbcTemplate db;
    private final CrudService crud;
    public FormOptionsService(JdbcTemplate db, CrudService crud){this.db=db;this.crud=crud;}
    private static final Map<String,String> LABELS=Map.ofEntries(
        Map.entry("Estudiantes","CONCAT(CodigoEstudiante, ' — ', Nombres, ' ', Apellidos)"),
        Map.entry("Docentes","CONCAT(COALESCE(Identidad,''), ' — ', Nombres, ' ', Apellidos)"),
        Map.entry("Cursos","Nombre"), Map.entry("AniosAcademicos","Nombre"),
        Map.entry("Asignaturas","CONCAT(Codigo, ' — ', Nombre)"),
        Map.entry("Roles","Nombre"),Map.entry("Usuarios","CONCAT(NombreCompleto, ' — ', Correo)"),
        Map.entry("ConceptosCobro","Nombre"),Map.entry("Parciales","CONCAT(Numero, ' — ', Nombre)"),
        Map.entry("Secciones","CONCAT((SELECT Nombre FROM dbo.Cursos WHERE CursoId=t.CursoId),' / ',t.Nombre,' / ',t.Jornada,' / ',(SELECT Nombre FROM dbo.AniosAcademicos WHERE AnioAcademicoId=t.AnioAcademicoId))"),
        Map.entry("Matriculas","CONCAT((SELECT CONCAT(Nombres,' ',Apellidos) FROM dbo.Estudiantes WHERE EstudianteId=t.EstudianteId),' / Matrícula #',t.MatriculaId)"),
        Map.entry("AsignacionesDocentes","CONCAT((SELECT Nombre FROM dbo.Asignaturas WHERE AsignaturaId=t.AsignaturaId),' / ', (SELECT CONCAT(Nombres,' ',Apellidos) FROM dbo.Docentes WHERE DocenteId=t.DocenteId),' / ',t.AsignacionId)"),
        Map.entry("CuentasPorCobrar","CONCAT('Cuenta #',CuentaId, ' — L ',Monto)"),
        Map.entry("PeriodosExamenes","Nombre")
    );
    private record Ref(String column,String referenced,String primary) {}
    private List<Ref> refs(String table){
        crud.module(table);
        return db.query("""
            SELECT pc.name,rt.name,rc.name FROM sys.foreign_key_columns fc
            JOIN sys.tables pt ON pt.object_id=fc.parent_object_id
            JOIN sys.columns pc ON pc.object_id=pt.object_id AND pc.column_id=fc.parent_column_id
            JOIN sys.tables rt ON rt.object_id=fc.referenced_object_id
            JOIN sys.columns rc ON rc.object_id=rt.object_id AND rc.column_id=fc.referenced_column_id
            WHERE SCHEMA_NAME(pt.schema_id)='dbo' AND pt.name=?
            """,(r,i)->new Ref(r.getString(1),r.getString(2),r.getString(3)),table);
    }
    private String safe(String str){if(!str.matches("[A-Za-z][A-Za-z0-9]*"))throw new IllegalArgumentException("Campo no válido");return "["+str+"]";}
    public Map<String,List<Choice>> forTable(String table){
        Map<String,List<Choice>> result=new LinkedHashMap<>();
        for(Ref ref:refs(table)){
            String expr=LABELS.getOrDefault(ref.referenced,"CAST(t."+safe(ref.primary)+" AS nvarchar(40))");
            String sql="SELECT TOP (500) CAST(t."+safe(ref.primary)+" AS nvarchar(40)) AS optionId,CAST("+expr+" AS nvarchar(500)) AS optionLabel FROM dbo."+safe(ref.referenced)+" t ORDER BY optionLabel";
            result.put(ref.column,db.query(sql,(rs,n)->new Choice(rs.getString("optionId"),rs.getString("optionLabel"))));
        }
        return result;
    }
    public Set<String> requiredFields(String table){return crud.fields(table).stream().filter(f->!f.nullable()&&!f.identity()&&!f.primary()).map(CrudService.Field::name).collect(Collectors.toSet());}
    public void validate(String table,Map<String,String> values){
        for(Ref ref:refs(table)){
            String value=values.get(ref.column);
            if(value==null || value.isBlank())continue;
            if(!value.matches("[0-9]+"))throw new IllegalArgumentException("Selección no válida para "+ref.column);
            Integer exists=db.queryForObject("SELECT COUNT(*) FROM dbo."+safe(ref.referenced)+" WHERE "+safe(ref.primary)+"=?",Integer.class,Long.parseLong(value));
            if(exists==null || exists==0)throw new IllegalArgumentException("El registro relacionado de "+ref.column+" no existe");
        }
        // Una sección debe ser única por curso, año, nombre y jornada (también lo garantiza SQL).
        if(table.equals("CuentasPorCobrar")){
            String periodo=values.get("PeriodoMes");
            if(periodo!=null && !periodo.isBlank() && !periodo.endsWith("-01"))
                throw new IllegalArgumentException("El mes de colegiatura debe indicar el primer día del mes");
        }
    }
    public List<Map<String,Object>> displayRows(String table,List<Map<String,Object>> rows){
        var references=refs(table);
        Map<String,Map<String,String>> dictionary=new HashMap<>();
        for(Ref ref:references){
            Map<String,String> choices=new HashMap<>();
            for(Choice c:forTableSingle(ref))choices.put(c.id(),c.label());
            dictionary.put(ref.column,choices);
        }
        var displayed=new ArrayList<Map<String,Object>>();
        for(var row:rows){
            var copy=new LinkedHashMap<String,Object>(row);
            for(var entry:dictionary.entrySet()){
                Object val=copy.get(entry.getKey());
                if(val!=null)copy.put(entry.getKey(),entry.getValue().getOrDefault(val.toString(),val.toString()));
            }
            copy.remove("PasswordHash");
            displayed.add(copy);
        }
        return displayed;
    }
    private List<Choice> forTableSingle(Ref ref){
        String expr=LABELS.getOrDefault(ref.referenced,"CAST(t."+safe(ref.primary)+" AS nvarchar(40))");
        return db.query("SELECT TOP (1000) CAST(t."+safe(ref.primary)+" AS nvarchar(40)) AS optionId,CAST("+expr+" AS nvarchar(500)) AS optionLabel FROM dbo."+safe(ref.referenced)+" t",(r,i)->new Choice(r.getString(1),r.getString(2)));
    }
}
