package com.mobilesco.mobilesco_back.modules.modelo.application.usecases;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.mobilesco.mobilesco_back.modules.imagen.application.usecases.AlmacenamientoImagenesService;
import com.mobilesco.mobilesco_back.modules.imagen.domain.models.ImagenModel;
import com.mobilesco.mobilesco_back.modules.modelo.domain.models.ModeloModel;
import com.mobilesco.mobilesco_back.modules.modelo.infrastructure.in.api.dtos.ModeloEliminacionDTO;
import com.mobilesco.mobilesco_back.modules.modelo.infrastructure.out.persistence.repositories.ModeloRepository;
import com.mobilesco.mobilesco_back.modules.nivel.domain.models.NivelModel;
import com.mobilesco.mobilesco_back.modules.nivel.infrastructure.out.persistence.repositories.NivelInsumoRepository;
import com.mobilesco.mobilesco_back.modules.nivel.infrastructure.out.persistence.repositories.NivelOperacionRepository;
import com.mobilesco.mobilesco_back.modules.nivel.infrastructure.out.persistence.repositories.NivelRepository;
import com.mobilesco.mobilesco_back.modules.producto.domain.models.ProductoModel;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.out.persistence.repositories.ProductoRepository;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.BadRequestException;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.NotFoundException;

import jakarta.persistence.EntityManager;

/**
 * Eliminar un modelo sin importar cuántos productos tenga: se borran con sus variantes, BOM, operaciones,
 * complementos e imágenes. Solo se impide si algún producto ya tuvo movimientos que deben conservarse
 * (pedidos de venta, cotizaciones, órdenes de producción o inventario de producto terminado); en ese caso el
 * modelo se puede quitar de la lista: queda inactivo, con sus productos inactivos, y no vuelve a listarse.
 */
@Service
public class ModeloEliminacionService {

    private static final Logger log = LoggerFactory.getLogger(ModeloEliminacionService.class);

    private final ModeloRepository modeloRepository;
    private final ProductoRepository productoRepository;
    private final NivelRepository nivelRepository;
    private final NivelInsumoRepository nivelInsumoRepository;
    private final NivelOperacionRepository nivelOperacionRepository;
    private final AlmacenamientoImagenesService almacenamientoImagenesService;
    private final JdbcTemplate jdbc;
    private final EntityManager em;

    public ModeloEliminacionService(ModeloRepository modeloRepository,
                                    ProductoRepository productoRepository,
                                    NivelRepository nivelRepository,
                                    NivelInsumoRepository nivelInsumoRepository,
                                    NivelOperacionRepository nivelOperacionRepository,
                                    AlmacenamientoImagenesService almacenamientoImagenesService,
                                    JdbcTemplate jdbc,
                                    EntityManager em) {
        this.modeloRepository = modeloRepository;
        this.productoRepository = productoRepository;
        this.nivelRepository = nivelRepository;
        this.nivelInsumoRepository = nivelInsumoRepository;
        this.nivelOperacionRepository = nivelOperacionRepository;
        this.almacenamientoImagenesService = almacenamientoImagenesService;
        this.jdbc = jdbc;
        this.em = em;
    }

    @Transactional(readOnly = true)
    public ModeloEliminacionDTO revisar(Long id) {
        obtener(id);
        long productos = contar("SELECT COUNT(*) FROM producto WHERE producto_base_id = ?", id);
        long pedidos = contar("""
                SELECT COUNT(DISTINCT d.pedido_venta_id) FROM pedido_venta_detalle d
                JOIN producto p ON p.id = d.producto_id WHERE p.producto_base_id = ?""", id);
        long cotizaciones = contar("""
                SELECT COUNT(DISTINCT d.cotizacion_id) FROM cotizacion_detalle d
                JOIN producto p ON p.id = d.producto_id WHERE p.producto_base_id = ?""", id);
        long ordenes = contar("""
                SELECT COUNT(DISTINCT d.orden_produccion_id) FROM orden_produccion_detalle d
                JOIN producto p ON p.id = d.producto_id WHERE p.producto_base_id = ?""", id);
        long inventario = contar("""
                SELECT COUNT(*) FROM inventario_producto_terminado i
                JOIN producto p ON p.id = i.producto_id WHERE p.producto_base_id = ?""", id);
        boolean puedeEliminar = pedidos == 0 && cotizaciones == 0 && ordenes == 0 && inventario == 0;
        return new ModeloEliminacionDTO(id, productos, pedidos, cotizaciones, ordenes, inventario, puedeEliminar);
    }

    /** Borra el modelo con todos sus productos. Falla si alguno ya tuvo movimientos. */
    @Transactional
    public void eliminar(Long id) {
        ModeloModel modelo = obtener(id);
        ModeloEliminacionDTO revision = revisar(id);
        if (!revision.puedeEliminar()) {
            throw new BadRequestException(
                    "No se puede eliminar el modelo porque tiene " + describirMovimientos(revision)
                            + ". Puedes quitarlo de la lista: quedará inactivo y conservará su historial.");
        }

        List<ProductoModel> productos = productoRepository.findByModeloId(id);
        List<Long> productoIds = productos.stream().map(ProductoModel::getId).toList();
        List<String> imagenes = new ArrayList<>();
        productos.forEach(producto -> producto.getImagenes().stream()
                .map(ImagenModel::getUrl)
                .filter(Objects::nonNull)
                .forEach(imagenes::add));
        if (modelo.getUrlImagen() != null) {
            imagenes.add(modelo.getUrlImagen());
        }

        List<NivelModel> niveles = nivelRepository.findByModeloIdOrderByCodigoAsc(id);
        // Las hojas de costos importadas son historial de la carga: se conservan sin la liga al producto.
        productoIds.forEach(productoId -> {
            jdbc.update("UPDATE costo_referencia_catalogo SET producto_id = NULL WHERE producto_id = ?", productoId);
            jdbc.update("UPDATE costo_fuente_hoja SET producto_id = NULL WHERE producto_id = ?", productoId);
        });
        niveles.forEach(nivel -> {
            jdbc.update("UPDATE costo_referencia_catalogo SET nivel_id = NULL WHERE nivel_id = ?", nivel.getId());
            jdbc.update("UPDATE costo_fuente_renglon SET nivel_id = NULL WHERE nivel_id = ?", nivel.getId());
        });

        productoRepository.deleteAll(productos);
        em.flush();
        niveles.forEach(nivel -> {
            nivelInsumoRepository.deleteByNivelId(nivel.getId());
            nivelOperacionRepository.deleteByNivelId(nivel.getId());
        });
        nivelRepository.deleteByModeloId(id);
        modeloRepository.delete(modelo);
        em.flush();

        borrarArchivosAlConfirmar(productoIds, imagenes);
    }

    /** Lo quita de la lista sin borrarlo: queda inactivo, igual que sus productos, y conserva sus movimientos. */
    @Transactional
    public void quitarDeLista(Long id) {
        ModeloModel modelo = obtener(id);
        modelo.setActivo(false);
        modelo.setEliminado(true);
        modeloRepository.save(modelo);
        productoRepository.findByModeloId(id).forEach(producto -> producto.setActivo(false));
    }

    private ModeloModel obtener(Long id) {
        return modeloRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Modelo no encontrado con ID: " + id));
    }

    private long contar(String sql, Long id) {
        Long total = jdbc.queryForObject(sql, Long.class, id);
        return total == null ? 0 : total;
    }

    static String describirMovimientos(ModeloEliminacionDTO revision) {
        List<String> partes = new ArrayList<>();
        agregar(partes, revision.pedidosVenta(), "pedido de venta", "pedidos de venta");
        agregar(partes, revision.cotizaciones(), "cotización", "cotizaciones");
        agregar(partes, revision.ordenesProduccion(), "orden de producción", "órdenes de producción");
        agregar(partes, revision.inventarioTerminado(), "registro de producto terminado", "registros de producto terminado");
        if (partes.size() <= 1) {
            return String.join("", partes);
        }
        return String.join(", ", partes.subList(0, partes.size() - 1)) + " y " + partes.get(partes.size() - 1);
    }

    private static void agregar(List<String> partes, long cantidad, String singular, String plural) {
        if (cantidad > 0) {
            partes.add(cantidad + " " + (cantidad == 1 ? singular : plural));
        }
    }

    private void borrarArchivosAlConfirmar(List<Long> productoIds, List<String> imagenes) {
        Runnable borrar = () -> {
            imagenes.forEach(url -> {
                try {
                    almacenamientoImagenesService.eliminarImagenPublica(url);
                } catch (IOException | RuntimeException e) {
                    log.warn("No se pudo borrar la imagen {} del modelo eliminado", url, e);
                }
            });
            productoIds.forEach(productoId -> {
                try {
                    almacenamientoImagenesService.eliminarCarpetaImagenesProducto(productoId);
                } catch (IOException | RuntimeException e) {
                    log.warn("No se pudo borrar la carpeta de imágenes del producto {}", productoId, e);
                }
            });
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    borrar.run();
                }
            });
        } else {
            borrar.run();
        }
    }
}
