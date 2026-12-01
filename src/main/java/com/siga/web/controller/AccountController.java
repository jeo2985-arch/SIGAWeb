package com.siga.web.controller;
import com.siga.web.service.Access;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
@Controller
@RequestMapping("/usuarios")
public class AccountController {
 private final JdbcTemplate db;private final Access access;private final PasswordEncoder encoder;
 public AccountController(JdbcTemplate db,Access a,PasswordEncoder p){this.db=db;this.access=a;this.encoder=p;}
 @GetMapping public String index(Model model,Authentication auth){access.require(auth,"ADMINISTRADOR");model.addAttribute("usuarios",db.queryForList("SELECT u.UsuarioId,u.NombreCompleto,u.Correo,u.Activo, STRING_AGG(r.Nombre,', ') Roles FROM dbo.Usuarios u LEFT JOIN dbo.UsuarioRoles ur ON ur.UsuarioId=u.UsuarioId LEFT JOIN dbo.Roles r ON r.RolId=ur.RolId GROUP BY u.UsuarioId,u.NombreCompleto,u.Correo,u.Activo ORDER BY u.UsuarioId"));model.addAttribute("roles",db.queryForList("SELECT RolId,Nombre FROM dbo.Roles"));return "usuarios";}
 @PostMapping("/nuevo") public String newUser(@RequestParam String nombre,@RequestParam String correo,@RequestParam String clave,@RequestParam int rol,Authentication auth,RedirectAttributes flash){access.require(auth,"ADMINISTRADOR");try{if(clave.length()<12)throw new IllegalArgumentException("La contraseña necesita 12 caracteres");var valid=db.queryForObject("SELECT COUNT(*) FROM dbo.Roles WHERE RolId=?",Integer.class,rol);if(valid!=1)throw new IllegalArgumentException("Rol inválido");db.update("INSERT INTO dbo.Usuarios(NombreCompleto,Correo,PasswordHash,Activo) VALUES(?,?,?,1)",nombre,correo,encoder.encode(clave));db.update("INSERT INTO dbo.UsuarioRoles(UsuarioId,RolId) SELECT UsuarioId,? FROM dbo.Usuarios WHERE Correo=?",rol,correo);flash.addFlashAttribute("ok","Usuario creado");}catch(Exception e){flash.addFlashAttribute("error",e.getMessage());}return "redirect:/usuarios";}
 @PostMapping("/{id}/rol") public String role(@PathVariable int id,@RequestParam int rol,Authentication auth,RedirectAttributes flash){access.require(auth,"ADMINISTRADOR");db.update("INSERT INTO dbo.UsuarioRoles(UsuarioId,RolId) SELECT ?,? WHERE EXISTS(SELECT 1 FROM dbo.Usuarios WHERE UsuarioId=?) AND EXISTS(SELECT 1 FROM dbo.Roles WHERE RolId=?) AND NOT EXISTS(SELECT 1 FROM dbo.UsuarioRoles WHERE UsuarioId=? AND RolId=?)",id,rol,id,rol,id,rol);flash.addFlashAttribute("ok","Rol asignado");return "redirect:/usuarios";}
}
