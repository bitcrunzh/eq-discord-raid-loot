package eqloot.server.registry.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import eqloot.server.TestcontainersConfiguration;
import eqloot.server.registry.CharacterState;
import eqloot.server.registry.CharacterType;
import eqloot.server.registry.domain.ConcurrentChangeException;
import eqloot.server.registry.domain.Member;
import eqloot.server.registry.domain.RegisteredCharacter;
import eqloot.shared.EqClass;
import eqloot.shared.EqRace;

/** The JPA adapter of the registry's {@code CharacterStore} port: mapping and error translation. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class JpaCharacterStoreTest {

    private static final Instant T0 = Instant.parse("2026-01-02T03:04:05Z");

    @Autowired
    JpaCharacterStore store;

    @Autowired
    DiscordServerRepository servers;

    @Autowired
    MemberRepository members;

    @Autowired
    PlatformTransactionManager transactionManager;

    private TransactionTemplate transaction;
    private Member member;
    private long discordUserId;

    @BeforeEach
    void setUp() {
        transaction = new TransactionTemplate(transactionManager);
        DiscordServerEntity server = servers.saveAndFlush(new DiscordServerEntity(snowflake(), "Guild", T0));
        discordUserId = snowflake();
        MemberEntity entity = members.saveAndFlush(new MemberEntity(server, discordUserId, "Member"));
        member = new Member(entity.getId(), server.getId());
    }

    @Test
    void savedCharactersAreFoundAgainWithTheirValues() {
        RegisteredCharacter persona = inTransaction(() -> {
            assertThat(store.findMember(member.serverId(), discordUserId)).contains(member);
            RegisteredCharacter aryn = store.save(character("Aryn", EqClass.CLERIC, CharacterType.MAIN, null));
            return store.save(new RegisteredCharacter(null, member.serverId(), member.id(), "Aryn", EqClass.WIZARD,
                    EqRace.GNOME, CharacterType.PERSONA, aryn.id(), CharacterState.ACTIVE, null));
        });

        RegisteredCharacter found = inTransaction(() -> store.findForChange(persona.id()).orElseThrow());

        assertThat(found).isEqualTo(persona);
        assertThat(inTransaction(() -> store.findActivePersonasOf(persona.personaOfId())))
                .containsExactly(persona);
        assertThat(inTransaction(() -> store.findActiveByNameForChange(member.serverId(), "aryn")))
                .hasSize(2);
    }

    @Test
    void updateReplacesTheStoredValues() {
        RegisteredCharacter aryn = inTransaction(() ->
                store.save(character("Aryn", EqClass.CLERIC, CharacterType.MAIN, null)));
        RegisteredCharacter changed = new RegisteredCharacter(aryn.id(), aryn.serverId(), aryn.memberId(), "Arynn",
                EqClass.PALADIN, EqRace.HUMAN, CharacterType.ALT, null, CharacterState.ACTIVE, T0);

        inTransaction(() -> store.save(changed));

        assertThat(inTransaction(() -> store.findForChange(aryn.id()).orElseThrow())).isEqualTo(changed);
        assertThat(inTransaction(() -> store.findActiveOfMember(member.id()))).isEmpty();
    }

    @Test
    void uniqueIndexViolationIsReportedAsAConcurrentChange() {
        inTransaction(() -> store.save(character("Aryn", EqClass.CLERIC, CharacterType.MAIN, null)));

        assertThatThrownBy(() -> inTransaction(() ->
                store.save(character("Bolt", EqClass.WARRIOR, CharacterType.MAIN, null))))
                .isInstanceOf(ConcurrentChangeException.class);
        assertThat(inTransaction(() -> store.findActiveOfMember(member.id())))
                .extracting(RegisteredCharacter::name).containsExactly("Aryn");
    }

    private RegisteredCharacter character(String name, EqClass eqClass, CharacterType type, Long personaOfId) {
        return new RegisteredCharacter(null, member.serverId(), member.id(), name, eqClass,
                eqClass == EqClass.WARRIOR ? EqRace.OGRE : EqRace.HUMAN, type, personaOfId, CharacterState.ACTIVE,
                null);
    }

    private <T> T inTransaction(Supplier<T> work) {
        return transaction.execute(status -> work.get());
    }

    private static long snowflake() {
        return ThreadLocalRandom.current().nextLong(100_000_000_000_000_000L, Long.MAX_VALUE);
    }
}
