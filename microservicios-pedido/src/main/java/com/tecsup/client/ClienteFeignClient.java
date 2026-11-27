package com.tecsup.client;

import com.tecsup.dto.ClienteResumenDTO;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = "cliente-service", path = "/api/clientes")
public interface ClienteFeignClient {
    @GetMapping("/{id}")
    ClienteResumenDTO obtener(@PathVariable("id") Long id);
}
