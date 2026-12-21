package br.unitins.amigosecreto.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.unitins.amigosecreto.exception.ConflictException;
import br.unitins.amigosecreto.model.Usuario;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SorteioAlgoritmoTest {

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 2})
    void deveBloquearQuandoMenosDeTresParticipantes(int n) {
        List<Usuario> usuarios = criarUsuarios(n);
        assertThrows(ConflictException.class, () -> SorteioServiceImpl.gerarParesCicloUnico(usuarios, new SecureRandom()));
    }

    @ParameterizedTest
    @ValueSource(ints = {3, 4, 25, 100})
    void deveGerarBijecaoValidaEmCicloUnicoParaDiferentesTamanhos(int n) {
        List<Usuario> usuarios = criarUsuarios(n);
        List<SorteioServiceImpl.ParGerado> pares = SorteioServiceImpl.gerarParesCicloUnico(usuarios, new SecureRandom());
        validarPropriedadesMatematicas(usuarios, pares);
    }

    @Test
    void deveManterPropriedadesMatematicasEmMilIteracoes() {
        SecureRandom rng = new SecureRandom();
        List<Usuario> usuarios = criarUsuarios(15);
        for (int iter = 0; iter < 1000; iter++) {
            List<SorteioServiceImpl.ParGerado> pares = SorteioServiceImpl.gerarParesCicloUnico(usuarios, rng);
            validarPropriedadesMatematicas(usuarios, pares);
        }
    }

    private void validarPropriedadesMatematicas(List<Usuario> usuarios, List<SorteioServiceImpl.ParGerado> pares) {
        int n = usuarios.size();
        assertEquals(n, pares.size());

        Set<Long> sorteadores = new HashSet<>();
        Set<Long> sorteados = new HashSet<>();
        Map<Long, Long> mapa = new HashMap<>();

        for (SorteioServiceImpl.ParGerado par : pares) {
            Long de = par.sorteador().getId();
            Long para = par.sorteado().getId();
            // Zero autotiro
            assertNotEquals(de, para, "Participante nao pode tirar a si mesmo");
            assertTrue(sorteadores.add(de), "Sorteador repetido");
            assertTrue(sorteados.add(para), "Sorteado repetido");
            mapa.put(de, para);
        }

        // Bijecao exata
        assertEquals(n, sorteadores.size());
        assertEquals(n, sorteados.size());
        assertEquals(sorteadores, sorteados);

        // Zero troca mutua A <-> B para N >= 3 e ciclo unico hamiltoniano
        for (Map.Entry<Long, Long> entry : mapa.entrySet()) {
            Long a = entry.getKey();
            Long b = entry.getValue();
            assertNotEquals(a, mapa.get(b), "Nao deve existir dupla mutua A <-> B para N >= 3");
        }

        Long atual = usuarios.get(0).getId();
        Set<Long> visitados = new HashSet<>();
        for (int i = 0; i < n; i++) {
            assertTrue(visitados.add(atual));
            atual = mapa.get(atual);
        }
        assertEquals(usuarios.get(0).getId(), atual, "Deve formar ciclo unico fechado");
    }

    private List<Usuario> criarUsuarios(int n) {
        List<Usuario> list = new ArrayList<>(n);
        for (int i = 1; i <= n; i++) {
            Usuario u = new Usuario();
            u.setId((long) i);
            u.setNomeCompleto("Familiar " + i);
            u.setEmail("familiar" + i + "@familia.local");
            u.setKeycloakId("kc-" + i);
            list.add(u);
        }
        return list;
    }
}
