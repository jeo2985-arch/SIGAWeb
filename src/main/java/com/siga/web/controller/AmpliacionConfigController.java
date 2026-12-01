package com.siga.web.controller;

import com.siga.web.service.Access;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.multipart.MultipartFile;

@Controller
@RequestMapping("/ampliacion/admin")
public class AmpliacionConfigController {
 private final JdbcTemplate db;private final Access access;
 public AmpliacionConfigController(JdbcTemplate db,Access access){this.db=db;this.access=access;}
 @GetMapping
 public String inicio(Authentication a,Model m){access.require(a,"ADMINISTRADOR");
  m.addAttribute("institucion",db.queryForMap("SELECT * FROM dbo.ConfiguracionInstitucional WHERE ConfiguracionId=1"));
  m.addAttribute("avisos",db.queryForList("SELECT TOP 30 AvisoId,Titulo,Destino,PublicadoEn FROM dbo.AvisosInstitucionales ORDER BY AvisoId DESC"));
  m.addAttribute("bitacora",db.queryForList("SELECT TOP 30 * FROM dbo.BitacoraSIGA ORDER BY BitacoraId DESC"));
  return "ampliacion-admin";
 }
 @PostMapping("/institucion")
 public String guardar(Authentication a,@RequestParam String nombre,@RequestParam(required=false) String codigo,@RequestParam(required=false) String direccion,@RequestParam(required=false) String telefono,@RequestParam(required=false) String correo,@RequestParam(required=false) String director,@RequestParam(required=false) String secretaria,@RequestParam(required=false) MultipartFile logo,RedirectAttributes flash)throws java.io.IOException{
  access.require(a,"ADMINISTRADOR");if(nombre.isBlank()||nombre.length()>200)throw new IllegalArgumentException("Nombre inválido");
  String img=null;
  if(logo!=null&&!logo.isEmpty()){
   if(logo.getSize()>1024*1024)throw new IllegalArgumentException("Logo superior a 1 MB");
   String tipo=logo.getContentType();if(!"image/png".equals(tipo)&&!"image/jpeg".equals(tipo))throw new IllegalArgumentException("Solo PNG/JPEG");
   byte[] data=logo.getBytes();boolean png=data.length>8 && (data[0]&255)==137 && data[1]==80 && data[2]==78 && data[3]==71;
   boolean jpg=data.length>3 && (data[0]&255)==255 && (data[1]&255)==216 && (data[2]&255)==255;
   if(!png&&!jpg)throw new IllegalArgumentException("Imagen inválida");
   img="data:"+tipo+";base64,"+Base64.getEncoder().encodeToString(data);
  }
  db.update("UPDATE dbo.ConfiguracionInstitucional SET Nombre=?,Codigo=?,Direccion=?,Telefono=?,Correo=?,Director=?,Secretaria=?,LogoBase64=COALESCE(?,LogoBase64),ActualizadoEn=SYSUTCDATETIME() WHERE ConfiguracionId=1",nombre,codigo,direccion,telefono,correo,director,secretaria,img);
  flash.addFlashAttribute("ok","Institución actualizada");return "redirect:/ampliacion/admin";
 }
 @PostMapping("/aviso")
 public String aviso(Authentication a,@RequestParam String titulo,@RequestParam String mensaje,@RequestParam String destino,RedirectAttributes flash){
  access.require(a,"ADMINISTRADOR");if(!Set.of("TODOS","ESTUDIANTE","DOCENTE","ENCARGADO").contains(destino)||titulo.isBlank()||titulo.length()>180||mensaje.isBlank()||mensaje.length()>2000)throw new IllegalArgumentException("Aviso inválido");
  db.update("INSERT INTO dbo.AvisosInstitucionales(Titulo,Mensaje,Destino,PublicadoPor) VALUES(?,?,?,?)",titulo.trim(),mensaje.trim(),destino,access.userId(a));
  flash.addFlashAttribute("ok","Aviso publicado");return "redirect:/ampliacion/admin";
 }
}
