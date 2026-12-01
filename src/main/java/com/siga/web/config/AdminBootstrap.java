package com.siga.web.config;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
@Component
public class AdminBootstrap implements ApplicationRunner {
 private final JdbcTemplate db; private final PasswordEncoder encoder;
 @Value("${siga.admin.email:}") private String email;
 @Value("${siga.admin.password:}") private String password;
 @Value("${siga.admin.name:Administrador SIGA}") private String name;
 public AdminBootstrap(JdbcTemplate db, PasswordEncoder encoder){this.db=db;this.encoder=encoder;}
 @Override public void run(ApplicationArguments args) {
  if(email.isBlank() || password.isBlank()) return;
  if(password.length()<12) throw new IllegalStateException("ADMIN_PASSWORD debe tener al menos 12 caracteres");
  if(db.queryForObject("SELECT COUNT(*) FROM dbo.Usuarios WHERE LOWER(Correo)=LOWER(?)",Integer.class,email)>0) return;
  db.update("INSERT INTO dbo.Usuarios(NombreCompleto,Correo,PasswordHash,Activo) VALUES(?,?,?,1)",name,email,encoder.encode(password));
  db.update("INSERT INTO dbo.UsuarioRoles(UsuarioId,RolId) SELECT u.UsuarioId,r.RolId FROM dbo.Usuarios u CROSS JOIN dbo.Roles r WHERE LOWER(u.Correo)=LOWER(?) AND r.Nombre='ADMINISTRADOR'",email);
 }
}
