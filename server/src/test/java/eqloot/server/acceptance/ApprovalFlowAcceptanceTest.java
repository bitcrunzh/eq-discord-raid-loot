package eqloot.server.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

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
import eqloot.server.registry.ChangeKind;
import eqloot.server.registry.ChangeStatus;
import eqloot.server.registry.ChangeView;
import eqloot.server.registry.CharacterRegistry;
import eqloot.server.registry.CharacterState;
import eqloot.server.registry.CharacterType;
import eqloot.server.registry.CharacterView;
import eqloot.server.registry.EditCharacter;
import eqloot.server.registry.RegistryResult;
import eqloot.server.registry.persistence.DiscordServerEntity;
import eqloot.server.registry.persistence.DiscordServerRepository;
import eqloot.server.registry.persistence.EqCharacterRepository;
import eqloot.server.registry.persistence.MemberEntity;
import eqloot.server.registry.persistence.MemberRepository;
import eqloot.shared.EqClass;
import eqloot.shared.EqRace;

/**
 * Acceptance tests for spec 002 task T4: the approval flow (R9, R10; AC13 to AC15).
 *
 * <p>Officer status comes from Discord roles (T7) and is checked by the adapters that call
 * {@code approve} and {@code reject}. These tests only need the deciding officer to be a
 * member of the server. Notifying officers in Discord is T10 and is not tested here; AC13's
 * "officers are notified" is covered as far as T4 goes: the change is recorded and listed by
 * {@link CharacterRegistry#pending(long)}.
 *
 * <p>Each test uses a fresh Discord server with a random id, so tests do not see each
 * other's data. The tests are not transactional, so each registry call commits as it would
 * when called from the website or Discord.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class ApprovalFlowAcceptanceTest {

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
    private MemberEntity officer;

    @BeforeEach
    void givenAServerWithTwoMembersAndAnOfficer() {
        server = servers.saveAndFlush(new DiscordServerEntity(snowflake(), "Guild A"));
        member = members.saveAndFlush(new MemberEntity(server, snowflake(), "Member One"));
        otherMember = members.saveAndFlush(new MemberEntity(server, snowflake(), "Member Two"));
        officer = members.saveAndFlush(new MemberEntity(server, snowflake(), "Officer"));
    }

    // ---------------------------------------------------------------- AC13 / R9, R10: adding

    @Test
    @DisplayName("AC13: Given approval required is on, when a member adds a character, then it is pending, cannot roll, and officers are notified.")
    void ac13_addedCharacterIsPendingAndListedForOfficers() {
        // Given
        approvalRequired(true);

        // When
        RegistryResult<CharacterView> result =
                registry.add(add(member, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN));

        // Then it is pending, so it cannot be used to roll
        CharacterView aryn = success(result);
        assertThat(aryn.state()).isEqualTo(CharacterState.PENDING);
        assertThat(inList(member, aryn.id()).state()).isEqualTo(CharacterState.PENDING);
        assertThat(characters.findById(aryn.id()).orElseThrow().getState()).isEqualTo(CharacterState.PENDING);

        // and officers can see it as a pending change (Discord notification is T10)
        assertThat(registry.pending(server.getId()))
                .singleElement()
                .satisfies(change -> {
                    assertThat(change.characterId()).isEqualTo(aryn.id());
                    assertThat(change.characterName()).isEqualTo("Aryn");
                    assertThat(change.kind()).isEqualTo(ChangeKind.ADD);
                    assertThat(change.status()).isEqualTo(ChangeStatus.PENDING);
                    assertThat(change.requestedByDiscordUserId()).isEqualTo(member.getDiscordUserId());
                });
    }

    @Test
    @DisplayName("AC13 / R10: the member sees their new character's change as pending")
    void ac13_memberSeesTheirPendingAdd() {
        approvalRequired(true);

        CharacterView aryn = added(member, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);

        assertThat(registry.changes(server.getId(), member.getDiscordUserId()))
                .singleElement()
                .satisfies(change -> {
                    assertThat(change.characterId()).isEqualTo(aryn.id());
                    assertThat(change.kind()).isEqualTo(ChangeKind.ADD);
                    assertThat(change.status()).isEqualTo(ChangeStatus.PENDING);
                });
        assertThat(registry.changes(server.getId(), otherMember.getDiscordUserId())).isEmpty();
    }

    @Test
    @DisplayName("AC13 / R9: adding an alt and adding a persona need approval too")
    void ac13_addingAltOrPersonaIsPending() {
        CharacterView aryn = added(member, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);
        approvalRequired(true);

        CharacterView bolt = added(member, "Bolt", EqClass.WARRIOR, EqRace.OGRE, CharacterType.ALT);
        CharacterView persona = added(member, "Aryn", EqClass.WIZARD, EqRace.GNOME, CharacterType.PERSONA);

        assertThat(List.of(bolt, persona)).extracting(CharacterView::state).containsOnly(CharacterState.PENDING);
        assertThat(inList(member, aryn.id()).state()).isEqualTo(CharacterState.ACTIVE);
        assertThat(registry.pending(server.getId()))
                .extracting(ChangeView::characterId, ChangeView::kind)
                .containsExactlyInAnyOrder(
                        tuple(bolt.id(), ChangeKind.ADD),
                        tuple(persona.id(), ChangeKind.ADD));
    }

    @Test
    @DisplayName("AC13 / R10: when an officer approves a new character, it becomes active and is no longer pending")
    void ac13_approvedNewCharacterBecomesActive() {
        approvalRequired(true);
        CharacterView aryn = added(member, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);
        ChangeView change = onlyPendingChange();

        RegistryResult<ChangeView> result =
                registry.approve(server.getId(), officer.getDiscordUserId(), change.id());

        assertThat(success(result).status()).isEqualTo(ChangeStatus.APPROVED);
        CharacterView listed = inList(member, aryn.id());
        assertThat(listed.state()).isEqualTo(CharacterState.ACTIVE);
        assertThat(listed.type()).isEqualTo(CharacterType.MAIN);
        assertThat(listed.eqClass()).isEqualTo(EqClass.CLERIC);
        assertThat(registry.pending(server.getId())).isEmpty();
        assertThat(registry.changes(server.getId(), member.getDiscordUserId()))
                .singleElement()
                .extracting(ChangeView::status).isEqualTo(ChangeStatus.APPROVED);
    }

    @Test
    @DisplayName("AC13 / R4: a new main added while approval is on demotes the old main only when approved")
    void ac13_pendingNewMainDemotesOldMainOnlyOnApproval() {
        CharacterView aryn = added(member, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);
        approvalRequired(true);

        CharacterView bolt = added(member, "Bolt", EqClass.WARRIOR, EqRace.OGRE, CharacterType.MAIN);

        // Before approval Aryn is still the active main
        assertThat(bolt.state()).isEqualTo(CharacterState.PENDING);
        assertThat(inList(member, aryn.id()).type()).isEqualTo(CharacterType.MAIN);
        assertThat(inList(member, aryn.id()).state()).isEqualTo(CharacterState.ACTIVE);

        success(registry.approve(server.getId(), officer.getDiscordUserId(), onlyPendingChange().id()));

        assertThat(inList(member, bolt.id()).type()).isEqualTo(CharacterType.MAIN);
        assertThat(inList(member, bolt.id()).state()).isEqualTo(CharacterState.ACTIVE);
        assertThat(inList(member, aryn.id()).type()).isEqualTo(CharacterType.ALT);
    }

    @Test
    @DisplayName("AC13: officers see pending changes of all members in their server, and only their server")
    void ac13_pendingListIsPerServerAndCoversAllMembers() {
        approvalRequired(true);
        CharacterView aryn = added(member, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);
        CharacterView cyra = added(otherMember, "Cyra", EqClass.WIZARD, EqRace.GNOME, CharacterType.MAIN);

        DiscordServerEntity otherServer = servers.saveAndFlush(new DiscordServerEntity(snowflake(), "Guild B"));
        otherServer.setApprovalRequired(true);
        otherServer = servers.saveAndFlush(otherServer);
        MemberEntity elsewhere = members.saveAndFlush(new MemberEntity(otherServer, snowflake(), "Elsewhere"));
        success(registry.add(new AddCharacter(otherServer.getId(), elsewhere.getDiscordUserId(), "Dorn",
                EqClass.WARRIOR, EqRace.DWARF, CharacterType.MAIN)));

        assertThat(registry.pending(server.getId()))
                .extracting(ChangeView::characterId)
                .containsExactlyInAnyOrder(aryn.id(), cyra.id());
        assertThat(registry.pending(otherServer.getId()))
                .extracting(ChangeView::characterName)
                .containsExactly("Dorn");
    }

    // ---------------------------------------------------------------- AC14 / R9, R10: class and type changes

    @Test
    @DisplayName("AC14: Given approval required is on, when a member changes their main's class, then the old class stays in use until an officer approves.")
    void ac14_mainsClassChangeKeepsOldClassUntilApproved() {
        // Given
        CharacterView aryn = added(member, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);
        approvalRequired(true);

        // When
        success(registry.edit(new EditCharacter(server.getId(), member.getDiscordUserId(), aryn.id(),
                "Aryn", EqClass.WARRIOR, EqRace.HUMAN, CharacterType.MAIN)));

        // Then the old class stays in use, and the character can still roll
        CharacterView before = inList(member, aryn.id());
        assertThat(before.eqClass()).isEqualTo(EqClass.CLERIC);
        assertThat(before.type()).isEqualTo(CharacterType.MAIN);
        assertThat(before.state()).isEqualTo(CharacterState.ACTIVE);
        assertThat(characters.findById(aryn.id()).orElseThrow().getEqClass()).isEqualTo(EqClass.CLERIC);

        // and the change is pending, for the member and for officers
        ChangeView change = onlyPendingChange();
        assertThat(change.characterId()).isEqualTo(aryn.id());
        assertThat(change.kind()).isEqualTo(ChangeKind.CHANGE_CLASS);
        assertThat(change.proposedClass()).isEqualTo(EqClass.WARRIOR);
        assertThat(registry.changes(server.getId(), member.getDiscordUserId()))
                .extracting(ChangeView::id, ChangeView::status)
                .containsExactly(tuple(change.id(), ChangeStatus.PENDING));

        // When an officer approves
        success(registry.approve(server.getId(), officer.getDiscordUserId(), change.id()));

        // Then the new class applies
        CharacterView after = inList(member, aryn.id());
        assertThat(after.eqClass()).isEqualTo(EqClass.WARRIOR);
        assertThat(after.type()).isEqualTo(CharacterType.MAIN);
        assertThat(after.state()).isEqualTo(CharacterState.ACTIVE);
        assertThat(registry.pending(server.getId())).isEmpty();
    }

    @Test
    @DisplayName("AC14 / R9: changing a main into an alt keeps it main until an officer approves")
    void ac14_mainToAltKeepsOldTypeUntilApproved() {
        CharacterView aryn = added(member, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);
        approvalRequired(true);

        success(registry.edit(new EditCharacter(server.getId(), member.getDiscordUserId(), aryn.id(),
                "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.ALT)));

        assertThat(inList(member, aryn.id()).type()).isEqualTo(CharacterType.MAIN);
        ChangeView change = onlyPendingChange();
        assertThat(change.kind()).isEqualTo(ChangeKind.CHANGE_TYPE);
        assertThat(change.proposedType()).isEqualTo(CharacterType.ALT);

        success(registry.approve(server.getId(), officer.getDiscordUserId(), change.id()));

        assertThat(inList(member, aryn.id()).type()).isEqualTo(CharacterType.ALT);
    }

    @Test
    @DisplayName("AC14 / R4: making an alt main with approval on demotes the old main only when approved")
    void ac14_makeMainDemotesOldMainOnlyOnApproval() {
        // Given
        CharacterView aryn = added(member, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);
        CharacterView bolt = added(member, "Bolt", EqClass.WARRIOR, EqRace.OGRE, CharacterType.ALT);
        approvalRequired(true);

        // When
        success(registry.makeMain(server.getId(), member.getDiscordUserId(), bolt.id()));

        // Then nothing changes yet
        assertThat(inList(member, aryn.id()).type()).isEqualTo(CharacterType.MAIN);
        assertThat(inList(member, bolt.id()).type()).isEqualTo(CharacterType.ALT);
        ChangeView change = onlyPendingChange();
        assertThat(change.characterId()).isEqualTo(bolt.id());
        assertThat(change.kind()).isEqualTo(ChangeKind.CHANGE_TYPE);
        assertThat(change.proposedType()).isEqualTo(CharacterType.MAIN);

        // When an officer approves
        success(registry.approve(server.getId(), officer.getDiscordUserId(), change.id()));

        // Then Bolt is main and Aryn an alt
        assertThat(inList(member, bolt.id()).type()).isEqualTo(CharacterType.MAIN);
        assertThat(inList(member, aryn.id()).type()).isEqualTo(CharacterType.ALT);
        assertThat(registry.list(server.getId(), member.getDiscordUserId()))
                .filteredOn(c -> c.type() == CharacterType.MAIN).hasSize(1);
    }

    // ---------------------------------------------------------------- AC15 / R10, R11: rejecting

    @Test
    @DisplayName("AC15: Given a pending change, when an officer rejects it with a reason, then the member sees the reason and nothing changes.")
    void ac15_rejectedClassChangeShowsReasonAndChangesNothing() {
        // Given
        CharacterView aryn = added(member, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);
        approvalRequired(true);
        success(registry.edit(new EditCharacter(server.getId(), member.getDiscordUserId(), aryn.id(),
                "Aryn", EqClass.WARRIOR, EqRace.HUMAN, CharacterType.MAIN)));
        ChangeView change = onlyPendingChange();

        // When
        RegistryResult<ChangeView> result = registry.reject(server.getId(), officer.getDiscordUserId(),
                change.id(), "We need you on your Cleric");

        // Then the member sees the reason
        ChangeView rejected = success(result);
        assertThat(rejected.status()).isEqualTo(ChangeStatus.REJECTED);
        assertThat(rejected.reason()).isEqualTo("We need you on your Cleric");
        assertThat(registry.changes(server.getId(), member.getDiscordUserId()))
                .singleElement()
                .satisfies(seen -> {
                    assertThat(seen.id()).isEqualTo(change.id());
                    assertThat(seen.status()).isEqualTo(ChangeStatus.REJECTED);
                    assertThat(seen.reason()).isEqualTo("We need you on your Cleric");
                });

        // and nothing changes
        CharacterView listed = inList(member, aryn.id());
        assertThat(listed.eqClass()).isEqualTo(EqClass.CLERIC);
        assertThat(listed.race()).isEqualTo(EqRace.HUMAN);
        assertThat(listed.type()).isEqualTo(CharacterType.MAIN);
        assertThat(listed.state()).isEqualTo(CharacterState.ACTIVE);
        assertThat(registry.pending(server.getId())).isEmpty();
    }

    @Test
    @DisplayName("AC15: a rejected new character never becomes active, and the member sees the reason")
    void ac15_rejectedNewCharacterNeverBecomesActive() {
        approvalRequired(true);
        CharacterView bolt = added(member, "Bolt", EqClass.WARRIOR, EqRace.OGRE, CharacterType.MAIN);
        ChangeView change = onlyPendingChange();

        success(registry.reject(server.getId(), officer.getDiscordUserId(), change.id(), "Not a guild member"));

        assertThat(registry.list(server.getId(), member.getDiscordUserId()))
                .filteredOn(c -> c.id() == bolt.id())
                .allSatisfy(c -> assertThat(c.state()).isNotEqualTo(CharacterState.ACTIVE));
        assertThat(characters.findById(bolt.id()).stream())
                .allSatisfy(stored -> assertThat(stored.getState() == CharacterState.ACTIVE && !stored.isRemoved())
                        .as("rejected character is not active").isFalse());
        assertThat(registry.changes(server.getId(), member.getDiscordUserId()))
                .singleElement()
                .satisfies(seen -> {
                    assertThat(seen.status()).isEqualTo(ChangeStatus.REJECTED);
                    assertThat(seen.reason()).isEqualTo("Not a guild member");
                });

        // A rejected change cannot be approved afterwards
        assertRefused(registry.approve(server.getId(), officer.getDiscordUserId(), change.id()));
        assertThat(registry.list(server.getId(), member.getDiscordUserId()))
                .filteredOn(c -> c.id() == bolt.id())
                .allSatisfy(c -> assertThat(c.state()).isNotEqualTo(CharacterState.ACTIVE));
    }

    @Test
    @DisplayName("AC15: after a new character is rejected, nothing has changed, so its name is free again")
    void ac15_rejectedNewCharacterDoesNotKeepItsName() {
        approvalRequired(true);
        added(member, "Bolt", EqClass.WARRIOR, EqRace.OGRE, CharacterType.MAIN);
        success(registry.reject(server.getId(), officer.getDiscordUserId(), onlyPendingChange().id(),
                "Wrong class"));

        RegistryResult<CharacterView> again =
                registry.add(add(member, "Bolt", EqClass.SHAMAN, EqRace.OGRE, CharacterType.MAIN));

        CharacterView resubmitted = success(again);
        assertThat(resubmitted.state()).isEqualTo(CharacterState.PENDING);
        assertThat(resubmitted.eqClass()).isEqualTo(EqClass.SHAMAN);
    }

    @Test
    @DisplayName("AC15 / R4: rejecting a make-main change keeps the old main")
    void ac15_rejectedMakeMainKeepsOldMain() {
        CharacterView aryn = added(member, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);
        CharacterView bolt = added(member, "Bolt", EqClass.WARRIOR, EqRace.OGRE, CharacterType.ALT);
        approvalRequired(true);
        success(registry.makeMain(server.getId(), member.getDiscordUserId(), bolt.id()));

        success(registry.reject(server.getId(), officer.getDiscordUserId(), onlyPendingChange().id(),
                "Keep the Cleric as main"));

        assertThat(inList(member, aryn.id()).type()).isEqualTo(CharacterType.MAIN);
        assertThat(inList(member, bolt.id()).type()).isEqualTo(CharacterType.ALT);
    }

    @Test
    @DisplayName("R11: a rejection may be given without a reason")
    void r11_rejectionWithoutReason() {
        CharacterView aryn = added(member, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);
        approvalRequired(true);
        success(registry.edit(new EditCharacter(server.getId(), member.getDiscordUserId(), aryn.id(),
                "Aryn", EqClass.WARRIOR, EqRace.HUMAN, CharacterType.MAIN)));

        ChangeView rejected = success(registry.reject(server.getId(), officer.getDiscordUserId(),
                onlyPendingChange().id(), null));

        assertThat(rejected.status()).isEqualTo(ChangeStatus.REJECTED);
        assertThat(inList(member, aryn.id()).eqClass()).isEqualTo(EqClass.CLERIC);
    }

    @Test
    @DisplayName("R10: a change that has been decided cannot be decided again")
    void r10_approvedChangeCannotBeRejectedAfterwards() {
        CharacterView aryn = added(member, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);
        approvalRequired(true);
        success(registry.edit(new EditCharacter(server.getId(), member.getDiscordUserId(), aryn.id(),
                "Aryn", EqClass.WARRIOR, EqRace.HUMAN, CharacterType.MAIN)));
        ChangeView change = onlyPendingChange();
        success(registry.approve(server.getId(), officer.getDiscordUserId(), change.id()));

        assertRefused(registry.reject(server.getId(), officer.getDiscordUserId(), change.id(), "Too late"));

        assertThat(inList(member, aryn.id()).eqClass()).isEqualTo(EqClass.WARRIOR);
        assertThat(registry.changes(server.getId(), member.getDiscordUserId()))
                .singleElement()
                .extracting(ChangeView::status).isEqualTo(ChangeStatus.APPROVED);
    }

    @Test
    @DisplayName("R1: a change cannot be decided through another server, or by someone who is not a member of the server")
    void r1_changeCannotBeDecidedFromOutsideItsServer() {
        approvalRequired(true);
        CharacterView aryn = added(member, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);
        ChangeView change = onlyPendingChange();

        DiscordServerEntity otherServer = servers.saveAndFlush(new DiscordServerEntity(snowflake(), "Guild B"));
        MemberEntity otherOfficer = members.saveAndFlush(new MemberEntity(otherServer, snowflake(), "Officer B"));

        assertRefused(registry.approve(otherServer.getId(), otherOfficer.getDiscordUserId(), change.id()));
        assertRefused(registry.approve(server.getId(), otherOfficer.getDiscordUserId(), change.id()));
        assertRefused(registry.reject(otherServer.getId(), otherOfficer.getDiscordUserId(), change.id(), "No"));

        assertThat(inList(member, aryn.id()).state()).isEqualTo(CharacterState.PENDING);
        assertThat(registry.pending(server.getId()))
                .extracting(ChangeView::id).containsExactly(change.id());
    }

    // ---------------------------------------------------------------- R9: other edits apply at once

    @Test
    @DisplayName("R9: with approval on, renaming and changing race take effect at once")
    void r9_renameAndRaceChangeApplyAtOnce() {
        CharacterView aryn = added(member, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);
        approvalRequired(true);

        CharacterView edited = success(registry.edit(new EditCharacter(server.getId(), member.getDiscordUserId(),
                aryn.id(), "Arynna", EqClass.CLERIC, EqRace.DWARF, CharacterType.MAIN)));

        assertThat(edited.name()).isEqualTo("Arynna");
        assertThat(edited.race()).isEqualTo(EqRace.DWARF);
        CharacterView listed = inList(member, aryn.id());
        assertThat(listed.name()).isEqualTo("Arynna");
        assertThat(listed.race()).isEqualTo(EqRace.DWARF);
        assertThat(listed.eqClass()).isEqualTo(EqClass.CLERIC);
        assertThat(listed.type()).isEqualTo(CharacterType.MAIN);
        assertThat(listed.state()).isEqualTo(CharacterState.ACTIVE);
        assertThat(registry.pending(server.getId())).isEmpty();
    }

    @Test
    @DisplayName("R9: with approval on, an edit that renames and changes class renames at once and keeps the class pending")
    void r9_renameAppliesAtOnceWhileClassChangeIsPending() {
        CharacterView aryn = added(member, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);
        approvalRequired(true);

        success(registry.edit(new EditCharacter(server.getId(), member.getDiscordUserId(), aryn.id(),
                "Arynna", EqClass.WARRIOR, EqRace.HUMAN, CharacterType.MAIN)));

        CharacterView listed = inList(member, aryn.id());
        assertThat(listed.name()).isEqualTo("Arynna");
        assertThat(listed.eqClass()).isEqualTo(EqClass.CLERIC);
        ChangeView change = onlyPendingChange();
        assertThat(change.kind()).isEqualTo(ChangeKind.CHANGE_CLASS);
        assertThat(change.proposedClass()).isEqualTo(EqClass.WARRIOR);

        success(registry.approve(server.getId(), officer.getDiscordUserId(), change.id()));

        CharacterView after = inList(member, aryn.id());
        assertThat(after.name()).isEqualTo("Arynna");
        assertThat(after.eqClass()).isEqualTo(EqClass.WARRIOR);
    }

    @Test
    @DisplayName("R9: with approval on, removing a character takes effect at once")
    void r9_removeAppliesAtOnce() {
        added(member, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);
        CharacterView bolt = added(member, "Bolt", EqClass.WARRIOR, EqRace.OGRE, CharacterType.ALT);
        approvalRequired(true);

        success(registry.remove(server.getId(), member.getDiscordUserId(), bolt.id()));

        assertThat(registry.list(server.getId(), member.getDiscordUserId()))
                .extracting(CharacterView::id).doesNotContain(bolt.id());
        assertThat(characters.findById(bolt.id()).orElseThrow().isRemoved()).isTrue();
        assertThat(registry.pending(server.getId())).isEmpty();
    }

    // ---------------------------------------------------------------- approval off: unchanged

    @Test
    @DisplayName("R9: with approval off (the default), adds, class changes and make-main apply at once and nothing is pending")
    void r9_approvalOffAppliesEverythingAtOnce() {
        assertThat(server.isApprovalRequired()).isFalse();

        CharacterView aryn = added(member, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);
        CharacterView bolt = added(member, "Bolt", EqClass.WARRIOR, EqRace.OGRE, CharacterType.ALT);
        success(registry.edit(new EditCharacter(server.getId(), member.getDiscordUserId(), aryn.id(),
                "Aryn", EqClass.WARRIOR, EqRace.HUMAN, CharacterType.MAIN)));
        success(registry.makeMain(server.getId(), member.getDiscordUserId(), bolt.id()));

        assertThat(aryn.state()).isEqualTo(CharacterState.ACTIVE);
        assertThat(bolt.state()).isEqualTo(CharacterState.ACTIVE);
        assertThat(inList(member, aryn.id()).eqClass()).isEqualTo(EqClass.WARRIOR);
        assertThat(inList(member, aryn.id()).type()).isEqualTo(CharacterType.ALT);
        assertThat(inList(member, bolt.id()).type()).isEqualTo(CharacterType.MAIN);
        assertThat(registry.pending(server.getId())).isEmpty();
        assertThat(registry.changes(server.getId(), member.getDiscordUserId())).isEmpty();
    }

    // ---------------------------------------------------------------- helpers

    private void approvalRequired(boolean on) {
        server.setApprovalRequired(on);
        server = servers.saveAndFlush(server);
    }

    private ChangeView onlyPendingChange() {
        List<ChangeView> pending = registry.pending(server.getId());
        assertThat(pending).hasSize(1);
        return pending.get(0);
    }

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
