package eqloot.server.registry.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;

import eqloot.server.TestcontainersConfiguration;
import eqloot.server.registry.ChangeKind;
import eqloot.server.registry.ChangeStatus;
import eqloot.server.registry.CharacterState;
import eqloot.server.registry.CharacterType;
import eqloot.shared.EqClass;
import eqloot.shared.EqRace;
import jakarta.persistence.EntityManager;

/** Mapping tests for the V2 tables not covered by the acceptance tests. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class RegistryPersistenceTest {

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
                new RosterImportEntity(server, officer, List.of("Aryn", "Bolt", "Cyra")));
        entityManager.clear();

        List<RosterImportEntity> reloaded = rosterImports.findByServerIdOrderByUploadedAtDesc(server.getId());
        assertThat(reloaded).extracting(RosterImportEntity::getId).containsExactly(saved.getId());
        assertThat(reloaded.getFirst().getNames()).containsExactly("Aryn", "Bolt", "Cyra");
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
                new CharacterChangeEntity(aryn, ChangeKind.ADD, CharacterType.ALT, EqClass.CLERIC, member));
        entityManager.clear();

        List<CharacterChangeEntity> pending =
                changes.findByCharacterServerIdAndStatus(server.getId(), ChangeStatus.PENDING);
        assertThat(pending).extracting(CharacterChangeEntity::getId).containsExactly(change.getId());
        assertThat(pending.getFirst().getKind()).isEqualTo(ChangeKind.ADD);
        assertThat(characters.findById(aryn.getId()).orElseThrow().getState()).isEqualTo(CharacterState.PENDING);
    }
}
