package eqloot.server.registry.persistence;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import eqloot.server.registry.CharacterType;
import jakarta.persistence.LockModeType;

public interface EqCharacterRepository extends JpaRepository<EqCharacterEntity, Long> {

    List<EqCharacterEntity> findByServerId(long serverId);

    List<EqCharacterEntity> findByMemberId(long memberId);

    /** A member's characters that are not removed (R16). */
    List<EqCharacterEntity> findByMemberIdAndRemovedAtIsNull(long memberId);

    /** A member's characters of one type that are not removed, for example their main (R4). */
    List<EqCharacterEntity> findByMemberIdAndTypeAndRemovedAtIsNull(long memberId, CharacterType type);

    /** Characters in a server with this lower-case name that are not removed (R7, R17). */
    List<EqCharacterEntity> findByServerIdAndNameKeyAndRemovedAtIsNull(long serverId, String nameKey);

    /**
     * A character, locked for the rest of the transaction, so a persona cannot be added to it
     * while it is renamed or removed (R5).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from EqCharacterEntity c where c.id = :id")
    Optional<EqCharacterEntity> findByIdForUpdate(long id);

    /**
     * Like {@link #findByServerIdAndNameKeyAndRemovedAtIsNull}, but locks the characters found
     * for the rest of the transaction, so a persona's character cannot be renamed or removed
     * while the persona is added (R5).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<EqCharacterEntity> findForUpdateByServerIdAndNameKeyAndRemovedAtIsNull(long serverId, String nameKey);

    /** The personas of a character that are not removed (R5). */
    List<EqCharacterEntity> findByPersonaOfIdAndRemovedAtIsNull(long personaOfId);
}
