package com.frigo.frigotec.repository;

import com.frigo.frigotec.entity.Perfil;
import com.frigo.frigotec.entity.Usuario;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UsuarioRepository extends JpaRepository<Usuario, UUID> {
    boolean existsByCnpj(String cnpj);
    boolean existsByCpf(String cpf);
    boolean existsByEmail(String email);
    boolean existsByCelular(String celular);
    Optional<Usuario> findByEmail(String email);
    List<Usuario> findByPerfilInOrderByNomeCompletoAsc(Collection<Perfil> perfis);

}
