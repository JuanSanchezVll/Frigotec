package com.frigo.frigotec;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Cadastro de equipamento: sucesso (201 Created), dados inválidos (400) e arquivo que não seja JPEG/JPG/PNG (400).
 */
@SpringBootTest(properties = {"spring.datasource.url=jdbc:h2:mem:frigotec_cadastro_equip_teste",
        "spring.sql.init.data-locations=classpath:data.sql,classpath:data-demo.sql",
        "app.upload.dir=${java.io.tmpdir}/frigotec-teste-uploads-cadastro"})
@AutoConfigureMockMvc
class CadastroEquipamentoTest {

    private static final String JOAO = "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa";

    @Autowired
    private MockMvc mvc;

    private String token(String email) throws Exception {
        String corpo = mvc.perform(post("/usuarios/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"senha\":\"senha123\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return "Bearer " + JsonPath.read(corpo, "$.token");
    }

    private String lista(String bearer) throws Exception {
        return mvc.perform(get("/usuarios/" + JOAO + "/equipamentos").header("Authorization", bearer))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private long idCatalogo(String bearer, String modelo) throws Exception {
        List<Number> ids = JsonPath.read(lista(bearer), "$[?(@.modelo=='" + modelo + "')].equipamentoId");
        return ids.get(0).longValue();
    }

    private long unidadeFrigoPro(String bearer, String serie) throws Exception {
        String corpo = mvc.perform(post("/equipamentos/" + JOAO).header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"equipamentoId\":" + idCatalogo(bearer, "Chapa Bifteira FP-600")
                                + ",\"numeroSerie\":\"" + serie + "\",\"tipoGarantia\":\"Garantia comum\",\"dataCompra\":\"2026-10-01\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(corpo, "$.equipamentoUsuarioId")).longValue();
    }

    private static MockMultipartFile arq(String nome, String tipo, byte[] bytes) {
        return new MockMultipartFile("arquivos", nome, tipo, bytes);
    }

    private static byte[] jpeg() {
        byte[] b = new byte[64];
        b[0] = (byte) 0xFF; b[1] = (byte) 0xD8; b[2] = (byte) 0xFF; b[3] = (byte) 0xE0;
        return b;
    }

    private static byte[] png() {
        byte[] b = new byte[64];
        byte[] cab = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};
        System.arraycopy(cab, 0, b, 0, cab.length);
        return b;
    }

    // ---------- cadastro da unidade do cliente: POST /equipamentos/{idUsuario} ----------

    @Test
    void cadastroValidoRetornaSucesso() throws Exception {
        String joao = token("mendesgusta58@gmail.com");
        mvc.perform(post("/equipamentos/" + JOAO).header("Authorization", joao).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"equipamentoId\":" + idCatalogo(joao, "Forno Turbo ITW-4") + ",\"numeroSerie\":\"CAD-OK-1\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.numeroSerie").value("CAD-OK-1"))
                .andExpect(jsonPath("$.equipamentoUsuarioId").isNumber());
    }

    @Test
    void cadastroSemEquipamentoDoCatalogoRetorna400() throws Exception {
        String joao = token("mendesgusta58@gmail.com");
        mvc.perform(post("/equipamentos/" + JOAO).header("Authorization", joao).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"numeroSerie\":\"CAD-ERRO-1\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos[0].campo").value("equipamentoId"));
    }

    @Test
    void cadastroComTiposErradosOuJsonQuebradoRetorna400() throws Exception {
        String joao = token("mendesgusta58@gmail.com");
        mvc.perform(post("/equipamentos/" + JOAO).header("Authorization", joao).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"equipamentoId\":\"abc\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/equipamentos/" + JOAO).header("Authorization", joao).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"equipamentoId\":" + idCatalogo(joao, "Forno Turbo ITW-4") + ",\"dataCompra\":\"31/12/2026\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/equipamentos/" + JOAO).header("Authorization", joao).contentType(MediaType.APPLICATION_JSON)
                        .content("{isto nao e json"))
                .andExpect(status().isBadRequest());
    }

    // ---------- cadastro de modelo no catálogo: POST /equipamentos ----------

    @Test
    void cadastroDeModeloNoCatalogo() throws Exception {
        String davi = token("davi@frigotec.com");
        mvc.perform(post("/equipamentos").header("Authorization", davi).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fabricanteId\":1002,\"modelo\":\"Modelo Teste Cadastro\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.modelo").value("Modelo Teste Cadastro"));
        // modelo vazio e fabricante ausente são rejeitados
        mvc.perform(post("/equipamentos").header("Authorization", davi).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fabricanteId\":1,\"modelo\":\"  \"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/equipamentos").header("Authorization", davi).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"modelo\":\"Modelo Sem Fabricante\"}"))
                .andExpect(status().isBadRequest());
    }

    // ---------- arquivos do equipamento: só JPEG, JPG e PNG ----------

    @Test
    void imagemJpegEPngSaoAceitas() throws Exception {
        String joao = token("mendesgusta58@gmail.com");
        long unidade = unidadeFrigoPro(joao, "CAD-FOTO-1");
        mvc.perform(multipart("/equipamentos/" + unidade + "/documentos")
                        .file(arq("nota.jpg", "image/jpeg", jpeg())).file(arq("nota.png", "image/png", png()))
                        .header("Authorization", joao))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void arquivoQueNaoEJpegJpgOuPngRetorna400() throws Exception {
        String joao = token("mendesgusta58@gmail.com");
        long unidade = unidadeFrigoPro(joao, "CAD-FOTO-2");
        byte[] texto = "conteudo qualquer".getBytes(StandardCharsets.UTF_8);
        byte[] gif = "GIF89a-----".getBytes(StandardCharsets.US_ASCII);
        byte[] mp4 = new byte[64];
        mp4[3] = 0x18; mp4[4] = 'f'; mp4[5] = 't'; mp4[6] = 'y'; mp4[7] = 'p';

        String[][] invalidos = {{"a.txt", "text/plain"}, {"a.gif", "image/gif"}, {"a.mp4", "video/mp4"},
                {"a.exe", "application/octet-stream"}};
        byte[][] conteudos = {texto, gif, mp4, texto};
        for (int i = 0; i < invalidos.length; i++) {
            mvc.perform(multipart("/equipamentos/" + unidade + "/documentos")
                            .file(arq(invalidos[i][0], invalidos[i][1], conteudos[i])).header("Authorization", joao))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400));
        }
        // extensão e tipo dizem JPG, mas o conteúdo é texto
        mvc.perform(multipart("/equipamentos/" + unidade + "/documentos")
                        .file(arq("falso.jpg", "image/jpeg", texto)).header("Authorization", joao))
                .andExpect(status().isBadRequest());
    }
}
