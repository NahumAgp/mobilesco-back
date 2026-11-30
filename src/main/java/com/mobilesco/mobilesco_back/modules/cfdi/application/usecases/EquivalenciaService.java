package com.mobilesco.mobilesco_back.modules.cfdi.application.usecases;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mobilesco.mobilesco_back.modules.cfdi.domain.models.EstadosCfdi;
import com.mobilesco.mobilesco_back.modules.cfdi.domain.models.FacturaCfdiConceptoModel;
import com.mobilesco.mobilesco_back.modules.cfdi.domain.models.InsumoProveedorEquivalenciaModel;
import com.mobilesco.mobilesco_back.modules.cfdi.infrastructure.in.api.dtos.CfdiDtos;
import com.mobilesco.mobilesco_back.modules.cfdi.infrastructure.out.persistence.repositories.InsumoProveedorEquivalenciaRepository;
import com.mobilesco.mobilesco_back.modules.insumo.domain.models.InsumoModel;
import com.mobilesco.mobilesco_back.modules.proveedor.domain.models.ProveedorModel;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ResourceNotFoundException;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ValidationException;
import com.mobilesco.mobilesco_back.modules.unidadmedida.domain.models.UnidadMedidaModel;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class EquivalenciaService {

    private final InsumoProveedorEquivalenciaRepository repository;
    private final CfdiAuditoria auditoria;

    /**
     * Guarda la equivalencia confirmada por una persona. Si ya existe una activa idéntica se reutiliza;
     * si la activa apunta a otro insumo o presentación, se conserva como REEMPLAZADA (historial).
     */
    @Transactional
    public InsumoProveedorEquivalenciaModel registrar(ProveedorModel proveedor, FacturaCfdiConceptoModel concepto,
            InsumoModel insumo, UnidadMedidaModel unidad, BigDecimal factor) {
        String usuario = auditoria.usuarioActual();
        String claveActiva = InsumoProveedorEquivalenciaModel.claveActiva(proveedor.getId(), concepto.getClaveBusqueda());
        var existente = repository.findByClaveActivaForUpdate(claveActiva);
        if (existente.isPresent()) {
            InsumoProveedorEquivalenciaModel actual = existente.get();
            if (actual.getInsumo().getId().equals(insumo.getId())
                    && actual.getUnidadCompra().getId() == unidad.getId()
                    && actual.getFactorConversion().compareTo(factor) == 0) {
                return actual;
            }
            actual.retirar(EstadosCfdi.EQUIVALENCIA_REEMPLAZADA, usuario);
            repository.saveAndFlush(actual);
            InsumoProveedorEquivalenciaModel nueva = repository.save(nueva(proveedor, concepto, insumo, unidad, factor, claveActiva, usuario));
            actual.setReemplazadaPor(nueva);
            repository.save(actual);
            return nueva;
        }
        return repository.save(nueva(proveedor, concepto, insumo, unidad, factor, claveActiva, usuario));
    }

    @Transactional(readOnly = true)
    public Page<CfdiDtos.Equivalencia> buscar(Long proveedorId, Long insumoId, String estado, String busqueda, Pageable pageable) {
        return repository.buscar(proveedorId, insumoId, limpiar(estado), limpiar(busqueda), pageable)
                .map(CfdiMapper::equivalencia);
    }

    @Transactional
    public CfdiDtos.Equivalencia desactivar(Long id) {
        InsumoProveedorEquivalenciaModel equivalencia = repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Equivalencia no encontrada con id: " + id));
        if (!equivalencia.activa()) {
            throw new ValidationException("La equivalencia ya no está activa");
        }
        equivalencia.retirar(EstadosCfdi.EQUIVALENCIA_INACTIVA, auditoria.usuarioActual());
        return CfdiMapper.equivalencia(repository.save(equivalencia));
    }

    private InsumoProveedorEquivalenciaModel nueva(ProveedorModel proveedor, FacturaCfdiConceptoModel concepto,
            InsumoModel insumo, UnidadMedidaModel unidad, BigDecimal factor, String claveActiva, String usuario) {
        InsumoProveedorEquivalenciaModel equivalencia = new InsumoProveedorEquivalenciaModel();
        equivalencia.setProveedor(proveedor);
        equivalencia.setInsumo(insumo);
        equivalencia.setUnidadCompra(unidad);
        equivalencia.setFactorConversion(factor);
        equivalencia.setCodigoExterno(concepto.getNoIdentificacion());
        equivalencia.setClaveProdServ(concepto.getClaveProdServ());
        equivalencia.setClaveUnidad(concepto.getClaveUnidad());
        equivalencia.setDescripcionExterna(concepto.getDescripcion());
        equivalencia.setClaveBusqueda(concepto.getClaveBusqueda());
        equivalencia.setClaveActiva(claveActiva);
        equivalencia.setEstado(EstadosCfdi.EQUIVALENCIA_ACTIVA);
        equivalencia.setAprobadoPor(usuario);
        equivalencia.setFechaAprobacion(LocalDateTime.now());
        return equivalencia;
    }

    private static String limpiar(String valor) {
        if (valor == null) return null;
        String limpio = valor.trim();
        return limpio.isEmpty() ? null : limpio;
    }
}
