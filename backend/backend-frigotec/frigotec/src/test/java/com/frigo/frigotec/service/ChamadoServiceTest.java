package com.frigo.frigotec.service;

import com.frigo.frigotec.config.AutorAutenticado;
import com.frigo.frigotec.dto.AtribuicaoDto;
import com.frigo.frigotec.dto.ChamadoDto;
import com.frigo.frigotec.dto.StatusChamadoAlteradoEvento;
import com.frigo.frigotec.dto.VisitaDto;
import com.frigo.frigotec.entity.Chamado;
import com.frigo.frigotec.entity.Historico;
import com.frigo.frigotec.entity.Perfil;
import com.frigo.frigotec.entity.Redesignacao;
import com.frigo.frigotec.entity.Usuario;
import com.frigo.frigotec.exception.AcessoNegadoException;
import com.frigo.frigotec.exception.ConflitoException;
import com.frigo.frigotec.exception.RegraDeNegocioException;
import com.frigo.frigotec.mapper.ChamadoMapper;
import com.frigo.frigotec.repository.ChamadoRepository;
import com.frigo.frigotec.repository.EncerramentoRepository;
import com.frigo.frigotec.repository.EquipamentoUsuarioRepository;
import com.frigo.frigotec.repository.OrcamentoRepository;
import com.frigo.frigotec.repository.RedesignacaoRepository;
import com.frigo.frigotec.repository.UsuarioRepository;
import com.frigo.frigotec.util.StatusChamadoEnum;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@ExtendWith(MockitoExtension.class)
class ChamadoServiceTest {

    @Mock
    ChamadoRepository chamadoRepository;
    @Mock
    UsuarioRepository usuarioRepository;
    @Mock
    EquipamentoUsuarioRepository equipamentoUsuarioRepository;
    @Mock
    EncerramentoRepository encerramentoRepository;
    @Mock
    OrcamentoRepository orcamentoRepository;
    @Mock
    RedesignacaoRepository redesignacaoRepository;
    @Mock
    ChamadoMapper mapper;
    @Mock
    ApplicationEventPublisher publisher;

    @InjectMocks
    ChamadoService chamadoService;

    // ---------- Helpers ----------

    private Usuario usuario(UUID id, Perfil perfil) {
        Usuario usuario = new Usuario();
        usuario.setId(id);
        usuario.setPerfil(perfil);
        return usuario;
    }

    /** Monta um chamado já no status desejado (o status atual é o último histórico). */
    private Chamado chamado(Long id, Usuario dono, Usuario tecnico, StatusChamadoEnum status) {
        Chamado chamado = new Chamado();
        chamado.setId(id);
        chamado.setUsuario(dono);
        chamado.setTecnico(tecnico);
        Historico historico = new Historico();
        historico.setStatus(status);
        historico.setDataAlteracao(LocalDateTime.now());
        chamado.adicionarHistorico(historico);
        return chamado;
    }

    @Nested
    @DisplayName("Agendar visita")
    class AgendarVisitaTest {

        @Test
        @DisplayName("Deve agendar a partir de APROVACAO_DO_SERVICO e mover para VISITA_AGENDADA")
        void deveAgendarVisitaComSucesso() {
            // Given
            UUID tecnicoId = UUID.randomUUID();
            Usuario tecnico = usuario(tecnicoId, Perfil.TECNICO);
            Usuario cliente = usuario(UUID.randomUUID(), Perfil.CLIENTE);
            Chamado chamado = chamado(1L, cliente, tecnico, StatusChamadoEnum.APROVACAO_DO_SERVICO);
            AutorAutenticado autor = new AutorAutenticado(tecnicoId, Perfil.TECNICO);

            VisitaDto dto = new VisitaDto();
            LocalDateTime dataVisita = LocalDateTime.now().plusDays(3);
            dto.setVisitaAgendadaEm(dataVisita);

            Mockito.when(chamadoRepository.findById(1L)).thenReturn(Optional.of(chamado));
            Mockito.when(usuarioRepository.findById(tecnicoId)).thenReturn(Optional.of(tecnico));
            Mockito.when(chamadoRepository.save(Mockito.any(Chamado.class))).thenAnswer(i -> i.getArgument(0));
            Mockito.when(mapper.toDto(Mockito.any(Chamado.class))).thenReturn(new ChamadoDto());

            // When
            ChamadoDto resultado = chamadoService.agendarVisita(1L, dto, autor);

            // Then
            assertNotNull(resultado);
            assertEquals(dataVisita, chamado.getVisitaAgendadaEm());
            assertEquals(StatusChamadoEnum.VISITA_AGENDADA, chamado.statusAtual());
            Mockito.verify(publisher).publishEvent(Mockito.any(StatusChamadoAlteradoEvento.class));
        }

        @Test
        @DisplayName("Quando a data da visita não for futura deve lançar RegraDeNegocioException")
        void deveLancarExceptionQuandoDataNaoForFutura() {
            UUID tecnicoId = UUID.randomUUID();
            Usuario tecnico = usuario(tecnicoId, Perfil.TECNICO);
            Usuario cliente = usuario(UUID.randomUUID(), Perfil.CLIENTE);
            Chamado chamado = chamado(1L, cliente, tecnico, StatusChamadoEnum.APROVACAO_DO_SERVICO);
            AutorAutenticado autor = new AutorAutenticado(tecnicoId, Perfil.TECNICO);

            VisitaDto dto = new VisitaDto();
            dto.setVisitaAgendadaEm(LocalDateTime.now().minusDays(1));

            Mockito.when(chamadoRepository.findById(1L)).thenReturn(Optional.of(chamado));

            assertThrows(RegraDeNegocioException.class, () -> chamadoService.agendarVisita(1L, dto, autor));
            Mockito.verify(chamadoRepository, Mockito.never()).save(Mockito.any(Chamado.class));
        }

        @Test
        @DisplayName("Quando o status for anterior a APROVACAO_DO_SERVICO deve lançar ConflitoException")
        void deveLancarExceptionQuandoStatusAnteriorAoPermitido() {
            UUID tecnicoId = UUID.randomUUID();
            Usuario tecnico = usuario(tecnicoId, Perfil.TECNICO);
            Usuario cliente = usuario(UUID.randomUUID(), Perfil.CLIENTE);
            Chamado chamado = chamado(1L, cliente, tecnico, StatusChamadoEnum.CONTATO_DO_TECNICO);
            AutorAutenticado autor = new AutorAutenticado(tecnicoId, Perfil.TECNICO);

            VisitaDto dto = new VisitaDto();
            dto.setVisitaAgendadaEm(LocalDateTime.now().plusDays(3));

            Mockito.when(chamadoRepository.findById(1L)).thenReturn(Optional.of(chamado));

            assertThrows(ConflitoException.class, () -> chamadoService.agendarVisita(1L, dto, autor));
            Mockito.verify(chamadoRepository, Mockito.never()).save(Mockito.any(Chamado.class));
        }
    }

    @Nested
    @DisplayName("Atribuir chamado")
    class AtribuirTest {

        @Test
        @DisplayName("Técnico deve atribuir o chamado ENVIADO a si mesmo e mover para APROVADO_PELO_TECNICO")
        void tecnicoDeveAtribuirChamadoASiMesmo() {
            UUID tecnicoId = UUID.randomUUID();
            Usuario tecnico = usuario(tecnicoId, Perfil.TECNICO);
            Usuario cliente = usuario(UUID.randomUUID(), Perfil.CLIENTE);
            Chamado chamado = chamado(1L, cliente, null, StatusChamadoEnum.ENVIADO);
            AutorAutenticado autor = new AutorAutenticado(tecnicoId, Perfil.TECNICO);

            AtribuicaoDto dto = new AtribuicaoDto(); // corpo vazio = "atribuir a mim"

            Mockito.when(chamadoRepository.findById(1L)).thenReturn(Optional.of(chamado));
            Mockito.when(usuarioRepository.findById(tecnicoId)).thenReturn(Optional.of(tecnico));
            Mockito.when(chamadoRepository.save(Mockito.any(Chamado.class))).thenAnswer(i -> i.getArgument(0));
            Mockito.when(mapper.toDto(Mockito.any(Chamado.class))).thenReturn(new ChamadoDto());

            ChamadoDto resultado = chamadoService.atribuir(1L, dto, autor);

            assertNotNull(resultado);
            assertEquals(tecnico, chamado.getTecnico());
            assertEquals(StatusChamadoEnum.APROVADO_PELO_TECNICO, chamado.statusAtual());
            Mockito.verify(publisher).publishEvent(Mockito.any(StatusChamadoAlteradoEvento.class));
        }

        @Test
        @DisplayName("Admin deve redesignar chamado já atribuído para outro técnico")
        void adminDeveRedesignarParaOutroTecnico() {
            UUID adminId = UUID.randomUUID();
            UUID tecnicoAtualId = UUID.randomUUID();
            UUID novoTecnicoId = UUID.randomUUID();
            Usuario admin = usuario(adminId, Perfil.ADMIN);
            Usuario tecnicoAtual = usuario(tecnicoAtualId, Perfil.TECNICO);
            Usuario novoTecnico = usuario(novoTecnicoId, Perfil.TECNICO);
            Usuario cliente = usuario(UUID.randomUUID(), Perfil.CLIENTE);
            Chamado chamado = chamado(1L, cliente, tecnicoAtual, StatusChamadoEnum.APROVADO_PELO_TECNICO);
            AutorAutenticado autor = new AutorAutenticado(adminId, Perfil.ADMIN);

            AtribuicaoDto dto = new AtribuicaoDto();
            dto.setTecnicoId(novoTecnicoId);
            dto.setMotivo("Técnico anterior de férias");

            Mockito.when(chamadoRepository.findById(1L)).thenReturn(Optional.of(chamado));
            Mockito.when(usuarioRepository.findById(adminId)).thenReturn(Optional.of(admin));
            Mockito.when(usuarioRepository.findById(novoTecnicoId)).thenReturn(Optional.of(novoTecnico));
            Mockito.when(chamadoRepository.save(Mockito.any(Chamado.class))).thenAnswer(i -> i.getArgument(0));
            Mockito.when(mapper.toDto(Mockito.any(Chamado.class))).thenReturn(new ChamadoDto());

            ChamadoDto resultado = chamadoService.atribuir(1L, dto, autor);

            assertNotNull(resultado);
            assertEquals(novoTecnico, chamado.getTecnico());
            Mockito.verify(redesignacaoRepository).save(Mockito.any(Redesignacao.class));
        }

        @Test
        @DisplayName("Redesignação sem motivo deve lançar RegraDeNegocioException")
        void redesignacaoSemMotivoDeveLancarException() {
            UUID adminId = UUID.randomUUID();
            Usuario admin = usuario(adminId, Perfil.ADMIN);
            Usuario tecnicoAtual = usuario(UUID.randomUUID(), Perfil.TECNICO);
            Usuario cliente = usuario(UUID.randomUUID(), Perfil.CLIENTE);
            Chamado chamado = chamado(1L, cliente, tecnicoAtual, StatusChamadoEnum.APROVADO_PELO_TECNICO);
            AutorAutenticado autor = new AutorAutenticado(adminId, Perfil.ADMIN);

            AtribuicaoDto dto = new AtribuicaoDto();
            dto.setTecnicoId(UUID.randomUUID());
            // sem motivo

            Mockito.when(chamadoRepository.findById(1L)).thenReturn(Optional.of(chamado));
            Mockito.when(usuarioRepository.findById(adminId)).thenReturn(Optional.of(admin));

            assertThrows(RegraDeNegocioException.class, () -> chamadoService.atribuir(1L, dto, autor));
            Mockito.verify(redesignacaoRepository, Mockito.never()).save(Mockito.any(Redesignacao.class));
        }
    }

    @Nested
    @DisplayName("Atualizar status")
    class AtualizarStatusTest {

        @Test
        @DisplayName("Técnico deve aprovar o chamado (ENVIADO -> APROVADO_PELO_TECNICO) e virar responsável")
        void tecnicoDeveAprovarChamado() {
            UUID tecnicoId = UUID.randomUUID();
            Usuario tecnico = usuario(tecnicoId, Perfil.TECNICO);
            Usuario cliente = usuario(UUID.randomUUID(), Perfil.CLIENTE);
            Chamado chamado = chamado(1L, cliente, null, StatusChamadoEnum.ENVIADO);
            AutorAutenticado autor = new AutorAutenticado(tecnicoId, Perfil.TECNICO);

            Mockito.when(chamadoRepository.findById(1L)).thenReturn(Optional.of(chamado));
            Mockito.when(usuarioRepository.findById(tecnicoId)).thenReturn(Optional.of(tecnico));
            Mockito.when(chamadoRepository.save(Mockito.any(Chamado.class))).thenAnswer(i -> i.getArgument(0));
            Mockito.when(mapper.toDto(Mockito.any(Chamado.class))).thenReturn(new ChamadoDto());

            ChamadoDto resultado = chamadoService.atualizarStatus(1L, StatusChamadoEnum.APROVADO_PELO_TECNICO, autor);

            assertNotNull(resultado);
            assertEquals(StatusChamadoEnum.APROVADO_PELO_TECNICO, chamado.statusAtual());
            assertEquals(tecnico, chamado.getTecnico());
            Mockito.verify(publisher).publishEvent(Mockito.any(StatusChamadoAlteradoEvento.class));
        }

        @Test
        @DisplayName("Cliente dono deve aprovar o serviço (CONTATO_DO_TECNICO -> APROVACAO_DO_SERVICO)")
        void clienteDeveAprovarServico() {
            UUID clienteId = UUID.randomUUID();
            Usuario cliente = usuario(clienteId, Perfil.CLIENTE);
            Usuario tecnico = usuario(UUID.randomUUID(), Perfil.TECNICO);
            Chamado chamado = chamado(1L, cliente, tecnico, StatusChamadoEnum.CONTATO_DO_TECNICO);
            AutorAutenticado autor = new AutorAutenticado(clienteId, Perfil.CLIENTE);

            Mockito.when(chamadoRepository.findById(1L)).thenReturn(Optional.of(chamado));
            Mockito.when(usuarioRepository.findById(clienteId)).thenReturn(Optional.of(cliente));
            Mockito.when(chamadoRepository.save(Mockito.any(Chamado.class))).thenAnswer(i -> i.getArgument(0));
            Mockito.when(mapper.toDto(Mockito.any(Chamado.class))).thenReturn(new ChamadoDto());

            ChamadoDto resultado = chamadoService.atualizarStatus(1L, StatusChamadoEnum.APROVACAO_DO_SERVICO, autor);

            assertNotNull(resultado);
            assertEquals(StatusChamadoEnum.APROVACAO_DO_SERVICO, chamado.statusAtual());
        }

        @Test
        @DisplayName("Transição que pula etapas deve lançar ConflitoException")
        void transicaoInvalidaDeveLancarException() {
            UUID tecnicoId = UUID.randomUUID();
            Usuario cliente = usuario(UUID.randomUUID(), Perfil.CLIENTE);
            Chamado chamado = chamado(1L, cliente, null, StatusChamadoEnum.ENVIADO);
            AutorAutenticado autor = new AutorAutenticado(tecnicoId, Perfil.TECNICO);

            Mockito.when(chamadoRepository.findById(1L)).thenReturn(Optional.of(chamado));

            // De ENVIADO só se pode ir para APROVADO_PELO_TECNICO; pular para APROVACAO_DO_SERVICO é inválido.
            assertThrows(ConflitoException.class,
                    () -> chamadoService.atualizarStatus(1L, StatusChamadoEnum.APROVACAO_DO_SERVICO, autor));
            Mockito.verify(chamadoRepository, Mockito.never()).save(Mockito.any(Chamado.class));
        }

        @Test
        @DisplayName("Cliente não pode aprovar pelo técnico, deve lançar AcessoNegadoException")
        void clienteNaoPodeAprovarPeloTecnico() {
            UUID clienteId = UUID.randomUUID();
            Usuario cliente = usuario(clienteId, Perfil.CLIENTE);
            Chamado chamado = chamado(1L, cliente, null, StatusChamadoEnum.ENVIADO);
            AutorAutenticado autor = new AutorAutenticado(clienteId, Perfil.CLIENTE);

            Mockito.when(chamadoRepository.findById(1L)).thenReturn(Optional.of(chamado));
            Mockito.when(usuarioRepository.findById(clienteId)).thenReturn(Optional.of(cliente));

            assertThrows(AcessoNegadoException.class,
                    () -> chamadoService.atualizarStatus(1L, StatusChamadoEnum.APROVADO_PELO_TECNICO, autor));
            Mockito.verify(chamadoRepository, Mockito.never()).save(Mockito.any(Chamado.class));
        }
    }
}
