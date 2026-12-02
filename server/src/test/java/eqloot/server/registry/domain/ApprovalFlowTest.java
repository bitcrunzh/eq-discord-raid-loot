package eqloot.server.registry.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import eqloot.server.registry.AddCharacter;
import eqloot.server.registry.ChangeKind;
import eqloot.server.registry.ChangeStatus;
import eqloot.server.registry.CharacterState;
import eqloot.server.registry.CharacterType;
import eqloot.server.registry.EditCharacter;
import eqloot.server.registry.RegistryResult;
import eqloot.shared.EqClass;
import eqloot.shared.EqRace;

/** The approval flow rules (spec 002, R9, R10, R11), without Spring or a database. */
class ApprovalFlowTest {

    static final Instant NOW = Instant.parse("2026-03-04T05:06:07Z");
    static final long SERVER = 10;
    static final long OTHER_SERVER = 11;
    static final long USER = 20;
    static final long OFFICER = 30;
    static final long OUTSIDER = 40;

    private InMemoryCharacterStore store;
    private CharacterRegistration registration;
    private Member member;
    private Member officer;

    @BeforeEach
    void setUp() {
        store = new InMemoryCharacterStore();
        member = store.addMember(SERVER, USER);
        officer = store.addMember(SERVER, OFFICER);
        store.addMember(OTHER_SERVER, OUTSIDER);
        registration = new CharacterRegistration(store, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    // ---------------------------------------------------------------- adding

    @Test
    void addedCharacterIsPendingWithAnAddChange() {
        approval(true);

        RegisteredCharacter aryn = added("Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);

        assertThat(aryn.state()).isEqualTo(CharacterState.PENDING);
        CharacterChange change = onlyPending();
        assertThat(change.characterId()).isEqualTo(aryn.id());
        assertThat(change.kind()).isEqualTo(ChangeKind.ADD);
        assertThat(change.proposedType()).isEqualTo(CharacterType.MAIN);
        assertThat(change.proposedClass()).isEqualTo(EqClass.CLERIC);
        assertThat(change.requestedBy()).isEqualTo(member.id());
        assertThat(change.requestedAt()).isEqualTo(NOW);
        assertThat(registration.pending(SERVER)).singleElement().satisfies(details -> {
            assertThat(details.characterName()).isEqualTo("Aryn");
            assertThat(details.requestedByDiscordUserId()).isEqualTo(USER);
        });
    }

    @Test
    void approvingAPendingMainDemotesTheMainTheMemberHasByThen() {
        approval(true);
        RegisteredCharacter bolt = added("Bolt", EqClass.WARRIOR, EqRace.OGRE, CharacterType.MAIN);
        long boltChange = onlyPending().id();
        // Meanwhile approval is turned off and the member adds another main.
        approval(false);
        RegisteredCharacter aryn = added("Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);
        assertThat(aryn.state()).isEqualTo(CharacterState.ACTIVE);

        RegistryResult<ChangeDetails> result = registration.approve(SERVER, OFFICER, boltChange);

        assertThat(success(result).change().status()).isEqualTo(ChangeStatus.APPROVED);
        assertThat(success(result).change().decidedBy()).isEqualTo(officer.id());
        assertThat(success(result).change().decidedAt()).isEqualTo(NOW);
        assertThat(store.get(bolt.id()).type()).isEqualTo(CharacterType.MAIN);
        assertThat(store.get(bolt.id()).state()).isEqualTo(CharacterState.ACTIVE);
        assertThat(store.get(aryn.id()).type()).isEqualTo(CharacterType.ALT);
    }

    @Test
    void approvingOnePendingMainLeavesAnotherPendingMainAlone() {
        approval(true);
        RegisteredCharacter aryn = added("Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);
        RegisteredCharacter bolt = added("Bolt", EqClass.WARRIOR, EqRace.OGRE, CharacterType.MAIN);

        success(registration.approve(SERVER, OFFICER, changeOf(aryn).id()));

        assertThat(store.get(bolt.id()).type()).isEqualTo(CharacterType.MAIN);
        assertThat(store.get(bolt.id()).state()).isEqualTo(CharacterState.PENDING);

        success(registration.approve(SERVER, OFFICER, changeOf(bolt).id()));

        assertThat(store.get(bolt.id()).type()).isEqualTo(CharacterType.MAIN);
        assertThat(store.get(aryn.id()).type()).isEqualTo(CharacterType.ALT);
    }

    @Test
    void personaOfAPendingCharacterWaitsAndIsApprovedAfterIt() {
        approval(true);
        RegisteredCharacter aryn = added("Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);
        RegisteredCharacter persona = added("Aryn", EqClass.WIZARD, EqRace.GNOME, CharacterType.PERSONA);

        assertThat(persona.state()).isEqualTo(CharacterState.PENDING);
        assertThat(refused(registration.approve(SERVER, OFFICER, changeOf(persona).id())))
                .isEqualTo("Approve Aryn itself before its persona.");
        assertThat(store.get(persona.id()).state()).isEqualTo(CharacterState.PENDING);

        success(registration.approve(SERVER, OFFICER, changeOf(aryn).id()));
        success(registration.approve(SERVER, OFFICER, changeOf(persona).id()));

        assertThat(store.get(persona.id()).state()).isEqualTo(CharacterState.ACTIVE);
    }

    @Test
    void withApprovalOffAPersonaOfAPendingCharacterIsRefused() {
        approval(true);
        added("Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);
        approval(false);
        int saves = store.saves();

        assertThat(refused(registration.add(new AddCharacter(SERVER, USER, "Aryn", EqClass.WIZARD, EqRace.GNOME,
                CharacterType.PERSONA)))).isEqualTo("Aryn is waiting for an officer's approval. You can add a "
                        + "persona to it once an officer has decided.");
        assertThat(store.saves()).isEqualTo(saves);
        assertThat(registration.pending(SERVER)).hasSize(1);
    }

    @Test
    void rejectingANewCharacterRemovesItWithItsPersonasAndClosesTheirChanges() {
        approval(true);
        RegisteredCharacter aryn = added("Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);
        RegisteredCharacter persona = added("Aryn", EqClass.WIZARD, EqRace.GNOME, CharacterType.PERSONA);

        ChangeDetails rejected = success(registration.reject(SERVER, OFFICER, changeOf(aryn).id(), "  Who? "));

        assertThat(rejected.change().status()).isEqualTo(ChangeStatus.REJECTED);
        assertThat(rejected.change().reason()).isEqualTo("Who?");
        assertThat(store.get(aryn.id()).removedAt()).isEqualTo(NOW);
        assertThat(store.get(persona.id()).removedAt()).isEqualTo(NOW);
        assertThat(changeOf(persona).status()).isEqualTo(ChangeStatus.WITHDRAWN);
        assertThat(changeOf(persona).decidedBy()).isEqualTo(officer.id());
        assertThat(changeOf(persona).reason()).isNull();
        assertThat(registration.pending(SERVER)).isEmpty();
        assertThat(refused(registration.approve(SERVER, OFFICER, changeOf(aryn).id())))
                .isEqualTo("This change has already been rejected.");
    }

    @Test
    void pendingCharacterKeepsItsClassAndTypeButCanBeRenamed() {
        approval(true);
        RegisteredCharacter bolt = added("Bolt", EqClass.WARRIOR, EqRace.OGRE, CharacterType.ALT);
        String waiting = "Bolt is waiting for an officer's approval. You can change its class, or whether it is "
                + "a main, an alt or a persona, once an officer has decided.";

        assertThat(refused(registration.edit(edit(bolt, "Bolt", EqClass.SHAMAN, EqRace.OGRE, CharacterType.ALT))))
                .isEqualTo(waiting);
        assertThat(refused(registration.makeMain(SERVER, USER, bolt.id()))).isEqualTo(waiting);
        approval(false);
        assertThat(refused(registration.edit(edit(bolt, "Bolt", EqClass.WARRIOR, EqRace.OGRE, CharacterType.MAIN))))
                .isEqualTo(waiting);

        RegisteredCharacter renamed =
                success(registration.edit(edit(bolt, "Bolto", EqClass.WARRIOR, EqRace.TROLL, CharacterType.ALT)));

        assertThat(renamed.name()).isEqualTo("Bolto");
        assertThat(renamed.race()).isEqualTo(EqRace.TROLL);
        assertThat(renamed.state()).isEqualTo(CharacterState.PENDING);
        assertThat(registration.pending(SERVER)).extracting(ChangeDetails::characterName).containsExactly("Bolto");
    }

    // ---------------------------------------------------------------- class and type changes

    @Test
    void classChangeOfAPersonaNeedsApproval() {
        added("Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);
        RegisteredCharacter persona = added("Aryn", EqClass.WIZARD, EqRace.GNOME, CharacterType.PERSONA);
        approval(true);

        success(registration.edit(edit(persona, "Aryn", EqClass.ENCHANTER, EqRace.GNOME, CharacterType.PERSONA)));

        assertThat(store.get(persona.id()).eqClass()).isEqualTo(EqClass.WIZARD);
        CharacterChange change = onlyPending();
        assertThat(change.kind()).isEqualTo(ChangeKind.CHANGE_CLASS);
        assertThat(change.proposedClass()).isEqualTo(EqClass.ENCHANTER);

        success(registration.approve(SERVER, OFFICER, change.id()));

        assertThat(store.get(persona.id()).eqClass()).isEqualTo(EqClass.ENCHANTER);
    }

    @Test
    void classAndTypeChangeInOneEditAreTwoPendingChanges() {
        added("Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);
        RegisteredCharacter bolt = added("Bolt", EqClass.WARRIOR, EqRace.OGRE, CharacterType.ALT);
        approval(true);

        RegisteredCharacter kept =
                success(registration.edit(edit(bolt, "Bolt", EqClass.SHAMAN, EqRace.OGRE, CharacterType.MAIN)));

        assertThat(kept.eqClass()).isEqualTo(EqClass.WARRIOR);
        assertThat(kept.type()).isEqualTo(CharacterType.ALT);
        assertThat(store.findPendingChangesOf(bolt.id()))
                .extracting(CharacterChange::kind, CharacterChange::proposedType, CharacterChange::proposedClass)
                .containsExactly(
                        tuple(ChangeKind.CHANGE_CLASS, null, EqClass.SHAMAN),
                        tuple(ChangeKind.CHANGE_TYPE, CharacterType.MAIN, null));
    }

    @Test
    void secondRequestOfTheSameKindIsRefusedUntilTheFirstIsDecided() {
        RegisteredCharacter aryn = added("Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);
        RegisteredCharacter bolt = added("Bolt", EqClass.WARRIOR, EqRace.OGRE, CharacterType.ALT);
        approval(true);
        success(registration.edit(edit(aryn, "Aryn", EqClass.WARRIOR, EqRace.HUMAN, CharacterType.MAIN)));
        success(registration.edit(edit(aryn, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.ALT)));

        assertThat(refused(registration.edit(edit(aryn, "Aryn", EqClass.PALADIN, EqRace.HUMAN,
                CharacterType.MAIN)))).isEqualTo("Aryn already has a change to Warrior waiting for an officer's "
                        + "approval. Ask for another change once an officer has decided.");
        // Asking again for what is already pending, or editing other values, changes nothing.
        int saves = store.saves();
        success(registration.edit(edit(aryn, "Aryn", EqClass.WARRIOR, EqRace.HUMAN, CharacterType.ALT)));
        assertThat(store.changes()).hasSize(2);
        assertThat(store.saves()).isEqualTo(saves + 1);

        success(registration.makeMain(SERVER, USER, bolt.id()));
        success(registration.makeMain(SERVER, USER, bolt.id()));
        assertThat(store.findPendingChangesOf(bolt.id())).hasSize(1);
    }

    @Test
    void raceMustFitTheClassThatStaysInUseUntilApproval() {
        RegisteredCharacter aryn = added("Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);
        approval(true);

        // An Ogre Warrior is valid, but Aryn stays a Cleric until approved, and an Ogre cannot be one.
        assertThat(refused(registration.edit(edit(aryn, "Aryn", EqClass.WARRIOR, EqRace.OGRE, CharacterType.MAIN))))
                .isEqualTo("Aryn stays a Cleric until an officer approves the class change, and an Ogre cannot "
                        + "be a Cleric in EverQuest. Change the class first and the race once it is approved.");
        assertThat(store.changes()).isEmpty();
    }

    @Test
    void approvalChecksTheRulesAgain() {
        RegisteredCharacter aryn = added("Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.ALT);
        approval(true);
        success(registration.edit(edit(aryn, "Aryn", EqClass.WIZARD, EqRace.HUMAN, CharacterType.ALT)));
        long classChange = onlyPending().id();
        // Meanwhile a Wizard persona is added and approved.
        added("Aryn", EqClass.WIZARD, EqRace.GNOME, CharacterType.PERSONA);
        success(registration.approve(SERVER, OFFICER, pendingOfKind(ChangeKind.ADD).id()));

        assertThat(refused(registration.approve(SERVER, OFFICER, classChange)))
                .isEqualTo("Aryn has a Wizard persona now. A persona needs a different class from its character. "
                        + "Reject the change instead.");
        assertThat(store.get(aryn.id()).eqClass()).isEqualTo(EqClass.CLERIC);
        assertThat(store.change(classChange).isPending()).isTrue();
    }

    @Test
    void approvalWithAnInvalidRaceByNowIsRefused() {
        RegisteredCharacter aryn = added("Aryn", EqClass.WARRIOR, EqRace.HUMAN, CharacterType.MAIN);
        approval(true);
        success(registration.edit(edit(aryn, "Aryn", EqClass.WIZARD, EqRace.HUMAN, CharacterType.MAIN)));
        long classChange = onlyPending().id();
        // The race changes at once, to one that fits the class still in use.
        success(registration.edit(edit(aryn, "Aryn", EqClass.WARRIOR, EqRace.OGRE, CharacterType.MAIN)));

        assertThat(refused(registration.approve(SERVER, OFFICER, classChange)))
                .isEqualTo("An Ogre cannot be a Wizard in EverQuest, and Aryn is an Ogre now. "
                        + "Reject the change instead.");
    }

    @Test
    void mainAndPersonaChangesGoThroughAlt() {
        RegisteredCharacter aryn = added("Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);
        RegisteredCharacter bolt = added("Bolt", EqClass.WARRIOR, EqRace.OGRE, CharacterType.MAIN);
        RegisteredCharacter cael = added("Cael", EqClass.ROGUE, EqRace.HUMAN, CharacterType.ALT);
        approval(true);

        assertThat(refused(registration.edit(edit(bolt, "Aryn", EqClass.WARRIOR, EqRace.OGRE,
                CharacterType.PERSONA)))).startsWith("Bolt is your main. To make it a persona, make it an alt first.");
        assertThat(refused(registration.edit(edit(cael, "Aryn", EqClass.WIZARD, EqRace.HUMAN,
                CharacterType.PERSONA)))).startsWith("With approval required, a class change waits for an officer, "
                        + "so Cael cannot become a persona and change class at once.");

        // Without a class change, an alt becomes a persona at once.
        RegisteredCharacter persona = success(registration.edit(edit(cael, "Aryn", EqClass.ROGUE, EqRace.HUMAN,
                CharacterType.PERSONA)));
        assertThat(persona.type()).isEqualTo(CharacterType.PERSONA);
        assertThat(persona.personaOfId()).isEqualTo(aryn.id());
        assertThat(refused(registration.edit(edit(persona, "Cael", EqClass.ROGUE, EqRace.HUMAN,
                CharacterType.MAIN)))).startsWith("A persona cannot become your main in one step.");
        assertThat(store.changes()).isEmpty();
    }

    @Test
    void typeChangeOfACharacterThatBecameAPersonaCannotBeApproved() {
        added("Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);
        RegisteredCharacter cael = added("Cael", EqClass.ROGUE, EqRace.HUMAN, CharacterType.ALT);
        approval(true);
        success(registration.makeMain(SERVER, USER, cael.id()));
        long typeChange = onlyPending().id();
        success(registration.edit(edit(cael, "Aryn", EqClass.ROGUE, EqRace.HUMAN, CharacterType.PERSONA)));

        assertThat(refused(registration.approve(SERVER, OFFICER, typeChange)))
                .isEqualTo("Aryn is a persona now, so it cannot become a main. Reject the change instead.");
    }

    // ---------------------------------------------------------------- removing and deciding

    @Test
    void removingACharacterWithdrawsItsPendingChanges() {
        RegisteredCharacter aryn = added("Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);
        approval(true);
        success(registration.edit(edit(aryn, "Aryn", EqClass.WARRIOR, EqRace.HUMAN, CharacterType.MAIN)));

        success(registration.remove(SERVER, USER, aryn.id()));

        assertThat(registration.pending(SERVER)).isEmpty();
        assertThat(registration.changes(SERVER, USER)).singleElement().satisfies(details -> {
            assertThat(details.change().status()).isEqualTo(ChangeStatus.WITHDRAWN);
            assertThat(details.change().decidedBy()).isEqualTo(member.id());
            assertThat(details.change().decidedAt()).isEqualTo(NOW);
            assertThat(details.change().reason()).isNull();
        });
    }

    @Test
    void removingACharacterWithdrawsThePendingChangesOfItsPersonas() {
        RegisteredCharacter aryn = added("Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);
        approval(true);
        RegisteredCharacter persona = added("Aryn", EqClass.WIZARD, EqRace.GNOME, CharacterType.PERSONA);
        success(registration.edit(edit(aryn, "Aryn", EqClass.WARRIOR, EqRace.HUMAN, CharacterType.MAIN)));

        success(registration.remove(SERVER, USER, aryn.id()));

        assertThat(registration.pending(SERVER)).isEmpty();
        assertThat(changeOf(aryn).status()).isEqualTo(ChangeStatus.WITHDRAWN);
        assertThat(changeOf(persona).status()).isEqualTo(ChangeStatus.WITHDRAWN);
        assertThat(changeOf(persona).decidedBy()).isEqualTo(member.id());
        assertThat(store.get(persona.id()).removedAt()).isEqualTo(NOW);
    }

    @Test
    void aWithdrawnChangeCannotBeDecided() {
        RegisteredCharacter aryn = added("Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);
        approval(true);
        success(registration.edit(edit(aryn, "Aryn", EqClass.WARRIOR, EqRace.HUMAN, CharacterType.MAIN)));
        long change = onlyPending().id();
        success(registration.remove(SERVER, USER, aryn.id()));
        int saves = store.saves();

        assertThat(refused(registration.approve(SERVER, OFFICER, change)))
                .isEqualTo("This change has already been withdrawn.");
        assertThat(refused(registration.reject(SERVER, OFFICER, change, "No")))
                .isEqualTo("This change has already been withdrawn.");
        assertThat(store.saves()).isEqualTo(saves);
        assertThat(store.change(change).status()).isEqualTo(ChangeStatus.WITHDRAWN);
    }

    @Test
    void decisionsAreRefusedOutsideTheChangesServer() {
        approval(true);
        added("Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);
        long change = onlyPending().id();
        int saves = store.saves();

        assertThat(refused(registration.approve(SERVER, OUTSIDER, change)))
                .isEqualTo("You are not a member of this Discord server's guild.");
        assertThat(refused(registration.approve(OTHER_SERVER, OUTSIDER, change)))
                .isEqualTo("There is no such change in this Discord server.");
        assertThat(refused(registration.reject(SERVER, OFFICER, 999, null)))
                .isEqualTo("There is no such change in this Discord server.");
        assertThat(store.saves()).isEqualTo(saves);
    }

    @Test
    void rejectionReasonIsOptionalAndLimited() {
        RegisteredCharacter aryn = added("Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);
        approval(true);
        success(registration.edit(edit(aryn, "Aryn", EqClass.WARRIOR, EqRace.HUMAN, CharacterType.MAIN)));
        long change = onlyPending().id();

        assertThat(refused(registration.reject(SERVER, OFFICER, change,
                "x".repeat(CharacterRegistration.MAX_REASON_LENGTH + 1))))
                .isEqualTo("A reason may be at most 500 characters long.");
        ChangeDetails rejected = success(registration.reject(SERVER, OFFICER, change, "   "));

        assertThat(rejected.change().reason()).isNull();
        assertThat(store.get(aryn.id()).eqClass()).isEqualTo(EqClass.CLERIC);
        assertThat(store.get(aryn.id()).isRemoved()).isFalse();
    }

    @Test
    void withApprovalOffNothingIsRecorded() {
        RegisteredCharacter aryn = added("Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);
        RegisteredCharacter bolt = added("Bolt", EqClass.WARRIOR, EqRace.OGRE, CharacterType.ALT);
        success(registration.edit(edit(aryn, "Aryn", EqClass.WARRIOR, EqRace.HUMAN, CharacterType.MAIN)));
        success(registration.makeMain(SERVER, USER, bolt.id()));

        assertThat(store.changes()).isEmpty();
        assertThat(store.get(aryn.id()).eqClass()).isEqualTo(EqClass.WARRIOR);
        assertThat(store.get(bolt.id()).type()).isEqualTo(CharacterType.MAIN);
        assertThat(registration.changes(SERVER, USER)).isEmpty();
    }

    @Test
    void withApprovalOffAClassChangeStillPendingIsDecidedFirst() {
        RegisteredCharacter aryn = added("Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);
        approval(true);
        success(registration.edit(edit(aryn, "Aryn", EqClass.WIZARD, EqRace.HUMAN, CharacterType.MAIN)));
        long classChange = onlyPending().id();
        approval(false);

        assertThat(refused(registration.edit(edit(aryn, "Aryn", EqClass.WARRIOR, EqRace.HUMAN,
                CharacterType.MAIN)))).isEqualTo("Aryn already has a change to Wizard waiting for an officer's "
                        + "approval. Ask for another change once an officer has decided.");
        assertThat(store.get(aryn.id()).eqClass()).isEqualTo(EqClass.CLERIC);
        // Asking again for the pending class leaves it pending; other values apply at once.
        RegisteredCharacter renamed =
                success(registration.edit(edit(aryn, "Arynn", EqClass.WIZARD, EqRace.HUMAN, CharacterType.MAIN)));
        assertThat(renamed.name()).isEqualTo("Arynn");
        assertThat(renamed.eqClass()).isEqualTo(EqClass.CLERIC);
        assertThat(store.changes()).hasSize(1);

        success(registration.approve(SERVER, OFFICER, classChange));

        assertThat(store.get(aryn.id()).eqClass()).isEqualTo(EqClass.WIZARD);
        RegisteredCharacter warrior =
                success(registration.edit(edit(aryn, "Arynn", EqClass.WARRIOR, EqRace.HUMAN, CharacterType.MAIN)));
        assertThat(warrior.eqClass()).isEqualTo(EqClass.WARRIOR);
    }

    @Test
    void withApprovalOffAMainAltChangeStillPendingIsDecidedFirst() {
        RegisteredCharacter aryn = added("Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);
        RegisteredCharacter bolt = added("Bolt", EqClass.WARRIOR, EqRace.OGRE, CharacterType.ALT);
        RegisteredCharacter cael = added("Cael", EqClass.ROGUE, EqRace.HUMAN, CharacterType.ALT);
        approval(true);
        success(registration.edit(edit(aryn, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.ALT)));
        success(registration.makeMain(SERVER, USER, cael.id()));
        approval(false);

        // Asking again for the pending change to main leaves it pending.
        success(registration.makeMain(SERVER, USER, cael.id()));
        success(registration.edit(edit(cael, "Cael", EqClass.ROGUE, EqRace.HUMAN, CharacterType.MAIN)));
        assertThat(store.get(cael.id()).type()).isEqualTo(CharacterType.ALT);
        assertThat(store.get(aryn.id()).type()).isEqualTo(CharacterType.MAIN);
        // Bolt has nothing pending, so it becomes main at once.
        success(registration.makeMain(SERVER, USER, bolt.id()));
        assertThat(store.get(aryn.id()).type()).isEqualTo(CharacterType.ALT);

        // Aryn's change to alt is still pending, so it cannot become main again until it is decided.
        String pending = "Aryn already has a change to alt waiting for an officer's approval. "
                + "Ask for another change once an officer has decided.";
        assertThat(refused(registration.makeMain(SERVER, USER, aryn.id()))).isEqualTo(pending);
        assertThat(refused(registration.edit(edit(aryn, "Aryn", EqClass.CLERIC, EqRace.HUMAN,
                CharacterType.MAIN)))).isEqualTo(pending);
        assertThat(store.get(bolt.id()).type()).isEqualTo(CharacterType.MAIN);
        assertThat(store.changes()).hasSize(2);

        success(registration.approve(SERVER, OFFICER, changeOf(aryn).id()));
        success(registration.makeMain(SERVER, USER, aryn.id()));

        assertThat(store.get(aryn.id()).type()).isEqualTo(CharacterType.MAIN);
        assertThat(store.get(bolt.id()).type()).isEqualTo(CharacterType.ALT);
        assertThat(store.changes()).hasSize(2);
    }

    // ---------------------------------------------------------------- helpers

    private void approval(boolean on) {
        store.approvalRequired(SERVER, on);
    }

    private RegisteredCharacter added(String name, EqClass eqClass, EqRace race, CharacterType type) {
        return success(registration.add(new AddCharacter(SERVER, USER, name, eqClass, race, type)));
    }

    private static EditCharacter edit(RegisteredCharacter character, String name, EqClass eqClass, EqRace race,
            CharacterType type) {
        return new EditCharacter(SERVER, USER, character.id(), name, eqClass, race, type);
    }

    private CharacterChange onlyPending() {
        assertThat(registration.pending(SERVER)).hasSize(1);
        return registration.pending(SERVER).get(0).change();
    }

    private CharacterChange pendingOfKind(ChangeKind kind) {
        return registration.pending(SERVER).stream()
                .map(ChangeDetails::change)
                .filter(c -> c.kind() == kind)
                .findFirst()
                .orElseThrow();
    }

    private CharacterChange changeOf(RegisteredCharacter character) {
        return store.changes().stream()
                .filter(c -> c.characterId() == character.id())
                .findFirst()
                .orElseThrow();
    }

    private static <T> T success(RegistryResult<T> result) {
        assertThat(result).isInstanceOf(RegistryResult.Success.class);
        return ((RegistryResult.Success<T>) result).value();
    }

    private static String refused(RegistryResult<?> result) {
        assertThat(result).isInstanceOf(RegistryResult.Refused.class);
        return ((RegistryResult.Refused<?>) result).reason();
    }
}
