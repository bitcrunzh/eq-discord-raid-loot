package eqloot.server.registry;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.ThreadLocalRandom;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;

import eqloot.server.TestcontainersConfiguration;
import eqloot.server.registry.domain.CharacterRegistration;
import eqloot.server.registry.persistence.DiscordServerEntity;
import eqloot.server.registry.persistence.DiscordServerRepository;
import eqloot.server.registry.persistence.EqCharacterRepository;
import eqloot.server.registry.persistence.MemberEntity;
import eqloot.server.registry.persistence.MemberRepository;
import eqloot.shared.EqClass;
import eqloot.shared.EqRace;

/**
 * {@link CharacterRegistry} against the database, beyond the acceptance tests: the writes the
 * rules make reach PostgreSQL in an order its constraints accept. The rules themselves are unit
 * tested in {@code CharacterRegistrationTest}.
 */
@SpringBootTest
@Import({TestcontainersConfiguration.class, CharacterRegistryTest.FixedClock.class})
class CharacterRegistryTest {

    static final Instant NOW = Instant.parse("2026-03-04T05:06:07Z");

    @TestConfiguration(proxyBeanMethods = false)
    static class FixedClock {
        @Bean
        @Primary
        Clock fixedClock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }

    @Autowired
    CharacterRegistry registry;

    @Autowired
    DiscordServerRepository servers;

    @Autowired
    MemberRepository members;

    @Autowired
    EqCharacterRepository characters;

    private long serverId;
    private MemberEntity member;

    @BeforeEach
    void setUp() {
        DiscordServerEntity server = servers.saveAndFlush(new DiscordServerEntity(snowflake(), "Guild", NOW));
        serverId = server.getId();
        member = members.saveAndFlush(new MemberEntity(server, snowflake(), "Member"));
    }

    @Test
    void removingACharacterRemovesItsPersonasAtTheClockTime() {
        CharacterView aryn = added("Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);
        CharacterView persona = added("Aryn", EqClass.WIZARD, EqRace.GNOME, CharacterType.PERSONA);

        success(registry.remove(serverId, member.getDiscordUserId(), aryn.id()));

        assertThat(registry.list(serverId, member.getDiscordUserId())).isEmpty();
        assertThat(characters.findById(aryn.id()).orElseThrow().getRemovedAt()).isEqualTo(NOW);
        assertThat(characters.findById(persona.id()).orElseThrow().getRemovedAt()).isEqualTo(NOW);
    }

    @Test
    void removedNameCanBeRegisteredAgain() {
        CharacterView aryn = added("Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);
        success(registry.remove(serverId, member.getDiscordUserId(), aryn.id()));

        CharacterView again = added("Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);

        assertThat(again.id()).isNotEqualTo(aryn.id());
    }

    @Test
    void removedCharacterCannotBeChangedAgain() {
        CharacterView bolt = added("Bolt", EqClass.WARRIOR, EqRace.OGRE, CharacterType.ALT);
        success(registry.remove(serverId, member.getDiscordUserId(), bolt.id()));

        refused(registry.remove(serverId, member.getDiscordUserId(), bolt.id()));
        refused(registry.makeMain(serverId, member.getDiscordUserId(), bolt.id()));
    }

    @Test
    void renamingACharacterRenamesItsPersonas() {
        CharacterView aryn = added("Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);
        CharacterView persona = added("Aryn", EqClass.WIZARD, EqRace.GNOME, CharacterType.PERSONA);

        success(registry.edit(new EditCharacter(serverId, member.getDiscordUserId(), aryn.id(), "arynn",
                EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN)));

        assertThat(inList(persona.id()).name()).isEqualTo("Arynn");
        assertThat(inList(aryn.id()).name()).isEqualTo("Arynn");
    }

    @Test
    void altCanBecomeAPersonaOfAnotherCharacterAndBack() {
        CharacterView aryn = added("Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);
        CharacterView bolt = added("Bolt", EqClass.WARRIOR, EqRace.OGRE, CharacterType.ALT);

        CharacterView persona = success(registry.edit(new EditCharacter(serverId, member.getDiscordUserId(),
                bolt.id(), "Aryn", EqClass.WARRIOR, EqRace.OGRE, CharacterType.PERSONA)));
        assertThat(persona.type()).isEqualTo(CharacterType.PERSONA);
        assertThat(persona.personaOfId()).isEqualTo(aryn.id());

        CharacterView alt = success(registry.edit(new EditCharacter(serverId, member.getDiscordUserId(),
                bolt.id(), "Bolt", EqClass.WARRIOR, EqRace.OGRE, CharacterType.ALT)));
        assertThat(alt.type()).isEqualTo(CharacterType.ALT);
        assertThat(alt.personaOfId()).isNull();
    }

    @Test
    void editingAnAltIntoMainDemotesTheOldMain() {
        CharacterView aryn = added("Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);
        CharacterView bolt = added("Bolt", EqClass.WARRIOR, EqRace.OGRE, CharacterType.ALT);

        success(registry.edit(new EditCharacter(serverId, member.getDiscordUserId(), bolt.id(), "Bolt",
                EqClass.WARRIOR, EqRace.OGRE, CharacterType.MAIN)));

        assertThat(inList(aryn.id()).type()).isEqualTo(CharacterType.ALT);
        assertThat(inList(bolt.id()).type()).isEqualTo(CharacterType.MAIN);
    }

    @Test
    void nameLongerThanTheDatabaseColumnIsRefusedWithItsOwnReason() {
        String tooLong = "A" + "b".repeat(CharacterRegistration.MAX_NAME_LENGTH);

        assertThat(refused(registry.add(new AddCharacter(serverId, member.getDiscordUserId(), tooLong,
                EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN))))
                .isEqualTo("A character name may be at most 64 letters long.");
        assertThat(registry.list(serverId, member.getDiscordUserId())).isEmpty();

        added("A" + "b".repeat(CharacterRegistration.MAX_NAME_LENGTH - 1), EqClass.CLERIC, EqRace.HUMAN,
                CharacterType.MAIN);
    }

    private CharacterView added(String name, EqClass eqClass, EqRace race, CharacterType type) {
        return success(registry.add(new AddCharacter(serverId, member.getDiscordUserId(), name, eqClass, race, type)));
    }

    private CharacterView inList(long id) {
        return registry.list(serverId, member.getDiscordUserId()).stream()
                .filter(c -> c.id() == id).findFirst().orElseThrow();
    }

    private static <T> T success(RegistryResult<T> result) {
        assertThat(result).isInstanceOf(RegistryResult.Success.class);
        return ((RegistryResult.Success<T>) result).value();
    }

    private static String refused(RegistryResult<?> result) {
        assertThat(result).isInstanceOf(RegistryResult.Refused.class);
        return ((RegistryResult.Refused<?>) result).reason();
    }

    private static long snowflake() {
        return ThreadLocalRandom.current().nextLong(100_000_000_000_000_000L, Long.MAX_VALUE);
    }
}
