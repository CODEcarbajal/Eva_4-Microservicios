package com.tecsup.services;

import com.tecsup.client.ClienteFeignClient;
import com.tecsup.dto.ClienteResumenDTO;
import com.tecsup.dto.PedidoDTO;
import com.tecsup.exception.ResourceNotFoundException;
import com.tecsup.model.DetallePedido;
import com.tecsup.model.Pedido;
import com.tecsup.repository.PedidoRepository;
import feign.FeignException;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Service
@Transactional
public class PedidoService {
    private final PedidoRepository repository;
    private final ClienteFeignClient clienteFeignClient;
    private final CircuitBreaker clienteCircuitBreaker;

    public PedidoService(PedidoRepository repository, ClienteFeignClient clienteFeignClient,
                         CircuitBreaker clienteCircuitBreaker) {
        this.repository = repository;
        this.clienteFeignClient = clienteFeignClient;
        this.clienteCircuitBreaker = clienteCircuitBreaker;
    }

    @Transactional(readOnly = true)
    public List<Pedido> listar() { return repository.findAll(); }

    @Transactional(readOnly = true)
    public Pedido obtener(Long id) {
        return repository.findById(id).orElseThrow(
            () -> new ResourceNotFoundException("Pedido no encontrado con id: " + id));
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public ClienteResumenDTO obtenerCliente(Long idPedido) {
        Long idCliente = obtener(idPedido).getIdCliente();
        try {
            return clienteCircuitBreaker.executeSupplier(() -> clienteFeignClient.obtener(idCliente));
        } catch (FeignException.NotFound ex) {
            throw new ResourceNotFoundException("Cliente no encontrado con id: " + idCliente);
        } catch (FeignException | CallNotPermittedException ex) {
            return clienteNoDisponible(idCliente);
        }
    }

    private ClienteResumenDTO clienteNoDisponible(Long idCliente) {
        return new ClienteResumenDTO(idCliente, null, null, null, false,
            "Datos del cliente temporalmente no disponibles");
    }

    public Pedido guardar(PedidoDTO dto) {
        Pedido pedido = new Pedido();
        aplicar(pedido, dto);
        return repository.save(pedido);
    }

    public Pedido actualizar(Long id, PedidoDTO dto) {
        Pedido pedido = obtener(id);
        aplicar(pedido, dto);
        return repository.save(pedido);
    }

    private void aplicar(Pedido pedido, PedidoDTO dto) {
        pedido.setFecha(dto.fecha());
        pedido.setIdCliente(dto.idCliente());
        if (dto.estado() != null) pedido.setEstado(dto.estado());
        if (pedido.getDetalles() == null) pedido.setDetalles(new ArrayList<>());
        pedido.getDetalles().clear();
        BigDecimal total = BigDecimal.ZERO;
        for (var item : dto.detalles()) {
            DetallePedido detalle = new DetallePedido();
            detalle.setIdPlato(item.idPlato());
            detalle.setCantidad(item.cantidad());
            detalle.setPrecio(item.precio());
            detalle.setPedido(pedido);
            pedido.getDetalles().add(detalle);
            total = total.add(BigDecimal.valueOf(item.precio())
                .multiply(BigDecimal.valueOf(item.cantidad())));
        }
        pedido.setTotal(total.doubleValue());
    }

    public void eliminar(Long id) { repository.delete(obtener(id)); }
}
