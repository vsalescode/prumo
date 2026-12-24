package dev.prumo.check;

import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import dev.prumo.check.RiskSignal.Kind;

@WebMvcTest(PackageCheckController.class)
class PackageCheckControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private PackageChecker checker;

    @Test
    void returnsOneVerdictPerNameWithItsSignals() throws Exception {
        when(checker.check(CheckEcosystem.NPM, List.of("lodahs", "some-new-lib"))).thenReturn(List.of(
                new PackageCheck("lodahs", Verdict.NOT_FOUND, List.of(), "lodash", List.of()),
                new PackageCheck("some-new-lib", Verdict.SUSPICIOUS,
                        List.of(new RiskSignal(Kind.NEW, "3"), new RiskSignal(Kind.FEW_DOWNLOADS, null)), null,
                        List.of("npm downloads"))));

        mvc.perform(post("/api/v1/package-checks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ecosystem\":\"NPM\",\"names\":[\"lodahs\",\"some-new-lib\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ecosystem").value("NPM"))
                .andExpect(jsonPath("$.packages[0].verdict").value("NOT_FOUND"))
                .andExpect(jsonPath("$.packages[0].suggestion").value("lodash"))
                .andExpect(jsonPath("$.packages[1].verdict").value("SUSPICIOUS"))
                .andExpect(jsonPath("$.packages[1].signals[0].kind").value("NEW"))
                .andExpect(jsonPath("$.packages[1].signals[0].detail").value("3"))
                .andExpect(jsonPath("$.packages[1].unavailable[0]").value("npm downloads"));
    }

    @Test
    void invalidListFromTheCheckerIsABadRequest() throws Exception {
        when(checker.check(eq(CheckEcosystem.PYPI), anyList()))
                .thenThrow(new InvalidPackageListException("nome repetido: typing-extensions"));

        mvc.perform(post("/api/v1/package-checks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ecosystem\":\"PYPI\",\"names\":[\"Typing_Extensions\",\"typing-extensions\"]}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Lista de pacotes inválida"))
                .andExpect(jsonPath("$.detail").value("nome repetido: typing-extensions"));
    }

    @Test
    void missingEcosystemOrEmptyListIsRejectedBeforeTheChecker() throws Exception {
        mvc.perform(post("/api/v1/package-checks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"names\":[\"chalk\"]}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Pedido inválido"))
                .andExpect(jsonPath("$.detail").value("Campos ausentes ou vazios: ecosystem."));
        mvc.perform(post("/api/v1/package-checks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ecosystem\":\"NPM\",\"names\":[]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Pedido inválido"))
                .andExpect(jsonPath("$.detail").value("Campos ausentes ou vazios: names."));
        verifyNoInteractions(checker);
    }

    @Test
    void unknownEcosystemSaysWhichOnesAreAccepted() throws Exception {
        mvc.perform(post("/api/v1/package-checks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ecosystem\":\"MAVEN\",\"names\":[\"x:y\"]}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Pedido ilegível"))
                .andExpect(jsonPath("$.detail").value("Valor não aceito. Use um destes: NPM, PYPI."));
        mvc.perform(post("/api/v1/package-checks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{bad"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Pedido ilegível"))
                .andExpect(jsonPath("$.detail").value("O corpo não é um JSON válido ou tem um campo com tipo errado."));
        verifyNoInteractions(checker);
    }
}
