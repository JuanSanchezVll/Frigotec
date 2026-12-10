package com.frigo.frigotec.service;

import com.frigo.frigotec.dto.UsuarioCadastroDto;
import com.frigo.frigotec.dto.UsuarioDto;
import com.frigo.frigotec.entity.Empresa;
import com.frigo.frigotec.entity.Endereco;
import com.frigo.frigotec.entity.Perfil;
import com.frigo.frigotec.entity.Usuario;
import com.frigo.frigotec.exception.CnpjOuCpfTemQueEstarPreenchidoException;
import com.frigo.frigotec.exception.ConflitoException;
import com.frigo.frigotec.exception.CpfECnpjNaoPodemExistirEmConjuntoException;
import com.frigo.frigotec.mapper.UsuarioMapper;
import com.frigo.frigotec.repository.EmpresaRepository;
import com.frigo.frigotec.repository.EnderecoRepository;
import com.frigo.frigotec.repository.UsuarioRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.*;

@ExtendWith(MockitoExtension.class)
class UsuarioServiceTest {

    @Mock
    UsuarioRepository repository;
    @Mock
    EnderecoRepository enderecoRepository;
    @Mock
    EmpresaRepository empresaRepository;
    @Mock
    UsuarioMapper usuarioMapper;
    @Mock
    PasswordEncoder passwordEncoder;
    @Mock
    TokenService tokenService;

    @InjectMocks
    UsuarioService usuarioService;

    // ---------- Helpers ----------

    private Endereco endereco() {
        Endereco endereco = new Endereco();
        endereco.setEstado("SP");
        endereco.setCidade("São Paulo");
        endereco.setRua("Rua das Flores");
        endereco.setNumero("100");
        endereco.setCep("01001000");
        return endereco;
    }

    /** Usuário pessoa física (cadastro "normal"): identificado por CPF, sem empresa. */
    private UsuarioCadastroDto dtoNormal() {
        UsuarioCadastroDto dto = new UsuarioCadastroDto();
        dto.setNomeCompleto("Maria da Silva");
        dto.setEmail("maria@gmail.com");
        dto.setSenha("senha123");
        dto.setCpf("11144477735");
        dto.setCelular("11999998888");
        return dto;
    }

    /** Usuário pessoa jurídica (cadastro "frigo"): identificado por CNPJ, com empresa. */
    private UsuarioCadastroDto dtoFrigo() {
        UsuarioCadastroDto dto = new UsuarioCadastroDto();
        dto.setNomeCompleto("Frigorífico Boa Carne LTDA");
        dto.setEmail("contato@boacarne.com");
        dto.setSenha("senha123");
        dto.setCnpj("11222333000181");
        dto.setRazaoSocial("Boa Carne Comércio de Carnes LTDA");
        dto.setInscricaoEstadual("123456789");
        dto.setCelular("11988887777");
        return dto;
    }

    private Usuario entidadePessoaFisica() {
        Usuario usuario = new Usuario();
        usuario.setNomeCompleto("Maria da Silva");
        usuario.setEmail("maria@gmail.com");
        usuario.setSenha("senha123");
        usuario.setCpf("11144477735");
        usuario.setCelular("11999998888");
        usuario.setEndereco(endereco());
        return usuario;
    }

    private Usuario entidadePessoaJuridica() {
        Usuario usuario = new Usuario();
        usuario.setNomeCompleto("Frigorífico Boa Carne LTDA");
        usuario.setEmail("contato@boacarne.com");
        usuario.setSenha("senha123");
        usuario.setCnpj("11222333000181");
        usuario.setCelular("11988887777");
        usuario.setEndereco(endereco());

        Empresa empresa = new Empresa();
        empresa.setCnpj("11222333000181");
        empresa.setRazaoSocial("Boa Carne Comércio de Carnes LTDA");
        empresa.setInscricaoEstadual("123456789");
        usuario.setEmpresa(empresa);
        return usuario;
    }


    @Nested
    @DisplayName("Cadastro de usuário frigo (pessoa jurídica - CNPJ)")
    class CadastroUsuarioFrigoTest {

        @Test
        @DisplayName("Deve cadastrar com perfil CLIENTE, empresa e senha criptografada")
        void deveCadastrarUsuarioFrigoComSucesso() {
            // Given
            UsuarioCadastroDto dto = dtoFrigo();
            Usuario entity = entidadePessoaJuridica();
            UsuarioDto esperado = new UsuarioDto();
            esperado.setPerfil(Perfil.CLIENTE);

            Mockito.when(repository.existsByCnpj(Mockito.anyString())).thenReturn(false);
            Mockito.when(repository.existsByEmail(Mockito.anyString())).thenReturn(true);
            Mockito.when(repository.existsByCelular(Mockito.anyString())).thenReturn(true);
            Mockito.when(usuarioMapper.toEntity(Mockito.any(UsuarioCadastroDto.class))).thenReturn(entity);
            Mockito.when(passwordEncoder.encode("senha123")).thenReturn("senha-hash");
            Mockito.when(enderecoRepository.save(Mockito.any(Endereco.class)))
                    .thenAnswer(invocacao -> invocacao.getArgument(0));
            Mockito.when(empresaRepository.save(Mockito.any(Empresa.class)))
                    .thenAnswer(invocacao -> invocacao.getArgument(0));
            Mockito.when(repository.save(Mockito.any(Usuario.class)))
                    .thenAnswer(invocacao -> invocacao.getArgument(0));
            Mockito.when(usuarioMapper.toDto(Mockito.any(Usuario.class))).thenReturn(esperado);

            // When
            UsuarioDto resultado = usuarioService.cadastrar(dto);

            // Then
            assertNotNull(resultado);
            assertEquals(Perfil.CLIENTE, resultado.getPerfil());

            ArgumentCaptor<Usuario> captor = ArgumentCaptor.forClass(Usuario.class);
            Mockito.verify(repository).save(captor.capture());
            Usuario salvo = captor.getValue();

            assertEquals(Perfil.CLIENTE, salvo.getPerfil());
            assertEquals("senha-hash", salvo.getSenha());
            assertNotNull(salvo.getEmpresa());
            assertEquals("11222333000181", salvo.getEmpresa().getCnpj());
            Mockito.verify(empresaRepository).save(Mockito.any(Empresa.class));
        }

        @Test
        @DisplayName("Quando o CNPJ já estiver cadastrado deve lançar ConflitoException")
        void deveLancarExceptionQuandoCnpjJaExistir() {
            UsuarioCadastroDto dto = dtoFrigo();

            Mockito.when(repository.existsByCnpj(Mockito.anyString())).thenReturn(true);

            assertThrows(ConflitoException.class, () -> usuarioService.cadastrar(dto));

            Mockito.verify(repository, Mockito.never()).save(Mockito.any(Usuario.class));
        }

        @Test
        @DisplayName("Quando informar CPF e CNPJ juntos deve lançar exception")
        void deveLancarExceptionQuandoCpfECnpjJuntos() {
            UsuarioCadastroDto dto = dtoFrigo();
            dto.setCpf("11144477735");

            assertThrows(CpfECnpjNaoPodemExistirEmConjuntoException.class,
                    () -> usuarioService.cadastrar(dto));

            Mockito.verify(repository, Mockito.never()).save(Mockito.any(Usuario.class));
        }
    }
}
