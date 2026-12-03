package com.sant1sz.parche.repository;

import com.sant1sz.parche.model.Usuario;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface UsuarioRepository extends JpaRepository<Usuario, Long> {

    /** Para el ingreso: busca por correo sin importar mayúsculas (como el índice único), activo o no. */
    @Query("select u from Usuario u join fetch u.negocio where lower(u.correo) = lower(:correo)")
    Optional<Usuario> buscarPorCorreo(String correo);

    /** Para cada petición con sesión: solo si el usuario y su negocio siguen activos. */
    @Query("""
            select u from Usuario u join fetch u.negocio n
            where u.id = :id and u.activo = true and n.activo = true
            """)
    Optional<Usuario> buscarActivo(Long id);

    /** Los que siguen activos (ellos y su negocio), con su negocio, en una consulta. */
    @Query("""
            select u from Usuario u join fetch u.negocio n
            where u.id in :ids and u.activo = true and n.activo = true
            """)
    List<Usuario> buscarActivos(Collection<Long> ids);
}
