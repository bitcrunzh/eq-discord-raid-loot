package eqloot.server.registry.persistence;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import eqloot.server.registry.ChangeStatus;
import jakarta.persistence.LockModeType;

public interface CharacterChangeRepository extends JpaRepository<CharacterChangeEntity, Long> {

    List<CharacterChangeEntity> findByCharacterServerIdAndStatus(long serverId, ChangeStatus status);

    /** A change, locked for the rest of the transaction, so it is not decided twice at once (R10). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from CharacterChangeEntity c where c.id = :id")
    Optional<CharacterChangeEntity> findByIdForUpdate(long id);

    /** A character's changes with this status (R10). */
    List<CharacterChangeEntity> findByCharacterIdAndStatusOrderById(long characterId, ChangeStatus status);

    /** Changes of characters in a server with this status, oldest first, with what a view needs (R11). */
    @Query("""
            select c from CharacterChangeEntity c
            join fetch c.character ch
            join fetch c.requestedBy
            where ch.server.id = :serverId and c.status = :status
            order by c.id""")
    List<CharacterChangeEntity> findWithDetailsByServerIdAndStatus(long serverId, ChangeStatus status);

    /** The changes a member asked for, oldest first, with what a view needs (R10). */
    @Query("""
            select c from CharacterChangeEntity c
            join fetch c.character
            join fetch c.requestedBy r
            where r.id = :memberId
            order by c.id""")
    List<CharacterChangeEntity> findWithDetailsByRequestedById(long memberId);
}
