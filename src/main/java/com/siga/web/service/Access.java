package com.siga.web.service;
import java.util.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.jdbc.core.JdbcTemplate;
@Service
public class Access {
 private final JdbcTemplate db;
 public Access(JdbcTemplate db){this.db=db;}
 public Set<String> roles(Authentication auth){Set<String> roles=new HashSet<>();if(auth!=null)auth.getAuthorities().forEach(a->{if(a.getAuthority().startsWith("ROLE_"))roles.add(a.getAuthority().substring(5));});return roles;}
 public boolean has(Authentication auth,String... allowed){return Arrays.stream(allowed).anyMatch(roles(auth)::contains);}
 public void require(Authentication auth,String... allowed){if(!has(auth,allowed))throw new AccessDeniedException("Sin permiso");}
 public int userId(Authentication auth){return db.queryForObject("SELECT UsuarioId FROM dbo.Usuarios WHERE Correo=?",Integer.class,auth.getName());}
 public boolean assigned(Authentication auth,long asignacion){if(has(auth,"ADMINISTRADOR"))return true;return db.queryForObject("SELECT COUNT(*) FROM dbo.AsignacionesDocentes a JOIN dbo.Docentes d ON d.DocenteId=a.DocenteId WHERE a.AsignacionId=? AND d.UsuarioId=?",Integer.class,asignacion,userId(auth))>0;}
}
