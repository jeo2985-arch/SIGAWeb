package com.siga.web.service;
import java.util.*;
import org.springframework.stereotype.Component;
@Component
public class Modules {
 public record Module(String table, String title, String roles, boolean editable) {
  public boolean permits(Set<String> rolesOfUser) {
   return Arrays.stream(roles.split(",")).anyMatch(rolesOfUser::contains);
  }
 }
 private final LinkedHashMap<String,Module> modules=new LinkedHashMap<>();
 public Modules() {
  add("AniosAcademicos","Años académicos","ADMINISTRADOR,SECRETARIA",true);
  add("Cursos","Cursos","ADMINISTRADOR,SECRETARIA",true);
  add("Secciones","Secciones","ADMINISTRADOR,SECRETARIA",true);
  add("Asignaturas","Asignaturas","ADMINISTRADOR,SECRETARIA",true);
  add("Estudiantes","Estudiantes","ADMINISTRADOR,SECRETARIA,DIRECTOR",true);
  add("Docentes","Docentes","ADMINISTRADOR,SECRETARIA,DIRECTOR",true);
  add("Matriculas","Matrículas","ADMINISTRADOR,SECRETARIA,DIRECTOR",true);
  add("AsignacionesDocentes","Asignaciones docentes","ADMINISTRADOR,SECRETARIA,DIRECTOR",true);
  add("Parciales","Parciales","ADMINISTRADOR,SECRETARIA,DIRECTOR",true);
  add("Calificaciones","Calificaciones (usar cuadrícula)","ADMINISTRADOR,DIRECTOR",false);
  add("Asistencias","Asistencias (usar Mis clases)","ADMINISTRADOR,DIRECTOR",false);
  add("PeriodosExamenes","Períodos de exámenes","ADMINISTRADOR,SECRETARIA,DIRECTOR",true);
  add("ConceptosCobro","Conceptos de cobro","ADMINISTRADOR,TESORERIA",true);
  add("CuentasPorCobrar","Cuentas por cobrar","ADMINISTRADOR,TESORERIA",true);
  add("Pagos","Pagos (solo consulta)","ADMINISTRADOR,TESORERIA",false);
  add("DetallePagos","Aplicaciones de pagos (solo consulta)","ADMINISTRADOR,TESORERIA",false);
  add("AlertasFinancieras","Alertas financieras","ADMINISTRADOR,TESORERIA,DIRECTOR",false);
  add("Usuarios","Usuarios","ADMINISTRADOR",false);
  add("UsuarioRoles","Asignación de roles","ADMINISTRADOR",false);
  add("Roles","Roles (solo consulta)","ADMINISTRADOR",false);
 }
 private void add(String table,String title,String roles,boolean editable){modules.put(table,new Module(table,title,roles,editable));}
 public Collection<Module> all(){return modules.values();}
 public Module find(String name){return modules.get(name);}
}
