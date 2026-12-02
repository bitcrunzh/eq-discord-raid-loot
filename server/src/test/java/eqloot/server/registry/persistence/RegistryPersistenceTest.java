package eqloot.server.registry.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

import eqloot.server.TestcontainersConfiguration;
import eqloot.server.registry.ChangeKind;
import eqloot.server.registry.ChangeStatus;
import eqloot.server.registry.CharacterState;
import eqloot.server.registry.CharacterType;
import eqloot.shared.EqClass;
import eqloot.shared.EqRace;
import jakarta.persistence.EntityManager;

/** Mapping tests for the V2 and V3 tables not covered by the acceptance tests. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class RegistryPersistenceTest {

    private static final Instant T0 = Instant.parse("2026-01-02T03:04:05Z");

    @Autowired
    DiscordServerRepository servers;

    @Autowired
    MemberRepository members;

    @Autowired
    EqCharacterRepository characters;

    @Autowired
    CharacterChangeRepository changes;

    @Autowired
    RosterImportRepository rosterImports;

    @Autowired
    EntityManager entityManager;

    @Test
    void rosterImportKeepsItsNames() {
        DiscordServerEntity server = servers.saveAndFlush(new DiscordServerEntity(1001L, "Guild"));
        MemberEntity officer = members.saveAndFlush(new MemberEntity(server, 2001L, "Officer"));
        RosterImportEntity saved = rosterImports.saveAndFlush(
                new RosterImportEntity(server, officer, List.of("Aryn", "Bolt", "Cyra"), T0));
        entityManager.clear();

        List<RosterImportEntity> reloaded = rosterImports.findByServerIdOrderByUploadedAtDesc(server.getId());
        assertThat(reloaded).extracting(RosterImportEntity::getId).containsExactly(saved.getId());
        assertThat(reloaded.getFirst().getNames()).containsExactly("Aryn", "Bolt", "Cyra");
        assertThat(reloaded.getFirst().getUploadedAt()).isEqualTo(T0);
    }

    @Test
    void pendingCharacterChangeIsStoredAndFoundPerServer() {
        DiscordServerEntity server = servers.saveAndFlush(new DiscordServerEntity(1002L, "Guild"));
        MemberEntity member = members.saveAndFlush(new MemberEntity(server, 2002L, "Brian"));
        EqCharacterEntity aryn = new EqCharacterEntity(server, member, "Aryn", EqClass.CLERIC, EqRace.HUMAN,
                CharacterType.ALT);
        aryn.setState(CharacterState.PENDING);
        aryn = characters.saveAndFlush(aryn);
        CharacterChangeEntity change = changes.saveAndFlush(
                new CharacterChangeEntity(aryn, ChangeKind.ADD, CharacterType.ALT, EqClass.CLERIC, member, T0));
        entityManager.clear();

        List<CharacterChangeEntity> pending =
                changes.findByCharacterServerIdAndStatus(server.getId(), ChangeStatus.PENDING);
        assertThat(pending).extracting(CharacterChangeEntity::getId).containsExactly(change.getId());
        assertThat(pending.getFirst().getKind()).isEqualTo(ChangeKind.ADD);
        assertThat(pending.getFirst().getRequestedAt()).isEqualTo(T0);
        assertThat(characters.findById(aryn.getId()).orElseThrow().getState()).isEqualTo(CharacterState.PENDING);
    }

    @Test
    void withdrawnCharacterChangeIsAllowedByTheStatusConstraint() {
        DiscordServerEntity server = servers.saveAndFlush(new DiscordServerEntity(1020L, "Guild"));
        MemberEntity member = members.saveAndFlush(new MemberEntity(server, 2020L, "Brian"));
        EqCharacterEntity aryn = characters.saveAndFlush(new EqCharacterEntity(server, member, "Aryn",
                EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN));
        CharacterChangeEntity change = changes.saveAndFlush(
                new CharacterChangeEntity(aryn, ChangeKind.CHANGE_CLASS, null, EqClass.WARRIOR, member, T0));
        change.setStatus(ChangeStatus.WITHDRAWN);
        change.setDecidedBy(member);
        change.setDecidedAt(T0.plusSeconds(60));
        changes.saveAndFlush(change);
        entityManager.clear();

        Object stored = entityManager
                .createNativeQuery("SELECT status FROM character_change WHERE id = :id")
                .setParameter("id", change.getId())
                .getSingleResult();
        assertThat(stored).isEqualTo("WITHDRAWN");
        CharacterChangeEntity reloaded = changes.findById(change.getId()).orElseThrow();
        assertThat(reloaded.getStatus()).isEqualTo(ChangeStatus.WITHDRAWN);
        assertThat(reloaded.getDecidedAt()).isEqualTo(T0.plusSeconds(60));
        assertThat(changes.findByCharacterServerIdAndStatus(server.getId(), ChangeStatus.PENDING)).isEmpty();
    }

    @Test
    void serverKeepsTheJoinTimeItWasGiven() {
        servers.saveAndFlush(new DiscordServerEntity(1003L, "Guild", T0));
        entityManager.clear();

        assertThat(servers.findById(1003L).orElseThrow().getJoinedAt()).isEqualTo(T0);
    }

    @Test
    void characterCannotBelongToAMemberOfAnotherServer() {
        DiscordServerEntity serverA = servers.saveAndFlush(new DiscordServerEntity(1004L, "Guild A", T0));
        DiscordServerEntity serverB = servers.saveAndFlush(new DiscordServerEntity(1005L, "Guild B", T0));
        MemberEntity inB = members.saveAndFlush(new MemberEntity(serverB, 2004L, "Brian"));

        assertThatThrownBy(() -> characters.saveAndFlush(
                new EqCharacterEntity(serverA, inB, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void personaCannotBelongToACharacterOfAnotherServer() {
        DiscordServerEntity serverA = servers.saveAndFlush(new DiscordServerEntity(1006L, "Guild A", T0));
        DiscordServerEntity serverB = servers.saveAndFlush(new DiscordServerEntity(1007L, "Guild B", T0));
        MemberEntity inA = members.saveAndFlush(new MemberEntity(serverA, 2006L, "Brian"));
        MemberEntity inB = members.saveAndFlush(new MemberEntity(serverB, 2006L, "Brian"));
        EqCharacterEntity arynInB = characters.saveAndFlush(
                new EqCharacterEntity(serverB, inB, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN));
        EqCharacterEntity persona =
                new EqCharacterEntity(serverA, inA, "Aryn", EqClass.WIZARD, EqRace.GNOME, CharacterType.PERSONA);
        persona.setPersonaOf(arynInB);

        assertThatThrownBy(() -> characters.saveAndFlush(persona))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void changeCannotProposePersonaType() {
        DiscordServerEntity server = servers.saveAndFlush(new DiscordServerEntity(1008L, "Guild", T0));
        MemberEntity member = members.saveAndFlush(new MemberEntity(server, 2008L, "Brian"));
        EqCharacterEntity aryn = characters.saveAndFlush(
                new EqCharacterEntity(server, member, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.ALT));

        assertThatThrownBy(() -> changes.saveAndFlush(new CharacterChangeEntity(aryn, ChangeKind.CHANGE_TYPE,
                CharacterType.PERSONA, null, member, T0)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
