package com.adrian.sintaxis.repository;

import com.adrian.sintaxis.model.Usuario;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UsuarioRepository extends JpaRepository<Usuario, Long> {

    /**
     * Búsqueda determinista e insensible a mayúsculas/minúsculas.
     * Si existieran filas históricas duplicadas, devuelve la más reciente
     * en lugar de lanzar NonUniqueResultException y romper la autenticación.
     */
    Optional<Usuario> findFirstByEmailIgnoreCaseOrderByIdUsuarioDesc(String email);

    /**
     * Se mantiene el nombre histórico para no romper llamadas existentes,
     * pero ahora delega en una consulta segura y determinista.
     */
    default Optional<Usuario> findByEmail(String email) {
        return findFirstByEmailIgnoreCaseOrderByIdUsuarioDesc(email);
    }

    boolean existsByEmailIgnoreCase(String email);

    /**
     * Comprobación insensible a mayúsculas/minúsculas para impedir
     * registros duplicados con distinto casing (Juan@x.com vs juan@x.com).
     */
    default boolean existsByEmail(String email) {
        return existsByEmailIgnoreCase(email);
    }

    Optional<Usuario> findByResetToken(String resetToken);

    /**
     * Resuelve el usuario propietario de un perfil comercial. Se usa como
     * respaldo cuando la relación inversa Cliente.usuario no está inicializada
     * en el contexto de persistencia actual.
     */
    Optional<Usuario> findByClienteIdCliente(Long idCliente);

    /**
     * Usuarios ordenados del más nuevo al más antiguo.
     * El ID es secuencial, por lo que refleja el orden de alta/registro.
     */
    List<Usuario> findAllByOrderByIdUsuarioDesc();
}
