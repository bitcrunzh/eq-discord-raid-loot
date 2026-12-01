package eqloot.server.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.concurrent.ThreadLocalRandom;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

import eqloot.server.TestcontainersConfiguration;
import eqloot.server.registry.CharacterType;
import eqloot.server.registry.persistence.DiscordServerEntity;
import eqloot.server.registry.persistence.DiscordServerRepository;
import eqloot.server.registry.persistence.EqCharacterEntity;
import eqloot.server.registry.persistence.EqCharacterRepository;
import eqloot.server.registry.persistence.MemberEntity;
import eqloot.server.registry.persistence.MemberRepository;
import eqloot.shared.EqClass;
import eqloot.shared.EqRace;
import jakarta.persistence.EntityManager;

/**
 * Acceptance tests for spec 002 task T2: the V2 schema keeps Discord servers apart (AC16)
 * and the database enforces the uniqueness parts of R4, R5 and R7.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class RegistrySchemaAcceptanceTest {

    @Autowired
    DiscordServerRepository servers;

    @Autowired
    MemberRepository members;

    @Autowired
    EqCharacterRepository characters;

    @Autowired
    EntityManager entityManager;

    // ---------------------------------------------------------------- AC16

    @Test
    @DisplayName("AC16: the same Discord user in two servers is two separate members")
    void ac16_sameDiscordUserIsASeparateMemberPerServer() {
        // Given two servers and one Discord user
        DiscordServerEntity serverA = server("Guild A");
        DiscordServerEntity serverB = server("Guild B");
        long discordUserId = snowflake();

        // When the user becomes a member of both
        MemberEntity inA = members.saveAndFlush(new MemberEntity(serverA, discordUserId, "Brian"));
        MemberEntity inB = members.saveAndFlush(new MemberEntity(serverB, discordUserId, "Brian"));

        // Then there are two members, one per server
        assertThat(inA.getId()).isNotEqualTo(inB.getId());
        assertThat(members.findByServerIdAndDiscordUserId(serverA.getId(), discordUserId))
                .get().extracting(MemberEntity::getId).isEqualTo(inA.getId());
        assertThat(members.findByServerIdAndDiscordUserId(serverB.getId(), discordUserId))
                .get().extracting(MemberEntity::getId).isEqualTo(inB.getId());
        assertThat(members.findByServerId(serverA.getId()))
                .extracting(MemberEntity::getId).containsExactly(inA.getId());
    }

    @Test
    @DisplayName("AC16: a Discord user is at most one member within one server")
    void ac16_discordUserIsOneMemberPerServer() {
        DiscordServerEntity serverA = server("Guild A");
        long discordUserId = snowflake();
        members.saveAndFlush(new MemberEntity(serverA, discordUserId, "Brian"));

        assertThatThrownBy(() ->
                members.saveAndFlush(new MemberEntity(serverA, discordUserId, "Brian again")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("AC16: each server has its own characters, so the same name can be owned in both")
    void ac16_sameCharacterNameInTwoServersIsAllowedAndKeptApart() {
        // Given two servers with one member each
        DiscordServerEntity serverA = server("Guild A");
        DiscordServerEntity serverB = server("Guild B");
        MemberEntity memberA = member(serverA, "Brian");
        MemberEntity memberB = member(serverB, "Someone else");

        // When each member registers an active main Cleric named Aryn
        EqCharacterEntity arynA = characters.saveAndFlush(
                character(serverA, memberA, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN));
        EqCharacterEntity arynB = characters.saveAndFlush(
                character(serverB, memberB, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN));

        // Then both exist, and each server lists only its own character
        assertThat(arynA.getId()).isNotEqualTo(arynB.getId());
        assertThat(characters.findByServerId(serverA.getId()))
                .extracting(EqCharacterEntity::getId).containsExactly(arynA.getId());
        assertThat(characters.findByServerId(serverB.getId()))
                .extracting(EqCharacterEntity::getId).containsExactly(arynB.getId());
    }

    @Test
    @DisplayName("AC16: each server has its own settings")
    void ac16_settingsAreKeptPerServer() {
        // Given two servers, both with default settings
        DiscordServerEntity serverA = server("Guild A");
        DiscordServerEntity serverB = server("Guild B");
        assertThat(serverA.isApprovalRequired()).isFalse();
        assertThat(serverB.isApprovalRequired()).isFalse();

        // When server A turns approval on and sets its officer role
        long officerRoleA = snowflake();
        serverA.setApprovalRequired(true);
        serverA.setOfficerRoleId(officerRoleA);
        servers.saveAndFlush(serverA);
        entityManager.clear();

        // Then only server A has those settings
        DiscordServerEntity reloadedA = servers.findById(serverA.getId()).orElseThrow();
        DiscordServerEntity reloadedB = servers.findById(serverB.getId()).orElseThrow();
        assertThat(reloadedA.isApprovalRequired()).isTrue();
        assertThat(reloadedA.getOfficerRoleId()).isEqualTo(officerRoleA);
        assertThat(reloadedB.isApprovalRequired()).isFalse();
        assertThat(reloadedB.getOfficerRoleId()).isNull();
    }

    // ---------------------------------------------------------------- R4

    @Test
    @DisplayName("R4: a second active main for the same member is refused by the database")
    void r4_secondActiveMainForSameMemberIsRefused() {
        DiscordServerEntity server = server("Guild A");
        MemberEntity member = member(server, "Brian");
        characters.saveAndFlush(
                character(server, member, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN));

        assertThatThrownBy(() -> characters.saveAndFlush(
                character(server, member, "Bolt", EqClass.WARRIOR, EqRace.OGRE, CharacterType.MAIN)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("R4: a member can have one main and several alts")
    void r4_oneMainAndAltsAreAllowed() {
        DiscordServerEntity server = server("Guild A");
        MemberEntity member = member(server, "Brian");
        characters.saveAndFlush(
                character(server, member, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN));
        characters.saveAndFlush(
                character(server, member, "Bolt", EqClass.WARRIOR, EqRace.OGRE, CharacterType.ALT));
        characters.saveAndFlush(
                character(server, member, "Cyra", EqClass.WIZARD, EqRace.GNOME, CharacterType.ALT));

        assertThat(characters.findByServerId(server.getId())).hasSize(3);
    }

    @Test
    @DisplayName("R4: two different members can each have a main")
    void r4_eachMemberHasTheirOwnMain() {
        DiscordServerEntity server = server("Guild A");
        MemberEntity first = member(server, "Brian");
        MemberEntity second = member(server, "Someone else");
        characters.saveAndFlush(
                character(server, first, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN));
        characters.saveAndFlush(
                character(server, second, "Bolt", EqClass.WARRIOR, EqRace.OGRE, CharacterType.MAIN));

        assertThat(characters.findByServerId(server.getId())).hasSize(2);
    }

    @Test
    @DisplayName("R4: a removed main does not count, so the member can have a new main")
    void r4_removedMainDoesNotBlockNewMain() {
        DiscordServerEntity server = server("Guild A");
        MemberEntity member = member(server, "Brian");
        EqCharacterEntity oldMain = characters.saveAndFlush(
                character(server, member, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN));
        oldMain.setRemovedAt(Instant.now());
        characters.saveAndFlush(oldMain);

        EqCharacterEntity newMain = characters.saveAndFlush(
                character(server, member, "Bolt", EqClass.WARRIOR, EqRace.OGRE, CharacterType.MAIN));

        assertThat(newMain.getId()).isNotNull();
    }

    // ---------------------------------------------------------------- R5

    @Test
    @DisplayName("R5: a persona with the same name and a different class is allowed")
    void r5_personaWithDifferentClassIsAllowed() {
        DiscordServerEntity server = server("Guild A");
        MemberEntity member = member(server, "Brian");
        EqCharacterEntity aryn = characters.saveAndFlush(
                character(server, member, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN));

        EqCharacterEntity persona =
                character(server, member, "Aryn", EqClass.WIZARD, EqRace.GNOME, CharacterType.PERSONA);
        persona.setPersonaOf(aryn);
        EqCharacterEntity saved = characters.saveAndFlush(persona);

        assertThat(saved.getId()).isNotNull();
        assertThat(saved.getPersonaOf().getId()).isEqualTo(aryn.getId());
        assertThat(saved.getEqClass()).isEqualTo(EqClass.WIZARD);
        assertThat(saved.getRace()).isEqualTo(EqRace.GNOME);
    }

    @Test
    @DisplayName("R5: a persona that repeats the class of its character is refused by the database")
    void r5_personaWithSameClassIsRefused() {
        DiscordServerEntity server = server("Guild A");
        MemberEntity member = member(server, "Brian");
        EqCharacterEntity aryn = characters.saveAndFlush(
                character(server, member, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN));

        EqCharacterEntity persona =
                character(server, member, "Aryn", EqClass.CLERIC, EqRace.DWARF, CharacterType.PERSONA);
        persona.setPersonaOf(aryn);

        assertThatThrownBy(() -> characters.saveAndFlush(persona))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("R5: two personas of the same name cannot share a class")
    void r5_twoPersonasWithSameClassAreRefused() {
        DiscordServerEntity server = server("Guild A");
        MemberEntity member = member(server, "Brian");
        EqCharacterEntity aryn = characters.saveAndFlush(
                character(server, member, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN));
        EqCharacterEntity first =
                character(server, member, "Aryn", EqClass.WIZARD, EqRace.GNOME, CharacterType.PERSONA);
        first.setPersonaOf(aryn);
        characters.saveAndFlush(first);

        EqCharacterEntity second =
                character(server, member, "Aryn", EqClass.WIZARD, EqRace.HIGH_ELF, CharacterType.PERSONA);
        second.setPersonaOf(aryn);

        assertThatThrownBy(() -> characters.saveAndFlush(second))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("R5: a removed persona does not block a new persona of that class")
    void r5_removedPersonaDoesNotBlockSameClass() {
        DiscordServerEntity server = server("Guild A");
        MemberEntity member = member(server, "Brian");
        EqCharacterEntity aryn = characters.saveAndFlush(
                character(server, member, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN));
        EqCharacterEntity old =
                character(server, member, "Aryn", EqClass.WIZARD, EqRace.GNOME, CharacterType.PERSONA);
        old.setPersonaOf(aryn);
        old = characters.saveAndFlush(old);
        old.setRemovedAt(Instant.now());
        characters.saveAndFlush(old);

        EqCharacterEntity replacement =
                character(server, member, "Aryn", EqClass.WIZARD, EqRace.ERUDITE, CharacterType.PERSONA);
        replacement.setPersonaOf(aryn);

        assertThat(characters.saveAndFlush(replacement).getId()).isNotNull();
    }

    // ---------------------------------------------------------------- R7

    @Test
    @DisplayName("R7: another member cannot hold an active character with the same name")
    void r7_sameNameForAnotherMemberIsRefused() {
        DiscordServerEntity server = server("Guild A");
        MemberEntity owner = member(server, "Brian");
        MemberEntity other = member(server, "Someone else");
        characters.saveAndFlush(
                character(server, owner, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN));

        assertThatThrownBy(() -> characters.saveAndFlush(
                character(server, other, "Aryn", EqClass.WARRIOR, EqRace.BARBARIAN, CharacterType.ALT)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("R7: names are compared case-insensitively")
    void r7_sameNameInDifferentCaseIsRefused() {
        DiscordServerEntity server = server("Guild A");
        MemberEntity owner = member(server, "Brian");
        MemberEntity other = member(server, "Someone else");
        EqCharacterEntity aryn = characters.saveAndFlush(
                character(server, owner, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN));
        assertThat(aryn.getNameKey()).isEqualTo("aryn");

        assertThatThrownBy(() -> characters.saveAndFlush(
                character(server, other, "ARYN", EqClass.WARRIOR, EqRace.BARBARIAN, CharacterType.ALT)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("R7: a removed character's name can be registered again")
    void r7_removedCharacterFreesTheName() {
        DiscordServerEntity server = server("Guild A");
        MemberEntity owner = member(server, "Brian");
        MemberEntity other = member(server, "Someone else");
        EqCharacterEntity aryn = characters.saveAndFlush(
                character(server, owner, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN));
        aryn.setRemovedAt(Instant.now());
        characters.saveAndFlush(aryn);

        EqCharacterEntity again = characters.saveAndFlush(
                character(server, other, "Aryn", EqClass.WARRIOR, EqRace.BARBARIAN, CharacterType.MAIN));

        assertThat(again.getId()).isNotNull();
    }

    @Test
    @DisplayName("R7: personas of a name do not count as another owner of that name")
    void r7_personaDoesNotConflictWithItsCharacter() {
        DiscordServerEntity server = server("Guild A");
        MemberEntity owner = member(server, "Brian");
        EqCharacterEntity aryn = characters.saveAndFlush(
                character(server, owner, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN));
        EqCharacterEntity persona =
                character(server, owner, "Aryn", EqClass.WIZARD, EqRace.GNOME, CharacterType.PERSONA);
        persona.setPersonaOf(aryn);
        characters.saveAndFlush(persona);

        assertThat(characters.findByServerId(server.getId())).hasSize(2);
    }

    // ---------------------------------------------------------------- helpers

    private DiscordServerEntity server(String name) {
        return servers.saveAndFlush(new DiscordServerEntity(snowflake(), name));
    }

    private MemberEntity member(DiscordServerEntity server, String displayName) {
        return members.saveAndFlush(new MemberEntity(server, snowflake(), displayName));
    }

    private static EqCharacterEntity character(DiscordServerEntity server, MemberEntity member, String name,
            EqClass eqClass, EqRace race, CharacterType type) {
        return new EqCharacterEntity(server, member, name, eqClass, race, type);
    }

    private static long snowflake() {
        return ThreadLocalRandom.current().nextLong(100_000_000_000_000_000L, Long.MAX_VALUE);
    }
}
