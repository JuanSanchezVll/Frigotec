package com.frigo.frigotec;

import com.frigo.frigotec.dto.LoginRespostaDto;
import com.frigo.frigotec.dto.UsuarioDto;
import com.frigo.frigotec.dto.UsuarioLoginDto;
import com.frigo.frigotec.entity.Perfil;
import com.frigo.frigotec.entity.Usuario;
import com.frigo.frigotec.exception.CredenciaisInvalidasException;
import com.frigo.frigotec.mapper.UsuarioMapper;
import com.frigo.frigotec.repository.UsuarioRepository;
import com.frigo.frigotec.service.TokenService;
import com.frigo.frigotec.service.UsuarioService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@ExtendWith(MockitoExtension.class)
class LoginTest {

    @Mock UsuarioRepository usuarios;
    @Mock PasswordEncoder senhas;
    @Mock TokenService tokens;
    @Mock UsuarioMapper mapper;
    @InjectMocks UsuarioService servico;

    @Nested
    @DisplayName("Login do usuário")
    class AutenticarTest {

        @Test
        @DisplayName("Quando as credenciais são válidas, deve retornar o token e os dados do usuário")
        void deveAutenticarComCredenciaisValidas() {
            // Given
            UsuarioLoginDto login = credenciais("tecnico@example.com", "senhaCorreta");
            Usuario usuario = new Usuario();
            usuario.setId(UUID.randomUUID());
            usuario.setPerfil(Perfil.TECNICO);
            usuario.setSenha("senha-codificada");
            UsuarioDto dadosUsuario = new UsuarioDto();
            dadosUsuario.setEmail(login.getEmail());
            TokenService.Token token = new TokenService.Token("token-do-tecnico", 3600);

            // When
            Mockito.when(usuarios.findByEmail(login.getEmail())).thenReturn(Optional.of(usuario));
            Mockito.when(senhas.matches(login.getSenha(), usuario.getSenha())).thenReturn(true);
            Mockito.when(tokens.gerar(usuario.getId(), usuario.getPerfil())).thenReturn(token);
            Mockito.when(mapper.toDto(usuario)).thenReturn(dadosUsuario);

            // Then
            LoginRespostaDto resposta = servico.autenticar(login);

            // Assert
            assertEquals(token.valor(), resposta.token());
            assertEquals("Bearer", resposta.tipo());
            assertEquals(token.expiraEmSegundos(), resposta.expiraEm());
            assertEquals(Perfil.TECNICO, resposta.perfil());
            assertEquals(login.getEmail(), resposta.usuario().getEmail());
        }

        @Test
        @DisplayName("Quando o e-mail não está cadastrado, deve rejeitar o login sem emitir token")
        void deveRejeitarEmailNaoCadastrado() {
            // Given
            UsuarioLoginDto login = credenciais("desconhecido@example.com", "senhaValida");

            // When
            Mockito.when(usuarios.findByEmail(login.getEmail())).thenReturn(Optional.empty());

            // Then
            var erro = assertThrows(CredenciaisInvalidasException.class, () -> servico.autenticar(login));

            // Assert
            assertEquals("E-mail ou senha inválidos.", erro.getMessage());
            Mockito.verifyNoInteractions(tokens);
        }

        @Test
        @DisplayName("Quando a senha está incorreta, deve rejeitar o login sem emitir token")
        void deveRejeitarSenhaIncorreta() {
            // Given
            UsuarioLoginDto login = credenciais("cliente@example.com", "senhaIncorreta");
            Usuario usuario = new Usuario();
            usuario.setSenha("senha-codificada");

            // When
            Mockito.when(usuarios.findByEmail(login.getEmail())).thenReturn(Optional.of(usuario));
            Mockito.when(senhas.matches(login.getSenha(), usuario.getSenha())).thenReturn(false);

            // Then
            var erro = assertThrows(CredenciaisInvalidasException.class, () -> servico.autenticar(login));

            // Assert
            assertEquals("E-mail ou senha inválidos.", erro.getMessage());
            Mockito.verifyNoInteractions(tokens);
        }
    }

    private static UsuarioLoginDto credenciais(String email, String senha) {
        UsuarioLoginDto login = new UsuarioLoginDto();
        login.setEmail(email);
        login.setSenha(senha);
        return login;
    }
}
