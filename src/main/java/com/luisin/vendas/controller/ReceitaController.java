package com.luisin.vendas.controller;

import com.luisin.vendas.service.ReceitaService;
import com.luisin.vendas.service.ReceitaService.ReceitaDoDia;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
public class ReceitaController {

    private final ReceitaService service;

    public ReceitaController(ReceitaService service) {
        this.service = service;
    }

    // ===== BLOCO 1: receita_do_dia (data no formato 2026-12-23) =====
    @GetMapping("/vendas/receita")
    public ReceitaDoDia receita(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate data) {
        return service.consultar(data);
    }
}