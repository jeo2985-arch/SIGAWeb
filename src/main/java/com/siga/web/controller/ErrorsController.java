package com.siga.web.controller;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.stereotype.Controller;
@ControllerAdvice
@Controller
public class ErrorsController {
 @ExceptionHandler({AccessDeniedException.class}) public String forbidden(Model model){model.addAttribute("message","No tienes permisos para esta acción.");return "problem";}
 @ExceptionHandler({IllegalArgumentException.class}) public String invalid(IllegalArgumentException e,Model model){model.addAttribute("message",e.getMessage());return "problem";}
}
