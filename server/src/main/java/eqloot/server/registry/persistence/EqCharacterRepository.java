package eqloot.server.registry.persistence;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import eqloot.server.registry.CharacterType;

public interface EqCharacterRepository extends JpaRepository<EqCharacterEntity, Long> {

    List<EqCharacterEntity> findByServerId(long serverId);

    List<EqCharacterEntity> findByMemberId(long memberId);

    /** A member's characters that are not removed (R16). */
    List<EqCharacterEntity> findByMemberIdAndRemovedAtIsNull(long memberId);

    /** A member's characters of one type that are not removed, for example their main (R4). */
    List<EqCharacterEntity> findByMemberIdAndTypeAndRemovedAtIsNull(long memberId, CharacterType type);

    /** Characters in a server with this lower-case name that are not removed (R7, R17). */
    List<EqCharacterEntity> findByServerIdAndNameKeyAndRemovedAtIsNull(long serverId, String nameKey);

    /** The personas of a character that are not removed (R5). */
    List<EqCharacterEntity> findByPersonaOfIdAndRemovedAtIsNull(long personaOfId);
}
