package com.mobilesco.mobilesco_back.modules.cfdi.infrastructure.in.api.controllers;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest
@ActiveProfiles("test")
class FacturaCfdiPermisosTest {

    @Autowired
    private WebApplicationContext context;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void consultarFacturasRequierePermisoDeVista() throws Exception {
        mockMvc.perform(get("/api/v1/cfdi/facturas").with(user("compras@mobilesco.test").authorities(() -> "VIEW_PURCHASES")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/cfdi/facturas").with(user("compras@mobilesco.test").authorities(() -> "VIEW_CFDI_INVOICES")))
                .andExpect(status().isOk());
    }

    @Test
    void importarRequierePermisoDeImportacion() throws Exception {
        MockMultipartFile archivo = new MockMultipartFile("archivos", "f.xml", "text/xml", "<x/>".getBytes());
        mockMvc.perform(multipart("/api/v1/cfdi/facturas/importar").file(archivo).with(csrf())
                        .with(user("lector@mobilesco.test").authorities(() -> "VIEW_CFDI_INVOICES")))
                .andExpect(status().isForbidden());
        mockMvc.perform(multipart("/api/v1/cfdi/facturas/importar").file(archivo).with(csrf())
                        .with(user("importa@mobilesco.test").authorities(() -> "VIEW_CFDI_INVOICES", () -> "ACTION_CFDI_IMPORT")))
                .andExpect(status().isOk());
    }
}
