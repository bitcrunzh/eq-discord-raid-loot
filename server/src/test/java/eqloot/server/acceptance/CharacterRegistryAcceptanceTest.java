package eqloot.server.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import eqloot.server.TestcontainersConfiguration;
import eqloot.server.registry.AddCharacter;
import eqloot.server.registry.CharacterRegistry;
import eqloot.server.registry.CharacterState;
import eqloot.server.registry.CharacterType;
import eqloot.server.registry.CharacterView;
import eqloot.server.registry.EditCharacter;
import eqloot.server.registry.RegistryResult;
import eqloot.server.registry.persistence.DiscordServerEntity;
import eqloot.server.registry.persistence.DiscordServerRepository;
import eqloot.server.registry.persistence.EqCharacterEntity;
import eqloot.server.registry.persistence.EqCharacterRepository;
import eqloot.server.registry.persistence.MemberEntity;
import eqloot.server.registry.persistence.MemberRepository;
import eqloot.shared.EqClass;
import eqloot.shared.EqRace;

/**
 * Acceptance tests for spec 002 task T3: {@link CharacterRegistry} add, edit, remove,
 * makeMain and list with approval required off (R3 to R7, R16, R17; AC2 to AC8, AC10, AC12).
 *
 * <p>Each test uses a fresh Discord server with a random id, so tests do not see each
 * other's data. The tests are not transactional, so each registry call commits as it would
 * when called from the website or Discord.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class CharacterRegistryAcceptanceTest {

    @Autowired
    CharacterRegistry registry;

    @Autowired
    DiscordServerRepository servers;

    @Autowired
    MemberRepository members;

    @Autowired
    EqCharacterRepository characters;

    private DiscordServerEntity server;
    private MemberEntity member;
    private MemberEntity otherMember;

    @BeforeEach
    void givenAServerWithApprovalOffAndTwoMembers() {
        server = servers.saveAndFlush(new DiscordServerEntity(snowflake(), "Guild A"));
        assertThat(server.isApprovalRequired()).isFalse();
        member = members.saveAndFlush(new MemberEntity(server, snowflake(), "Member One"));
        otherMember = members.saveAndFlush(new MemberEntity(server, snowflake(), "Member Two"));
    }

    // ---------------------------------------------------------------- AC2

    @Test
    @DisplayName("AC2: Given a member adds a Cleric named Aryn as main, then Aryn appears as their main.")
    void ac2_addedMainAppearsAsMain() {
        // When
        RegistryResult<CharacterView> result =
                registry.add(add(member, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN));

        // Then
        CharacterView aryn = success(result);
        assertThat(aryn.name()).isEqualTo("Aryn");
        assertThat(aryn.eqClass()).isEqualTo(EqClass.CLERIC);
        assertThat(aryn.race()).isEqualTo(EqRace.HUMAN);
        assertThat(aryn.type()).isEqualTo(CharacterType.MAIN);

        assertThat(registry.list(server.getId(), member.getDiscordUserId()))
                .singleElement()
                .satisfies(listed -> {
                    assertThat(listed.id()).isEqualTo(aryn.id());
                    assertThat(listed.name()).isEqualTo("Aryn");
                    assertThat(listed.eqClass()).isEqualTo(EqClass.CLERIC);
                    assertThat(listed.type()).isEqualTo(CharacterType.MAIN);
                });
    }

    @Test
    @DisplayName("AC2: a member's list shows only their own characters")
    void ac2_listShowsOnlyTheMembersOwnCharacters() {
        added(member, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);
        added(otherMember, "Bolt", EqClass.WARRIOR, EqRace.OGRE, CharacterType.MAIN);

        assertThat(registry.list(server.getId(), member.getDiscordUserId()))
                .extracting(CharacterView::name).containsExactly("Aryn");
        assertThat(registry.list(server.getId(), otherMember.getDiscordUserId()))
                .extracting(CharacterView::name).containsExactly("Bolt");
    }

    // ---------------------------------------------------------------- AC3 / R4

    @Test
    @DisplayName("AC3: Given a member with main Aryn makes their alt Bolt main, then Bolt is main and Aryn becomes an alt.")
    void ac3_makingAltMainDemotesOldMain() {
        // Given
        CharacterView aryn = added(member, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);
        CharacterView bolt = added(member, "Bolt", EqClass.WARRIOR, EqRace.OGRE, CharacterType.ALT);

        // When
        RegistryResult<CharacterView> result =
                registry.makeMain(server.getId(), member.getDiscordUserId(), bolt.id());

        // Then
        assertThat(success(result).type()).isEqualTo(CharacterType.MAIN);
        assertThat(typeInList(member, aryn.id())).isEqualTo(CharacterType.ALT);
        assertThat(typeInList(member, bolt.id())).isEqualTo(CharacterType.MAIN);
    }

    @Test
    @DisplayName("R4: a member with no main can make an alt their main")
    void r4_memberWithoutMainCanMakeAltMain() {
        CharacterView bolt = added(member, "Bolt", EqClass.WARRIOR, EqRace.OGRE, CharacterType.ALT);

        RegistryResult<CharacterView> result =
                registry.makeMain(server.getId(), member.getDiscordUserId(), bolt.id());

        assertThat(success(result).type()).isEqualTo(CharacterType.MAIN);
        assertThat(typeInList(member, bolt.id())).isEqualTo(CharacterType.MAIN);
    }

    @Test
    @DisplayName("R4: adding a new character as main turns the old main into an alt")
    void r4_addingSecondMainDemotesOldMain() {
        CharacterView aryn = added(member, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);

        CharacterView bolt = added(member, "Bolt", EqClass.WARRIOR, EqRace.OGRE, CharacterType.MAIN);

        assertThat(typeInList(member, bolt.id())).isEqualTo(CharacterType.MAIN);
        assertThat(typeInList(member, aryn.id())).isEqualTo(CharacterType.ALT);
        assertThat(registry.list(server.getId(), member.getDiscordUserId()))
                .filteredOn(c -> c.type() == CharacterType.MAIN).hasSize(1);
    }

    @Test
    @DisplayName("R4: one member making a character main does not change another member's main")
    void r4_makeMainOnlyAffectsTheMembersOwnMain() {
        CharacterView othersMain = added(otherMember, "Cyra", EqClass.WIZARD, EqRace.GNOME, CharacterType.MAIN);
        added(member, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);
        CharacterView bolt = added(member, "Bolt", EqClass.WARRIOR, EqRace.OGRE, CharacterType.ALT);

        success(registry.makeMain(server.getId(), member.getDiscordUserId(), bolt.id()));

        assertThat(typeInList(otherMember, othersMain.id())).isEqualTo(CharacterType.MAIN);
    }

    // ---------------------------------------------------------------- AC4 / R5

    @Test
    @DisplayName("AC4: Given a member owns Aryn (Human Cleric), when they add persona Aryn as a Gnome Wizard, then it is saved as a Gnome Wizard.")
    void ac4_personaWithDifferentClassAndRaceIsSaved() {
        // Given
        CharacterView aryn = added(member, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);

        // When
        RegistryResult<CharacterView> result =
                registry.add(add(member, "Aryn", EqClass.WIZARD, EqRace.GNOME, CharacterType.PERSONA));

        // Then
        CharacterView persona = success(result);
        assertThat(persona.name()).isEqualTo("Aryn");
        assertThat(persona.eqClass()).isEqualTo(EqClass.WIZARD);
        assertThat(persona.race()).isEqualTo(EqRace.GNOME);
        assertThat(persona.type()).isEqualTo(CharacterType.PERSONA);
        assertThat(persona.personaOfId()).isEqualTo(aryn.id());

        assertThat(registry.list(server.getId(), member.getDiscordUserId()))
                .filteredOn(c -> c.id() == persona.id())
                .singleElement()
                .satisfies(listed -> {
                    assertThat(listed.eqClass()).isEqualTo(EqClass.WIZARD);
                    assertThat(listed.race()).isEqualTo(EqRace.GNOME);
                    assertThat(listed.type()).isEqualTo(CharacterType.PERSONA);
                });
        // and the original character is unchanged
        assertThat(registry.list(server.getId(), member.getDiscordUserId()))
                .filteredOn(c -> c.id() == aryn.id())
                .singleElement()
                .satisfies(listed -> {
                    assertThat(listed.eqClass()).isEqualTo(EqClass.CLERIC);
                    assertThat(listed.race()).isEqualTo(EqRace.HUMAN);
                    assertThat(listed.type()).isEqualTo(CharacterType.MAIN);
                });
    }

    @Test
    @DisplayName("R5: a persona can be added for one of the member's alts")
    void r5_personaOfAnAltIsAllowed() {
        CharacterView bolt = added(member, "Bolt", EqClass.WARRIOR, EqRace.OGRE, CharacterType.ALT);

        CharacterView persona = added(member, "Bolt", EqClass.SHAMAN, EqRace.TROLL, CharacterType.PERSONA);

        assertThat(persona.personaOfId()).isEqualTo(bolt.id());
        assertThat(persona.race()).isEqualTo(EqRace.TROLL);
    }

    // ---------------------------------------------------------------- AC5 / R5

    @Test
    @DisplayName("AC5: Given a member owns Aryn (Cleric), when they add persona Aryn as a Cleric, then it is refused because a persona needs a different class.")
    void ac5_personaWithSameClassIsRefused() {
        // Given
        added(member, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);

        // When
        RegistryResult<CharacterView> result =
                registry.add(add(member, "Aryn", EqClass.CLERIC, EqRace.DWARF, CharacterType.PERSONA));

        // Then
        assertRefused(result);
        assertThat(registry.list(server.getId(), member.getDiscordUserId())).hasSize(1);
    }

    @Test
    @DisplayName("R5: a second persona of the same name cannot repeat a persona's class")
    void r5_secondPersonaWithSameClassIsRefused() {
        added(member, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);
        added(member, "Aryn", EqClass.WIZARD, EqRace.GNOME, CharacterType.PERSONA);

        RegistryResult<CharacterView> result =
                registry.add(add(member, "Aryn", EqClass.WIZARD, EqRace.HIGH_ELF, CharacterType.PERSONA));

        assertRefused(result);
        assertThat(registry.list(server.getId(), member.getDiscordUserId())).hasSize(2);
    }

    // ---------------------------------------------------------------- AC6 / R5

    @Test
    @DisplayName("AC6: Given a persona with a name the member doesn't own, then it is refused.")
    void ac6_personaOfUnownedNameIsRefused() {
        added(member, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);

        RegistryResult<CharacterView> result =
                registry.add(add(member, "Zeph", EqClass.WIZARD, EqRace.GNOME, CharacterType.PERSONA));

        assertRefused(result);
        assertThat(registry.list(server.getId(), member.getDiscordUserId()))
                .extracting(CharacterView::name).containsExactly("Aryn");
    }

    @Test
    @DisplayName("AC6: a persona of a name owned by another member is refused")
    void ac6_personaOfAnotherMembersNameIsRefused() {
        added(otherMember, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);

        RegistryResult<CharacterView> result =
                registry.add(add(member, "Aryn", EqClass.WIZARD, EqRace.GNOME, CharacterType.PERSONA));

        assertRefused(result);
        assertThat(registry.list(server.getId(), member.getDiscordUserId())).isEmpty();
    }

    // ---------------------------------------------------------------- AC7 / R6

    @Test
    @DisplayName("AC7: Given an invalid race and class (for example an Ogre Wizard), then it is refused.")
    void ac7_invalidRaceAndClassIsRefusedOnAdd() {
        RegistryResult<CharacterView> result =
                registry.add(add(member, "Aryn", EqClass.WIZARD, EqRace.OGRE, CharacterType.MAIN));

        assertRefused(result);
        assertThat(registry.list(server.getId(), member.getDiscordUserId())).isEmpty();
    }

    @Test
    @DisplayName("AC7: an invalid race and class is refused for a persona too")
    void ac7_invalidRaceAndClassIsRefusedForPersona() {
        added(member, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);

        RegistryResult<CharacterView> result =
                registry.add(add(member, "Aryn", EqClass.WIZARD, EqRace.OGRE, CharacterType.PERSONA));

        assertRefused(result);
        assertThat(registry.list(server.getId(), member.getDiscordUserId())).hasSize(1);
    }

    @Test
    @DisplayName("AC7: editing a character into an invalid race and class is refused and nothing changes")
    void ac7_invalidRaceAndClassIsRefusedOnEdit() {
        CharacterView bolt = added(member, "Bolt", EqClass.WARRIOR, EqRace.OGRE, CharacterType.MAIN);

        RegistryResult<CharacterView> result = registry.edit(new EditCharacter(server.getId(),
                member.getDiscordUserId(), bolt.id(), "Bolt", EqClass.WIZARD, EqRace.OGRE, CharacterType.MAIN));

        assertRefused(result);
        CharacterView listed = inList(member, bolt.id());
        assertThat(listed.eqClass()).isEqualTo(EqClass.WARRIOR);
        assertThat(listed.race()).isEqualTo(EqRace.OGRE);
    }

    // ---------------------------------------------------------------- AC8 / R7, R17

    @Test
    @DisplayName("AC8: Given Aryn belongs to another member, when someone else adds Aryn, then it is refused with a message to contact an officer.")
    void ac8_nameOwnedByAnotherMemberIsRefusedWithOfficerMessage() {
        // Given
        added(otherMember, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);

        // When
        RegistryResult<CharacterView> result =
                registry.add(add(member, "Aryn", EqClass.WARRIOR, EqRace.BARBARIAN, CharacterType.MAIN));

        // Then
        String reason = assertRefused(result);
        assertThat(reason).containsIgnoringCase("officer");
        assertThat(registry.list(server.getId(), member.getDiscordUserId())).isEmpty();
        assertThat(registry.list(server.getId(), otherMember.getDiscordUserId()))
                .extracting(CharacterView::name).containsExactly("Aryn");
    }

    @Test
    @DisplayName("AC8 / R17: a name owned by another member is refused whatever its capitalisation")
    void ac8_nameOwnedByAnotherMemberIsRefusedCaseInsensitively() {
        added(otherMember, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);

        RegistryResult<CharacterView> result =
                registry.add(add(member, "aRYN", EqClass.WARRIOR, EqRace.BARBARIAN, CharacterType.ALT));

        assertThat(assertRefused(result)).containsIgnoringCase("officer");
    }

    @Test
    @DisplayName("AC8: renaming a character to a name another member owns is refused with a message to contact an officer")
    void ac8_renameToNameOwnedByAnotherMemberIsRefused() {
        added(otherMember, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);
        CharacterView bolt = added(member, "Bolt", EqClass.WARRIOR, EqRace.OGRE, CharacterType.MAIN);

        RegistryResult<CharacterView> result = registry.edit(new EditCharacter(server.getId(),
                member.getDiscordUserId(), bolt.id(), "Aryn", EqClass.WARRIOR, EqRace.OGRE, CharacterType.MAIN));

        assertThat(assertRefused(result)).containsIgnoringCase("officer");
        assertThat(inList(member, bolt.id()).name()).isEqualTo("Bolt");
    }

    @Test
    @DisplayName("R7: a member cannot add the same name twice as main or alt")
    void r7_sameMemberCannotAddSameNameTwice() {
        added(member, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);

        RegistryResult<CharacterView> result =
                registry.add(add(member, "Aryn", EqClass.WIZARD, EqRace.GNOME, CharacterType.ALT));

        assertRefused(result);
        assertThat(registry.list(server.getId(), member.getDiscordUserId())).hasSize(1);
    }

    @Test
    @DisplayName("R7: a member cannot edit or remove another member's character")
    void r7_memberCannotChangeAnotherMembersCharacter() {
        CharacterView aryn = added(otherMember, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);

        assertRefused(registry.edit(new EditCharacter(server.getId(), member.getDiscordUserId(), aryn.id(),
                "Aryn", EqClass.WIZARD, EqRace.HUMAN, CharacterType.MAIN)));
        assertRefused(registry.remove(server.getId(), member.getDiscordUserId(), aryn.id()));
        assertRefused(registry.makeMain(server.getId(), member.getDiscordUserId(), aryn.id()));

        CharacterView listed = inList(otherMember, aryn.id());
        assertThat(listed.eqClass()).isEqualTo(EqClass.CLERIC);
        assertThat(listed.type()).isEqualTo(CharacterType.MAIN);
    }

    @Test
    @DisplayName("R17: names are stored with EQ capitalisation")
    void r17_nameIsStoredWithEqCapitalisation() {
        CharacterView aryn = added(member, "aRYN", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);

        assertThat(aryn.name()).isEqualTo("Aryn");
        assertThat(inList(member, aryn.id()).name()).isEqualTo("Aryn");
    }

    @Test
    @DisplayName("R17: a persona name matches the member's character case-insensitively")
    void r17_personaNameMatchesCaseInsensitively() {
        CharacterView aryn = added(member, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);

        CharacterView persona = added(member, "ARYN", EqClass.WIZARD, EqRace.GNOME, CharacterType.PERSONA);

        assertThat(persona.name()).isEqualTo("Aryn");
        assertThat(persona.personaOfId()).isEqualTo(aryn.id());
    }

    // ---------------------------------------------------------------- edit (R3, approval off)

    @Test
    @DisplayName("R3 / R9: with approval off, editing race and class takes effect at once")
    void r3_editWithApprovalOffAppliesAtOnce() {
        CharacterView aryn = added(member, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);

        RegistryResult<CharacterView> result = registry.edit(new EditCharacter(server.getId(),
                member.getDiscordUserId(), aryn.id(), "Aryn", EqClass.WARRIOR, EqRace.DWARF, CharacterType.MAIN));

        CharacterView edited = success(result);
        assertThat(edited.eqClass()).isEqualTo(EqClass.WARRIOR);
        assertThat(edited.race()).isEqualTo(EqRace.DWARF);
        CharacterView listed = inList(member, aryn.id());
        assertThat(listed.eqClass()).isEqualTo(EqClass.WARRIOR);
        assertThat(listed.race()).isEqualTo(EqRace.DWARF);
        assertThat(listed.state()).isEqualTo(CharacterState.ACTIVE);
    }

    @Test
    @DisplayName("R5: editing a persona to the class of its character is refused")
    void r5_editPersonaToSameClassIsRefused() {
        added(member, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);
        CharacterView persona = added(member, "Aryn", EqClass.WIZARD, EqRace.GNOME, CharacterType.PERSONA);

        RegistryResult<CharacterView> result = registry.edit(new EditCharacter(server.getId(),
                member.getDiscordUserId(), persona.id(), "Aryn", EqClass.CLERIC, EqRace.GNOME,
                CharacterType.PERSONA));

        assertRefused(result);
        assertThat(inList(member, persona.id()).eqClass()).isEqualTo(EqClass.WIZARD);
    }

    // ---------------------------------------------------------------- AC10 / R16

    @Test
    @DisplayName("AC10: Given a member removes a character with past awards, then history still shows the awards.")
    void ac10_removedCharacterIsKeptForHistory() {
        // Given
        CharacterView bolt = added(member, "Bolt", EqClass.WARRIOR, EqRace.OGRE, CharacterType.ALT);

        // When
        RegistryResult<CharacterView> result =
                registry.remove(server.getId(), member.getDiscordUserId(), bolt.id());

        // Then the character no longer shows as one of the member's characters
        success(result);
        assertThat(registry.list(server.getId(), member.getDiscordUserId()))
                .extracting(CharacterView::id).doesNotContain(bolt.id());

        // and it is kept, marked removed, with its name and class, so awards that point at
        // its id are still shown in history as a removed character
        EqCharacterEntity stored = characters.findById(bolt.id()).orElseThrow();
        assertThat(stored.isRemoved()).isTrue();
        assertThat(stored.getName()).isEqualTo("Bolt");
        assertThat(stored.getEqClass()).isEqualTo(EqClass.WARRIOR);
    }

    // ---------------------------------------------------------------- AC12

    @Test
    @DisplayName("AC12: Given approval required is off, when a member adds a character, then it can be used to roll at once.")
    void ac12_addedCharacterIsActiveAtOnceWhenApprovalIsOff() {
        // Given approval required is off (checked in setUp)

        // When
        CharacterView aryn = added(member, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);
        CharacterView bolt = added(member, "Bolt", EqClass.WARRIOR, EqRace.OGRE, CharacterType.ALT);
        CharacterView persona = added(member, "Aryn", EqClass.WIZARD, EqRace.GNOME, CharacterType.PERSONA);

        // Then
        assertThat(List.of(aryn, bolt, persona))
                .extracting(CharacterView::state).containsOnly(CharacterState.ACTIVE);
        assertThat(registry.list(server.getId(), member.getDiscordUserId()))
                .extracting(CharacterView::state).containsOnly(CharacterState.ACTIVE);
        assertThat(characters.findById(aryn.id()).orElseThrow().getState()).isEqualTo(CharacterState.ACTIVE);
    }

    // ---------------------------------------------------------------- helpers

    private AddCharacter add(MemberEntity who, String name, EqClass eqClass, EqRace race, CharacterType type) {
        return new AddCharacter(server.getId(), who.getDiscordUserId(), name, eqClass, race, type);
    }

    private CharacterView added(MemberEntity who, String name, EqClass eqClass, EqRace race, CharacterType type) {
        return success(registry.add(add(who, name, eqClass, race, type)));
    }

    private CharacterView inList(MemberEntity who, long characterId) {
        return registry.list(server.getId(), who.getDiscordUserId()).stream()
                .filter(c -> c.id() == characterId)
                .findFirst()
                .orElseThrow(() -> new AssertionError("character " + characterId + " not in list"));
    }

    private CharacterType typeInList(MemberEntity who, long characterId) {
        return inList(who, characterId).type();
    }

    private static <T> T success(RegistryResult<T> result) {
        assertThat(result).isInstanceOf(RegistryResult.Success.class);
        return ((RegistryResult.Success<T>) result).value();
    }

    /** Asserts the result is a refusal with a reason to show the member, and returns the reason. */
    private static String assertRefused(RegistryResult<?> result) {
        assertThat(result).isInstanceOf(RegistryResult.Refused.class);
        String reason = ((RegistryResult.Refused<?>) result).reason();
        assertThat(reason).isNotBlank();
        return reason;
    }

    private static long snowflake() {
        return ThreadLocalRandom.current().nextLong(100_000_000_000_000_000L, Long.MAX_VALUE);
    }
}
