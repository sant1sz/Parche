package com.sant1sz.parche.repository;

import com.sant1sz.parche.model.Rol;
import com.sant1sz.parche.model.SuscripcionPush;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SuscripcionPushRepository extends JpaRepository<SuscripcionPush, Long> {

    /**
     * Guarda la suscripción de este dispositivo o la renueva. Si el endpoint ya estaba (el mismo
     * navegador, quizá con otra persona que ingresó después), pasa a ser de quien la envía ahora: el
     * endpoint identifica al dispositivo, no a la persona.
     */
    @Modifying
    @Query(value = """
            insert into suscripcion_push (id_negocio, id_usuario, endpoint, p256dh, auth, creada_en, vista_en)
            values (:idNegocio, :idUsuario, :endpoint, :p256dh, :auth, :ahora, :ahora)
            on conflict (endpoint) do update set
                id_negocio = excluded.id_negocio,
                id_usuario = excluded.id_usuario,
                p256dh = excluded.p256dh,
                auth = excluded.auth,
                creada_en = case when suscripcion_push.id_usuario = excluded.id_usuario
                                 then suscripcion_push.creada_en else excluded.creada_en end,
                vista_en = excluded.vista_en
            """, nativeQuery = true)
    void guardar(
            @Param("idNegocio") Long idNegocio,
            @Param("idUsuario") Long idUsuario,
            @Param("endpoint") String endpoint,
            @Param("p256dh") String p256dh,
            @Param("auth") String auth,
            @Param("ahora") Instant ahora);

    /** Deja solo las {@code maximo} más recientes de la persona (un celular nuevo no acumula viejos). */
    @Modifying
    @Query(value = """
            delete from suscripcion_push
            where id_usuario = :idUsuario
              and id not in (select id from suscripcion_push where id_usuario = :idUsuario
                             order by vista_en desc, id desc limit :maximo)
            """, nativeQuery = true)
    int recortar(@Param("idUsuario") Long idUsuario, @Param("maximo") int maximo);

    @Modifying
    @Query("delete from SuscripcionPush s where s.endpoint = :endpoint and s.idUsuario = :idUsuario")
    int borrarDe(@Param("idUsuario") Long idUsuario, @Param("endpoint") String endpoint);

    List<SuscripcionPush> findByIdUsuarioAndVistaEnAfter(Long idUsuario, Instant desde);

    /** Las vigentes de las personas del negocio con esos roles, si ellas y su negocio siguen activos. */
    @Query("""
            select s from SuscripcionPush s, Usuario u
            where u.id = s.idUsuario and s.idNegocio = :idNegocio and u.negocio.id = :idNegocio
              and u.activo = true and u.negocio.activo = true
              and u.rol in :roles and s.vistaEn > :desde
            """)
    List<SuscripcionPush> paraEnviar(
            @Param("idNegocio") Long idNegocio, @Param("roles") Collection<Rol> roles, @Param("desde") Instant desde);

    /** Lo que ya no sirve en el negocio: sin verse desde hace 30 días, o de un usuario o negocio inactivo. */
    @Modifying
    @Query(value = """
            delete from suscripcion_push s
            where s.id_negocio = :idNegocio
              and (s.vista_en <= :desde
                   or exists (select 1 from usuario u join negocio n on n.id = u.id_negocio
                              where u.id = s.id_usuario and (not u.activo or not n.activo)))
            """, nativeQuery = true)
    int borrarVencidas(@Param("idNegocio") Long idNegocio, @Param("desde") Instant desde);
}
