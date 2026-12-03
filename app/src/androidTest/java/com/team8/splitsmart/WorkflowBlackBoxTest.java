package com.team8.splitsmart;

import static androidx.test.espresso.Espresso.onData;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.Espresso.openActionBarOverflowOrOptionsMenu;
import static androidx.test.espresso.Espresso.pressBack;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.closeSoftKeyboard;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.doesNotExist;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.RootMatchers.isPlatformPopup;
import static androidx.test.espresso.matcher.ViewMatchers.hasDescendant;
import static androidx.test.espresso.matcher.ViewMatchers.hasSibling;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.isEnabled;
import static androidx.test.espresso.matcher.ViewMatchers.withEffectiveVisibility;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;

import static org.hamcrest.CoreMatchers.allOf;
import static org.hamcrest.CoreMatchers.not;
import static org.hamcrest.Matchers.hasToString;

import android.os.SystemClock;
import android.view.View;

import androidx.test.espresso.NoMatchingViewException;
import androidx.test.espresso.matcher.ViewMatchers.Visibility;
import androidx.test.ext.junit.rules.ActivityScenarioRule;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.team8.splitsmart.ui.AuthActivity;

import org.hamcrest.Matcher;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Black-box system tests for the login, group-membership and expense workflows. Each test drives the
 * real screens and checks only what a user can see. Each test registers fresh accounts so it
 * can run independently.
 */
@RunWith(AndroidJUnit4.class)
public class WorkflowBlackBoxTest {
    private static final String PASSWORD = "fighton123";
    private static final long NETWORK_TIMEOUT = 45_000;
    private static final long DIALOG_TIMEOUT = 10_000;

    /** Ten-digit USC IDs and matching emails that are unique for every account created. */
    private static final AtomicLong IDS =
            new AtomicLong(System.currentTimeMillis() % 1_000_000_000L);

    @Rule
    public ActivityScenarioRule<AuthActivity> rule = new ActivityScenarioRule<>(AuthActivity.class);

    private static final class Account {
        final String name;
        final String email;
        final String uscId;

        Account(String label) {
            long value = 1_000_000_000L + Math.floorMod(IDS.incrementAndGet(), 1_000_000_000L);
            this.uscId = String.valueOf(value);
            this.email = "bb" + uscId + "@usc.edu";
            this.name = "BB " + label + " " + uscId;
        }
    }

    // ----- Helpers -----

    private static void waitForView(Matcher<View> matcher) {
        waitForView(matcher, NETWORK_TIMEOUT);
    }

    private static void waitForView(Matcher<View> matcher, long timeoutMs) {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        AssertionError last = null;
        while (SystemClock.uptimeMillis() <= deadline) {
            try {
                onView(matcher).check(matches(isDisplayed()));
                return;
            } catch (AssertionError e) {
                last = e;
            } catch (NoMatchingViewException e) {
                last = new AssertionError(e);
            } catch (RuntimeException e) {
                last = new AssertionError(e);
            }
            SystemClock.sleep(200);
        }
        if (last != null) {
            throw last;
        }
        throw new AssertionError("View did not appear: " + matcher);
    }

    private static void waitForText(String text) {
        waitForView(allOf(withText(text), withEffectiveVisibility(Visibility.VISIBLE)));
    }

    private static void openOverflowMenu() {
        openActionBarOverflowOrOptionsMenu(
                InstrumentationRegistry.getInstrumentation().getTargetContext());
    }

    private static void register(Account account) {
        onView(withId(R.id.registerTab)).perform(click());
        onView(withId(R.id.nameInput)).perform(scrollTo(), replaceText(account.name));
        onView(withId(R.id.emailInput)).perform(scrollTo(), replaceText(account.email));
        onView(withId(R.id.uscIdInput)).perform(scrollTo(), replaceText(account.uscId));
        onView(withId(R.id.passwordInput))
                .perform(scrollTo(), replaceText(PASSWORD), closeSoftKeyboard());
        onView(withId(R.id.submitButton)).perform(scrollTo(), click());
        waitForView(allOf(withId(R.id.fab), withText("New group")));
    }

    private static void logIn(Account account, String password) {
        onView(withId(R.id.loginTab)).perform(click());
        onView(withId(R.id.emailInput)).perform(scrollTo(), replaceText(account.email));
        onView(withId(R.id.passwordInput))
                .perform(scrollTo(), replaceText(password), closeSoftKeyboard());
        onView(withId(R.id.submitButton)).perform(scrollTo(), click());
    }

    private static void logOut() {
        openOverflowMenu();
        onView(withText("Log out")).perform(click());
        waitForView(allOf(withId(R.id.loginTab), isDisplayed()));
    }

    private static void createGroup(String name) {
        waitForView(allOf(withId(R.id.fab), withText("New group")));
        onView(withId(R.id.fab)).perform(click());
        waitForView(allOf(withId(R.id.firstInput), isDisplayed()), DIALOG_TIMEOUT);
        onView(withId(R.id.firstInput)).perform(replaceText(name), closeSoftKeyboard());
        onView(withId(android.R.id.button1)).perform(click());
        waitForView(allOf(withId(R.id.fab), withText("Add expense")));
    }

    private static void openMembers() {
        openOverflowMenu();
        onView(withText("Members")).perform(click());
        waitForView(allOf(withId(R.id.fab), withText("Add member")));
    }

    private static void addMember(String email) {
        onView(withId(R.id.fab)).perform(click());
        waitForView(allOf(withId(R.id.firstInput), isDisplayed()), DIALOG_TIMEOUT);
        onView(withId(R.id.firstInput)).perform(replaceText(email), closeSoftKeyboard());
        onView(withId(android.R.id.button1)).perform(click());
    }

    private static void openExpenseForm() {
        waitForView(allOf(withId(R.id.fab), withText("Add expense")));
        onView(withId(R.id.fab)).perform(click());
        waitForView(allOf(withId(R.id.titleInput), isDisplayed()));
    }

    private static void enterExpense(String title, String amount, Account partner) {
        onView(withId(R.id.titleInput)).perform(scrollTo(), replaceText(title), closeSoftKeyboard());
        onView(withId(R.id.amountInput))
                .perform(scrollTo(), replaceText(amount), closeSoftKeyboard());
        onView(allOf(withId(R.id.checkbox), withText(partner.name))).perform(scrollTo(), click());
    }

    private static void submitExpense(String title) {
        onView(withId(R.id.saveButton)).perform(scrollTo(), click());
        waitForView(allOf(withId(R.id.title), withText(title)));
    }

    private static void saveExpense(String title, String amount, Account partner) {
        enterExpense(title, amount, partner);
        submitExpense(title);
    }

    private static void createTwoMemberGroup(Account owner, Account partner) {
        register(partner);
        logOut();
        register(owner);
        createGroup("BB split " + owner.uscId);

        openMembers();
        addMember(partner.email);
        waitForView(allOf(withId(R.id.secondary), withText(partner.email), isDisplayed()));
        pressBack();
        waitForView(allOf(withId(R.id.fab), withText("Add expense")));
    }

    private static void assertPartnerBalance(Account partner, String amount) {
        openOverflowMenu();
        onView(withText("Balances")).perform(click());
        Matcher<View> partnerDebt = allOf(withId(R.id.secondary), withText(partner.name + " owes you"));
        waitForView(partnerDebt);
        onView(allOf(withId(R.id.trailing), withText(amount))).check(matches(isDisplayed()));
    }

    private static void enterShare(String participantLabel, String share) {
        onView(allOf(withId(R.id.shareInput),
                hasSibling(allOf(withId(R.id.checkbox), withText(participantLabel)))))
                .perform(scrollTo(), replaceText(share), closeSoftKeyboard());
    }

    private static void selectCategory(String label) {
        onView(withId(R.id.categorySpinner)).perform(scrollTo(), click());
        onData(hasToString(label)).inRoot(isPlatformPopup()).perform(click());
    }

    /** Waits until no view matches, the inverse of {@link #waitForView(Matcher)}. */
    private static void waitForGone(Matcher<View> matcher) {
        long deadline = SystemClock.uptimeMillis() + NETWORK_TIMEOUT;
        AssertionError last = null;
        while (SystemClock.uptimeMillis() <= deadline) {
            try {
                onView(matcher).check(doesNotExist());
                return;
            } catch (AssertionError e) {
                last = e;
            }
            SystemClock.sleep(200);
        }
        throw last != null ? last : new AssertionError("View did not disappear: " + matcher);
    }

    private static void checkParticipant(String label) {
        onView(allOf(withId(R.id.checkbox), withText(label))).perform(scrollTo(), click());
    }

    private static void assertShare(String participantLabel, String expected) {
        onView(allOf(withId(R.id.shareText),
                hasSibling(allOf(withId(R.id.checkbox), withText(participantLabel)))))
                .check(matches(withText(expected)));
    }

    /** Reads the balance row whose primary name is {@code otherName}, disambiguating rows with equal amounts. */
    private static void assertPairAmount(String otherName, String expected) {
        onView(allOf(withId(R.id.trailing), hasSibling(hasDescendant(withText(otherName)))))
                .check(matches(withText(expected)));
    }

    private static void assertSummaryValue(String label, String expected) {
        onView(allOf(withId(R.id.value), hasSibling(allOf(withId(R.id.label), withText(label)))))
                .check(matches(withText(expected)));
    }

    /**
     * Registers three accounts so {@code owner} has the lowest user ID, so that when the owner creates the
     * group and the other two are added as members, the member list (ordered by join date, then user ID) is
     * [owner, second, third]. That makes the equal-split leftover cent, which goes to the first participant,
     * land on the owner.
     */
    private static void createThreeMemberGroup(Account owner, Account second, Account third) {
        register(owner);
        logOut();
        register(second);
        logOut();
        register(third);
        logOut();

        logIn(owner, PASSWORD);
        waitForView(allOf(withId(R.id.fab), withText("New group")));
        createGroup("BB three group " + owner.uscId);

        openMembers();
        addMember(second.email);
        waitForView(allOf(withId(R.id.secondary), withText(second.email), isDisplayed()));
        waitForGone(withText("Member added"));
        addMember(third.email);
        waitForView(allOf(withId(R.id.secondary), withText(third.email), isDisplayed()));
        pressBack();
        waitForView(allOf(withId(R.id.fab), withText("Add expense")));
    }

    // ----- BB-6 through BB-10 -----

    /** BB-6: a wrong password is rejected and the correct password logs the same user in. */
    @Test
    public void wrongPasswordThenCorrectLoginSucceeds() {
        Account account = new Account("Login");
        register(account);
        logOut();

        logIn(account, "definitely-wrong");
        waitForText("Incorrect email or password");

        onView(withId(R.id.passwordInput))
                .perform(scrollTo(), replaceText(PASSWORD), closeSoftKeyboard());
        onView(withId(R.id.submitButton)).perform(scrollTo(), click());
        waitForView(allOf(withId(R.id.fab), withText("New group")));
    }

    /** BB-7: creating a group with a blank name shows an error on the name field. */
    @Test
    public void blankGroupNameIsRejected() {
        register(new Account("Group"));

        waitForView(allOf(withId(R.id.fab), withText("New group")));
        onView(withId(R.id.fab)).perform(click());
        waitForView(allOf(withId(R.id.firstInput), isDisplayed()), DIALOG_TIMEOUT);

        onView(withId(android.R.id.button1)).perform(click());
        waitForText("Group name cannot be empty");
        onView(withId(R.id.firstInput)).check(matches(isDisplayed()));
    }

    /** BB-8: adding an email that has no account shows the unregistered-user error. */
    @Test
    public void unregisteredMemberEmailIsRejected() {
        Account account = new Account("Owner");
        register(account);
        createGroup("BB group " + account.uscId);
        openMembers();

        String unknownEmail = "ghost" + account.uscId + "@usc.edu";
        addMember(unknownEmail);
        waitForText("No registered user has the email " + unknownEmail);
    }

    /** BB-9: a zero amount is rejected on the form and the expense cannot be saved. */
    @Test
    public void nonPositiveExpenseAmountIsRejected() {
        Account account = new Account("Amount");
        register(account);
        createGroup("BB amount group " + account.uscId);
        openExpenseForm();

        onView(withId(R.id.titleInput))
                .perform(scrollTo(), replaceText("Zero amount"), closeSoftKeyboard());
        onView(withId(R.id.amountInput))
                .perform(scrollTo(), replaceText("0"), closeSoftKeyboard());

        waitForText("Amount must be greater than $0.00");
        onView(withId(R.id.saveButton)).check(matches(not(isEnabled())));
    }

    /** BB-10: an equal split is saved, listed in history, and produces a $5.00 balance. */
    @Test
    public void equalSplitExpenseAppearsInHistoryAndBalances() {
        Account owner = new Account("Payer");
        Account partner = new Account("Partner");

        createTwoMemberGroup(owner, partner);
        openExpenseForm();
        saveExpense("Dinner", "10.00", partner);

        onView(allOf(withId(R.id.amount), withText("$10.00"))).check(matches(isDisplayed()));
        assertPartnerBalance(partner, "$5.00");
    }

    @Test
    public void exactSplitCanBeSavedAfterCorrectingShares() {
        Account owner = new Account("Payer");
        Account partner = new Account("Partner");
        createTwoMemberGroup(owner, partner);
        openExpenseForm();
        enterExpense("Exact dinner", "10.00", partner);
        onView(allOf(withId(R.id.exactButton), withText("Exact"))).perform(scrollTo(), click());
        enterShare(owner.name + " (you) · payer", "6.00");
        enterShare(partner.name, "3.99");
        onView(withId(R.id.saveButton)).check(matches(not(isEnabled())));

        enterShare(partner.name, "4.00");
        onView(withId(R.id.saveButton)).check(matches(isEnabled()));
        submitExpense("Exact dinner");
        assertPartnerBalance(partner, "$4.00");
    }

    @Test
    public void percentageSplitAppearsInBalances() {
        Account owner = new Account("Payer");
        Account partner = new Account("Partner");
        createTwoMemberGroup(owner, partner);
        openExpenseForm();
        enterExpense("Percentage dinner", "20.00", partner);
        onView(allOf(withId(R.id.percentButton), withText("Percent"))).perform(scrollTo(), click());
        enterShare(owner.name + " (you) · payer", "75");
        enterShare(partner.name, "25");

        submitExpense("Percentage dinner");
        onView(allOf(withId(R.id.amount), withText("$20.00"))).check(matches(isDisplayed()));
        assertPartnerBalance(partner, "$5.00");
    }

    @Test
    public void partialSettlementAppearsInHistoryAndReducesBalance() {
        Account owner = new Account("Payer");
        Account partner = new Account("Partner");
        createTwoMemberGroup(owner, partner);
        openExpenseForm();
        saveExpense("Dinner", "10.00", partner);
        assertPartnerBalance(partner, "$5.00");
        pressBack();
        waitForView(allOf(withId(R.id.title), withText("Dinner")));

        openOverflowMenu();
        onView(withText("Record settlement")).perform(click());
        waitForView(allOf(withId(R.id.amountInput), withText("5.00")));
        onView(withId(R.id.amountInput)).perform(replaceText("2.00"), closeSoftKeyboard());
        onView(withId(android.R.id.button1)).perform(click());

        waitForView(allOf(withId(R.id.title), withText("Settlement")));
        onView(allOf(withId(R.id.amount), withText("$2.00"))).check(matches(isDisplayed()));
        assertPartnerBalance(partner, "$3.00");
    }

    @Test
    public void editingExpenseUpdatesHistoryAndBalance() {
        Account owner = new Account("Payer");
        Account partner = new Account("Partner");
        createTwoMemberGroup(owner, partner);
        openExpenseForm();
        saveExpense("Dinner", "10.00", partner);
        assertPartnerBalance(partner, "$5.00");
        pressBack();
        waitForView(allOf(withId(R.id.title), withText("Dinner")));

        onView(allOf(withId(R.id.title), withText("Dinner"))).perform(click());
        onView(allOf(withId(android.R.id.button1), withText("Edit"))).perform(click());
        waitForView(allOf(withId(R.id.amountInput), withText("10.00")));
        onView(withId(R.id.amountInput)).perform(scrollTo(), replaceText("14.00"), closeSoftKeyboard());
        onView(withId(R.id.saveButton)).perform(scrollTo(), click());

        waitForView(allOf(withId(R.id.amount), withText("$14.00")));
        onView(withId(R.id.historyLabel)).check(matches(withText("History · 1 transaction")));
        onView(allOf(withId(R.id.title), withText("Dinner"))).check(matches(isDisplayed()));
        assertPartnerBalance(partner, "$7.00");
    }

    @Test
    public void historySearchAndCategoryFilterWorkTogether() {
        Account owner = new Account("Payer");
        Account partner = new Account("Partner");
        createTwoMemberGroup(owner, partner);
        openExpenseForm();
        selectCategory("Food");
        saveExpense("Groceries", "12.00", partner);
        openExpenseForm();
        selectCategory("Food");
        saveExpense("Dinner", "10.00", partner);
        openExpenseForm();
        saveExpense("Dinner supplies", "4.00", partner);

        Matcher<View> dinner = allOf(withId(R.id.title), withText("Dinner"));
        Matcher<View> supplies = allOf(withId(R.id.title), withText("Dinner supplies"));
        Matcher<View> groceries = allOf(withId(R.id.title), withText("Groceries"));
        onView(withId(R.id.searchInput)).perform(replaceText("Dinner"), closeSoftKeyboard());
        waitForView(allOf(withId(R.id.historyLabel), withText("History · showing 2 of 3")));
        onView(dinner).check(matches(isDisplayed()));
        onView(supplies).check(matches(isDisplayed()));
        onView(groceries).check(doesNotExist());

        selectCategory("Food");
        waitForView(allOf(withId(R.id.historyLabel), withText("History · showing 1 of 3")));
        onView(dinner).check(matches(isDisplayed()));
        onView(supplies).check(doesNotExist());

        selectCategory("All categories");
        waitForView(allOf(withId(R.id.historyLabel), withText("History · showing 2 of 3")));
        onView(dinner).check(matches(isDisplayed()));
        onView(supplies).check(matches(isDisplayed()));
        onView(groceries).check(doesNotExist());
    }

    // ----- BB-16 through BB-20 (author: Angela Zhuang) -----

    /** BB-16: registering a second account with an email that is already taken is rejected. */
    @Test
    public void duplicateEmailRegistrationIsRejected() {
        Account existing = new Account("Original");
        register(existing);
        logOut();

        // Every field is valid on its own; only the email collides with the existing account.
        Account other = new Account("Copycat");
        onView(withId(R.id.registerTab)).perform(click());
        onView(withId(R.id.nameInput)).perform(scrollTo(), replaceText(other.name));
        onView(withId(R.id.emailInput)).perform(scrollTo(), replaceText(existing.email));
        onView(withId(R.id.uscIdInput)).perform(scrollTo(), replaceText(other.uscId));
        onView(withId(R.id.passwordInput))
                .perform(scrollTo(), replaceText(PASSWORD), closeSoftKeyboard());
        onView(withId(R.id.submitButton)).perform(scrollTo(), click());

        waitForText("An account with this email already exists");
        onView(withId(R.id.submitButton)).check(matches(isDisplayed()));
    }

    /** BB-17: adding someone who is already in the group shows an error instead of a duplicate. */
    @Test
    public void addingExistingMemberAgainIsRejected() {
        Account owner = new Account("Owner");
        Account partner = new Account("Partner");
        createTwoMemberGroup(owner, partner);

        openMembers();
        addMember(partner.email);
        waitForText(partner.name + " is already in this group");
    }

    /** BB-18: a settlement one cent above the debt is rejected and nothing is recorded. */
    @Test
    public void settlementAboveAmountOwedIsRejected() {
        Account owner = new Account("Payer");
        Account partner = new Account("Partner");
        createTwoMemberGroup(owner, partner);
        openExpenseForm();
        saveExpense("Dinner", "10.00", partner);

        openOverflowMenu();
        onView(withText("Record settlement")).perform(click());
        waitForView(allOf(withId(R.id.amountInput), withText("5.00")));
        onView(withId(R.id.amountInput)).perform(replaceText("5.01"), closeSoftKeyboard());
        onView(withId(android.R.id.button1)).perform(click());

        waitForText("Amount cannot be more than the $5.00 owed");
        onView(withId(R.id.amountInput)).check(matches(isDisplayed()));
        onView(withId(android.R.id.button2)).perform(click());

        waitForView(allOf(withId(R.id.historyLabel), withText("History · 1 transaction")));
        onView(allOf(withId(R.id.title), withText("Settlement"))).check(doesNotExist());
        assertPartnerBalance(partner, "$5.00");
    }

    /** BB-19: the upper amount boundary and the two-decimal rule on the expense form. */
    @Test
    public void expenseAmountUpperBoundaryAndPrecisionAreEnforced() {
        Account account = new Account("Limit");
        register(account);
        createGroup("BB limit group " + account.uscId);
        openExpenseForm();
        onView(withId(R.id.titleInput))
                .perform(scrollTo(), replaceText("Big purchase"), closeSoftKeyboard());

        String tooLarge = "Amount cannot exceed $1,000,000.00";
        onView(withId(R.id.amountInput))
                .perform(scrollTo(), replaceText("1000000.01"), closeSoftKeyboard());
        waitForText(tooLarge);
        onView(withId(R.id.saveButton)).check(matches(not(isEnabled())));

        String precision = "Enter a valid dollar amount with at most two decimal places";
        onView(withId(R.id.amountInput))
                .perform(scrollTo(), replaceText("12.345"), closeSoftKeyboard());
        waitForText(precision);

        onView(withId(R.id.amountInput))
                .perform(scrollTo(), replaceText("1000000.00"), closeSoftKeyboard());
        onView(withText(tooLarge)).check(doesNotExist());
        onView(withText(precision)).check(doesNotExist());
    }

    /** BB-20: deleting an expense removes it from history and returns the balance to zero. */
    @Test
    public void deletingExpenseClearsHistoryAndBalance() {
        Account owner = new Account("Payer");
        Account partner = new Account("Partner");
        createTwoMemberGroup(owner, partner);
        openExpenseForm();
        saveExpense("Dinner", "10.00", partner);

        onView(allOf(withId(R.id.title), withText("Dinner"))).perform(click());
        onView(allOf(withId(android.R.id.button3), withText("Delete"))).perform(click());
        waitForText("Delete expense?");
        onView(allOf(withId(android.R.id.button1), withText("Delete"))).perform(click());

        waitForText("No expenses or settlements yet.");
        onView(allOf(withId(R.id.title), withText("Dinner"))).check(doesNotExist());

        openOverflowMenu();
        onView(withText("Balances")).perform(click());
        waitForView(allOf(withId(R.id.secondary), withText("Settled up")));
        onView(allOf(withId(R.id.trailing), withText("$0.00"))).check(matches(isDisplayed()));
    }

    // ----- BB-21 through BB-25 (author: Trent Kobielusz) -----

    /** BB-21: a settlement for the exact amount owed clears the debt on both the history and balances screens. */
    @Test
    public void fullSettlementAtExactAmountOwedSettlesUp() {
        Account owner = new Account("Payer");
        Account partner = new Account("Partner");
        createTwoMemberGroup(owner, partner);
        openExpenseForm();
        saveExpense("Dinner", "10.00", partner);
        assertPartnerBalance(partner, "$5.00");
        pressBack();
        waitForView(allOf(withId(R.id.title), withText("Dinner")));

        openOverflowMenu();
        onView(withText("Record settlement")).perform(click());
        waitForView(allOf(withId(R.id.amountInput), withText("5.00")));
        onView(withId(android.R.id.button1)).perform(click());

        waitForView(allOf(withId(R.id.title), withText("Settlement")));
        onView(withId(R.id.historyLabel)).check(matches(withText("History · 2 transactions")));

        String noOpenBalances = "You have no open balances in this group right now. A settlement records a "
                + "payment between you and a member you owe or who owes you.";
        openOverflowMenu();
        onView(withText("Record settlement")).perform(click());
        waitForText(noOpenBalances);
        onView(withId(android.R.id.button1)).perform(click());
        waitForGone(withText(noOpenBalances));

        openOverflowMenu();
        onView(withText("Balances")).perform(click());
        waitForView(allOf(withId(R.id.secondary), withText("Settled up")));
        onView(allOf(withId(R.id.trailing), withText("$0.00"))).check(matches(isDisplayed()));
        onView(withId(R.id.toPayText)).check(matches(withText("$0.00")));
        onView(withId(R.id.toReceiveText)).check(matches(withText("$0.00")));
    }

    /** BB-22: the member who owes money can record their own payment, from their own account. */
    @Test
    public void debtorCanRecordTheirOwnPayment() {
        Account owner = new Account("Payer");
        Account partner = new Account("Partner");
        createTwoMemberGroup(owner, partner);
        openExpenseForm();
        saveExpense("Dinner", "10.00", partner);
        assertPartnerBalance(partner, "$5.00");
        pressBack();
        waitForView(allOf(withId(R.id.title), withText("Dinner")));
        pressBack();
        waitForView(allOf(withId(R.id.fab), withText("New group")));

        logOut();
        logIn(partner, PASSWORD);
        waitForView(allOf(withId(R.id.fab), withText("New group")));
        String groupName = "BB split " + owner.uscId;
        onView(allOf(withId(R.id.primary), withText(groupName))).perform(click());
        waitForView(allOf(withId(R.id.title), withText("Dinner")));

        openOverflowMenu();
        onView(withText("Record settlement")).perform(click());
        waitForView(allOf(withId(R.id.amountInput), withText("5.00")));
        onView(withId(R.id.amountInput)).perform(replaceText("2.00"), closeSoftKeyboard());
        onView(withId(android.R.id.button1)).perform(click());

        waitForView(allOf(withId(R.id.title), withText("Settlement")));
        onView(allOf(withId(R.id.amount), withText("$2.00"))).check(matches(isDisplayed()));

        openOverflowMenu();
        onView(withText("Balances")).perform(click());
        waitForView(allOf(withId(R.id.secondary), withText("You owe " + owner.name)));
        onView(allOf(withId(R.id.trailing), withText("$3.00"))).check(matches(isDisplayed()));
        onView(withId(R.id.toPayText)).check(matches(withText("$3.00")));
        onView(withId(R.id.toReceiveText)).check(matches(withText("$0.00")));
    }

    /** BB-23: a three-way equal split assigns the one leftover cent exactly once, to the payer. */
    @Test
    public void threeWayEqualSplitAssignsLeftoverCentOnce() {
        Account owner = new Account("Payer");
        Account second = new Account("Second");
        Account third = new Account("Third");
        createThreeMemberGroup(owner, second, third);

        openExpenseForm();
        onView(withId(R.id.titleInput)).perform(scrollTo(), replaceText("Group dinner"), closeSoftKeyboard());
        onView(withId(R.id.amountInput)).perform(scrollTo(), replaceText("10.00"), closeSoftKeyboard());
        checkParticipant(second.name);
        checkParticipant(third.name);

        waitForText("✓ Shares add up to $10.00");
        assertShare(owner.name + " (you) · payer", "$3.34");
        assertShare(second.name, "$3.33");
        assertShare(third.name, "$3.33");

        submitExpense("Group dinner");
        onView(allOf(withId(R.id.amount), withText("$10.00"))).check(matches(isDisplayed()));

        openOverflowMenu();
        onView(withText("Balances")).perform(click());
        waitForView(allOf(withId(R.id.secondary), withText(second.name + " owes you")));
        onView(allOf(withId(R.id.secondary), withText(third.name + " owes you"))).check(matches(isDisplayed()));
        assertPairAmount(second.name, "$3.33");
        assertPairAmount(third.name, "$3.33");
        onView(withId(R.id.toReceiveText)).check(matches(withText("$6.66")));
    }

    /** BB-24: percentage splits that do not total 100% block saving; 100% exactly enables it. */
    @Test
    public void percentagesNotTotalingHundredBlockSave() {
        Account owner = new Account("Payer");
        Account partner = new Account("Partner");
        createTwoMemberGroup(owner, partner);
        openExpenseForm();
        enterExpense("Percent expense", "20.00", partner);
        onView(allOf(withId(R.id.percentButton), withText("Percent"))).perform(scrollTo(), click());

        enterShare(owner.name + " (you) · payer", "60");
        enterShare(partner.name, "39.99");
        waitForText("Percentages add up to 99.99% but must add up to 100%");
        onView(withId(R.id.saveButton)).check(matches(not(isEnabled())));

        enterShare(partner.name, "40.01");
        waitForText("Percentages add up to 100.01% but must add up to 100%");
        onView(withId(R.id.saveButton)).check(matches(not(isEnabled())));

        enterShare(partner.name, "40");
        waitForText("✓ Shares add up to $20.00");
        onView(withId(R.id.saveButton)).check(matches(isEnabled()));
    }

    /** BB-25: the monthly summary totals spending by category and leaves settlements out of it. */
    @Test
    public void monthlySummaryTotalsCategoriesAndExcludesSettlements() {
        Account owner = new Account("Payer");
        Account partner = new Account("Partner");
        createTwoMemberGroup(owner, partner);

        openExpenseForm();
        selectCategory("Food");
        saveExpense("Groceries", "12.00", partner);

        openExpenseForm();
        selectCategory("Transportation");
        saveExpense("Uber", "8.00", partner);

        openOverflowMenu();
        onView(withText("Record settlement")).perform(click());
        waitForView(allOf(withId(R.id.amountInput), withText("10.00")));
        onView(withId(R.id.amountInput)).perform(replaceText("2.00"), closeSoftKeyboard());
        onView(withId(android.R.id.button1)).perform(click());
        waitForView(allOf(withId(R.id.title), withText("Settlement")));

        openOverflowMenu();
        onView(withText("Monthly summary")).perform(click());
        waitForView(allOf(withId(R.id.value), hasSibling(allOf(withId(R.id.label), withText("Expenses created")))));
        assertSummaryValue("Expenses created", "2");
        assertSummaryValue("Total group spending", "$20.00");
        assertSummaryValue("🍔  Food", "$12.00");
        assertSummaryValue("🚗  Transportation", "$8.00");
        assertSummaryValue("🏠  Housing", "$0.00");
    }
}
