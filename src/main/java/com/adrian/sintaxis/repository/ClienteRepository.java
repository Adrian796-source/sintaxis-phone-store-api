package com.adrian.sintaxis.repository;

import com.adrian.sintaxis.model.Cliente;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface ClienteRepository extends JpaRepository<Cliente, Long> {
    List<Cliente> findByNombreContainingIgnoreCase(String nombre);

    /**
     * Resuelve el cliente por email de forma determinista.
     * Prioriza el registro ACTIVO y, ante empates, el más reciente.
     * Evita que un cliente dado de baja (borrado lógico) tape al cliente vigente
     * cuando ambos comparten el mismo email.
     */
    Optional<Cliente> findFirstByEmailOrderByActivoDescIdClienteDesc(String email);

    /**
     * Se mantiene el nombre histórico para no romper llamadas existentes,
     * pero ahora delega en una consulta ordenada y determinista.
     */
    default Optional<Cliente> findFirstByEmail(String email) {
        return findFirstByEmailOrderByActivoDescIdClienteDesc(email);
    }

    List<Cliente> findByEsVipTrue();
    List<Cliente> findByActivoTrue();
}
