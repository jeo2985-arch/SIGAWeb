package com.siga.web.service;

import java.sql.*;
import java.time.*;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CrudService {
 public record Field(String name, String type, boolean nullable, boolean identity, boolean primary, int maxLength) {}
 private final JdbcTemplate db;
 private final Modules modules;
 public CrudService(JdbcTemplate db, Modules modules){this.db=db;this.modules=modules;}
 public Modules.Module module(String table) {
  var m=modules.find(table); if(m==null) throw new IllegalArgumentException("Módulo no permitido");return m;
 }
 public List<Field> fields(String table){module(table);
  var sql="SELECT c.name,ty.name,c.is_nullable,c.is_identity,CASE WHEN pk.column_id IS NULL THEN 0 ELSE 1 END AS is_pk,c.max_length FROM sys.columns c JOIN sys.tables t ON c.object_id=t.object_id JOIN sys.schemas s ON s.schema_id=t.schema_id JOIN sys.types ty ON c.user_type_id=ty.user_type_id LEFT JOIN (SELECT ic.object_id,ic.column_id FROM sys.indexes i JOIN sys.index_columns ic ON ic.object_id=i.object_id AND ic.index_id=i.index_id WHERE i.is_primary_key=1) pk ON pk.object_id=c.object_id AND pk.column_id=c.column_id WHERE s.name='dbo' AND t.name=? ORDER BY c.column_id";
  return db.query(sql,(r,i)->new Field(r.getString(1),r.getString(2),r.getBoolean(3),r.getBoolean(4),r.getBoolean(5),r.getInt(6)),table);
 }
 private String safe(String name){if(!name.matches("[A-Za-z][A-Za-z0-9]*"))throw new IllegalArgumentException("Identificador inválido");return "["+name+"]";}
 public String primary(String table){return fields(table).stream().filter(Field::primary).map(Field::name).findFirst().orElseThrow();}
 public List<Map<String,Object>> list(String table){module(table);String id=primary(table);if(table.equals("Usuarios"))return db.queryForList("SELECT TOP (150) UsuarioId,NombreCompleto,Correo,Activo,CreadoEn FROM dbo.Usuarios ORDER BY UsuarioId DESC");return db.queryForList("SELECT TOP (150) * FROM dbo."+safe(table)+" ORDER BY "+safe(id)+" DESC");}
 public Map<String,Object> get(String table,Long id){module(table);var list=db.queryForList("SELECT * FROM dbo."+safe(table)+" WHERE "+safe(primary(table))+"=?",id);return list.isEmpty()?Map.of():list.get(0);}
 public List<Map<String,Object>> lookup(String table){module(table);return db.queryForList("SELECT TOP (200) * FROM dbo."+safe(table));}
 private Object convert(Field f,String raw){if(raw==null || raw.isBlank())return null;
  return switch(f.type().toLowerCase()){
   case "int","smallint","tinyint" -> Integer.valueOf(raw);
   case "bigint" -> Long.valueOf(raw);
   case "decimal","numeric","money","smallmoney" -> new java.math.BigDecimal(raw);
   case "bit" -> "true".equalsIgnoreCase(raw) || "1".equals(raw) || "on".equals(raw);
   case "date" -> java.sql.Date.valueOf(raw);
   case "datetime2","datetime","smalldatetime" -> java.sql.Timestamp.valueOf(raw.length()==10?raw+" 00:00:00":raw.replace('T',' '));
   default -> raw;
  };
 }
 @Transactional public void save(String table,Long id,Map<String,String> submitted){
  var m=module(table);if(!m.editable())throw new IllegalArgumentException("Solo lectura");
  var cols=fields(table).stream().filter(f->!f.identity()&&!f.primary()&&!f.name().equalsIgnoreCase("PasswordHash")&&!f.name().equalsIgnoreCase("UsuarioId")&&!f.name().equalsIgnoreCase("Anulado")).filter(f->submitted.containsKey(f.name())).toList();
  if(cols.isEmpty())throw new IllegalArgumentException("No hay campos para guardar");
  List<Object> vals=new ArrayList<>();for(var f:cols)vals.add(convert(f,submitted.get(f.name())));
  if(id==null){String fields=cols.stream().map(f->safe(f.name())).collect(Collectors.joining(","));String qm=String.join(",",Collections.nCopies(cols.size(),"?"));db.update("INSERT INTO dbo."+safe(table)+" ("+fields+") VALUES("+qm+")",vals.toArray());}
  else {String assignments=cols.stream().map(f->safe(f.name())+"=?").collect(Collectors.joining(","));vals.add(id);int n=db.update("UPDATE dbo."+safe(table)+" SET "+assignments+" WHERE "+safe(primary(table))+"=?",vals.toArray());if(n==0)throw new IllegalArgumentException("Registro inexistente");}
 }
 public List<Map<String,Object>> report(String view){if(!Set.of("vw_EstadoCuenta","vw_AlertasExamenHoy","vw_EstudiantesMatriculados","vw_ReporteCalificaciones","vw_ResumenPagos").contains(view)) throw new IllegalArgumentException("Vista no permitida");return db.queryForList("SELECT TOP (1000) * FROM dbo."+safe(view));}
 public Map<String,Object> summary(){var m=new LinkedHashMap<String,Object>();for(String t:List.of("Estudiantes","Docentes","Matriculas","CuentasPorCobrar","Pagos"))m.put(t,db.queryForObject("SELECT COUNT(*) FROM dbo."+safe(t),Integer.class));return m;}
 public List<Map<String,Object>> overdue(){return db.queryForList("SELECT TOP (200) * FROM dbo.vw_EstadoCuenta WHERE SaldoPendiente>0 AND FechaVencimiento<CAST(GETDATE() AS date) ORDER BY FechaVencimiento");}
}
