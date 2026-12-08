package com.frigo.frigotec;

import com.frigo.frigotec.dto.UsuarioCadastroDto;
import com.frigo.frigotec.dto.UsuarioDto;
import com.frigo.frigotec.entity.Empresa;
import com.frigo.frigotec.entity.Perfil;
import com.frigo.frigotec.entity.Usuario;
import com.frigo.frigotec.exception.CnpjJaExisteException;
import com.frigo.frigotec.exception.CnpjOuCpfTemQueEstarPreenchidoException;
import com.frigo.frigotec.exception.CpfECnpjNaoPodemExistirEmConjuntoException;
import com.frigo.frigotec.exception.CpfJaCadastradoException;
import com.frigo.frigotec.exception.EmailJaCadastradoException;
import com.frigo.frigotec.mapper.EmpresaMapper;
import com.frigo.frigotec.mapper.EnderecoMapper;
import com.frigo.frigotec.mapper.UsuarioMapper;
import com.frigo.frigotec.repository.EmpresaRepository;
import com.frigo.frigotec.repository.UsuarioRepository;
import com.frigo.frigotec.service.UsuarioService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.AdditionalAnswers.returnsFirstArg;

@ExtendWith(MockitoExtension.class)
class CadastroTest {

    private static final String CPF = "52998224725";
    private static final String CNPJ = "11222333000181";

    @Mock UsuarioRepository usuarios;
    @Mock EmpresaRepository empresas;
    @Mock PasswordEncoder senhas;
    @Spy UsuarioMapper mapper = new UsuarioMapper(new EnderecoMapper(), new EmpresaMapper());
    @InjectMocks UsuarioService servico;

    @Nested
    @DisplayName("Cadastro de cliente")
    class CadastrarTest {

        @Test
        @DisplayName("Quando o CPF está disponível, deve cadastrar um cliente com senha codificada")
        void deveCadastrarPessoaFisica() {
            // Given
            UsuarioCadastroDto cadastro = cadastroComDocumentos(CPF, null);
            String senhaCodificada = "senha-codificada";

            // When
            Mockito.when(senhas.encode(cadastro.getSenha())).thenReturn(senhaCodificada);
            Mockito.when(usuarios.save(Mockito.any(Usuario.class))).thenAnswer(returnsFirstArg());

            // Then
            UsuarioDto cliente = servico.cadastrar(cadastro);

            // Assert
            assertEquals(Perfil.CLIENTE, cliente.getPerfil());
            assertEquals(CPF, cliente.getCpf());
            assertNull(cliente.getEmpresa());
            Mockito.verify(usuarios).save(Mockito.argThat(usuario -> senhaCodificada.equals(usuario.getSenha())));
        }

        @Test
        @DisplayName("Quando o CNPJ está disponível, deve cadastrar um cliente vinculado à empresa")
        void deveCadastrarPessoaJuridica() {
            // Given
            UsuarioCadastroDto cadastro = cadastroComDocumentos(null, CNPJ);
            cadastro.setRazaoSocial("Empresa de Refrigeração Ltda.");

            // When
            Mockito.when(senhas.encode(cadastro.getSenha())).thenReturn("senha-codificada");
            Mockito.when(empresas.save(Mockito.any(Empresa.class))).thenAnswer(returnsFirstArg());
            Mockito.when(usuarios.save(Mockito.any(Usuario.class))).thenAnswer(returnsFirstArg());

            // Then
            UsuarioDto cliente = servico.cadastrar(cadastro);

            // Assert
            assertEquals(Perfil.CLIENTE, cliente.getPerfil());
            assertEquals(CNPJ, cliente.getEmpresa().getCnpj());
            assertEquals(cadastro.getRazaoSocial(), cliente.getEmpresa().getRazaoSocial());
            Mockito.verify(empresas).save(Mockito.any(Empresa.class));
        }

        @Test
        @DisplayName("Quando nenhum documento é informado, deve recusar o cadastro")
        void deveRecusarCadastroSemDocumento() {
            // Given
            UsuarioCadastroDto cadastro = cadastroComDocumentos(null, null);

            // When: a validação dos documentos não depende dos repositórios.

            // Then
            var erro = assertThrows(CnpjOuCpfTemQueEstarPreenchidoException.class, () -> servico.cadastrar(cadastro));

            // Assert
            assertEquals("É obrigatório informar o CPF (Pessoa Física) ou o CNPJ (Pessoa Jurídica).", erro.getMessage());
            Mockito.verify(usuarios, Mockito.never()).save(Mockito.any());
        }

        @Test
        @DisplayName("Quando CPF e CNPJ são informados juntos, deve recusar o cadastro")
        void deveRecusarCadastroComDoisDocumentos() {
            // Given
            UsuarioCadastroDto cadastro = cadastroComDocumentos(CPF, CNPJ);

            // When: a validação dos documentos não depende dos repositórios.

            // Then
            var erro = assertThrows(CpfECnpjNaoPodemExistirEmConjuntoException.class, () -> servico.cadastrar(cadastro));

            // Assert
            assertEquals("O cadastro não pode conter CPF e CNPJ simultaneamente. Escolha apenas um tipo de cadastro.", erro.getMessage());
            Mockito.verify(usuarios, Mockito.never()).save(Mockito.any());
        }

        @Test
        @DisplayName("Quando o e-mail já está cadastrado, deve recusar o novo cadastro")
        void deveRecusarEmailRepetido() {
            // Given
            UsuarioCadastroDto cadastro = cadastroComDocumentos(CPF, null);

            // When
            Mockito.when(usuarios.existsByEmail(cadastro.getEmail())).thenReturn(true);

            // Then
            var erro = assertThrows(EmailJaCadastradoException.class, () -> servico.cadastrar(cadastro));

            // Assert
            assertEquals("E-mail já cadastrado no sistema.", erro.getMessage());
            Mockito.verify(usuarios, Mockito.never()).save(Mockito.any());
        }

        @Test
        @DisplayName("Quando o CPF já está cadastrado, deve recusar o novo cadastro")
        void deveRecusarCpfRepetido() {
            // Given
            UsuarioCadastroDto cadastro = cadastroComDocumentos(CPF, null);

            // When
            Mockito.when(usuarios.existsByCpf(CPF)).thenReturn(true);

            // Then
            var erro = assertThrows(CpfJaCadastradoException.class, () -> servico.cadastrar(cadastro));

            // Assert
            assertEquals("CPF já cadastrado no sistema.", erro.getMessage());
            Mockito.verify(usuarios, Mockito.never()).save(Mockito.any());
        }

        @Test
        @DisplayName("Quando o CNPJ já está cadastrado, deve recusar o novo cadastro")
        void deveRecusarCnpjRepetido() {
            // Given
            UsuarioCadastroDto cadastro = cadastroComDocumentos(null, CNPJ);

            // When
            Mockito.when(usuarios.existsByCnpj(CNPJ)).thenReturn(true);

            // Then
            var erro = assertThrows(CnpjJaExisteException.class, () -> servico.cadastrar(cadastro));

            // Assert
            assertEquals("Cnpj já cadastrado no sistema.", erro.getMessage());
            Mockito.verify(usuarios, Mockito.never()).save(Mockito.any());
        }
    }

    private static UsuarioCadastroDto cadastroComDocumentos(String cpf, String cnpj) {
        UsuarioCadastroDto cadastro = new UsuarioCadastroDto();
        cadastro.setNomeCompleto("Ana Silva");
        cadastro.setEmail("ana@example.com");
        cadastro.setSenha("senhaValida");
        cadastro.setCelular("11999990000");
        cadastro.setCpf(cpf);
        cadastro.setCnpj(cnpj);
        return cadastro;
    }
}
