package com.mobilesco.mobilesco_back.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.mobilesco.mobilesco_back.modules.auth.application.usecases.PermisoCatalog;
import com.mobilesco.mobilesco_back.modules.auth.domain.models.PermisoModel;
import com.mobilesco.mobilesco_back.modules.auth.domain.models.RolModel;
import com.mobilesco.mobilesco_back.modules.auth.domain.models.UsuarioModel;
import com.mobilesco.mobilesco_back.modules.auth.infrastructure.out.persistence.repositories.PermisoRepository;
import com.mobilesco.mobilesco_back.modules.auth.infrastructure.out.persistence.repositories.RolRepository;
import com.mobilesco.mobilesco_back.modules.auth.infrastructure.out.persistence.repositories.UsuarioRepository;
import com.mobilesco.mobilesco_back.modules.tipoinsumo.domain.models.TipoInsumoModel;
import com.mobilesco.mobilesco_back.modules.tipoinsumo.infrastructure.out.persistence.repositories.TipoInsumoRepository;

class DataSeederQueryTest {

    private final RolRepository rolRepository = mock(RolRepository.class);
    private final PermisoRepository permisoRepository = mock(PermisoRepository.class);
    private final UsuarioRepository usuarioRepository = mock(UsuarioRepository.class);
    private final TipoInsumoRepository tipoInsumoRepository = mock(TipoInsumoRepository.class);
    private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);

    @Test
    void sincronizaCatalogosConUnaLecturaPorRepositorio() throws Exception {
        iniciar("", "");

        verify(permisoRepository, times(1)).findAll();
        verify(rolRepository, times(1)).findAll();
        verify(tipoInsumoRepository, times(1)).findAll();
        verify(permisoRepository, never()).findByCode(any());
        verify(rolRepository, never()).findByName(any());
        verify(tipoInsumoRepository, never()).findByCodigoIgnoreCase(any());
    }

    @Test
    void noCreaAdministradorSinCredencialesConfiguradas() throws Exception {
        iniciar("", "");

        verify(usuarioRepository, never()).save(any());
    }

    @Test
    void noModificaCuentasCuandoYaHayUsuarios() throws Exception {
        when(usuarioRepository.count()).thenReturn(1L);

        iniciar("admin@ejemplo.test", "clave-de-prueba");

        verify(usuarioRepository, never()).save(any());
    }

    @Test
    void creaElPrimerAdministradorConLasCredencialesConfiguradas() throws Exception {
        when(passwordEncoder.encode("clave-de-prueba")).thenReturn("hash");

        iniciar("Admin@ejemplo.test", "clave-de-prueba");

        ArgumentCaptor<UsuarioModel> usuario = ArgumentCaptor.forClass(UsuarioModel.class);
        verify(usuarioRepository).save(usuario.capture());
        assertThat(usuario.getValue().getEmail()).isEqualTo("admin@ejemplo.test");
        assertThat(usuario.getValue().getPasswordHash()).isEqualTo("hash");
        assertThat(usuario.getValue().getRoles()).extracting(RolModel::getName).containsExactly("ADMIN");
    }

    private void iniciar(String adminEmail, String adminPassword) throws Exception {
        List<PermisoModel> permisos = PermisoCatalog.DEFINITIONS.stream()
                .map(definition -> {
                    PermisoModel permiso = new PermisoModel();
                    permiso.setCode(definition.code());
                    return permiso;
                })
                .toList();
        RolModel admin = new RolModel();
        admin.setName("ADMIN");
        admin.setSistema(true);

        when(permisoRepository.findAll()).thenReturn(permisos);
        when(permisoRepository.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(rolRepository.findAll()).thenReturn(List.of(admin));
        when(rolRepository.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(tipoInsumoRepository.findAll()).thenReturn(tiposBase());
        when(tipoInsumoRepository.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));

        new DataSeeder().initData(
                rolRepository,
                permisoRepository,
                usuarioRepository,
                tipoInsumoRepository,
                passwordEncoder,
                adminEmail,
                adminPassword).run();
    }

    private List<TipoInsumoModel> tiposBase() {
        return List.of("HERRAJES", "PLASTICOS", "CARPINTERIA", "PINTURA", "TAPICERIA").stream()
                .map(codigo -> {
                    TipoInsumoModel tipo = new TipoInsumoModel();
                    tipo.setCodigo(codigo);
                    return tipo;
                })
                .toList();
    }
}
