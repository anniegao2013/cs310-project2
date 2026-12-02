package com.team8.splitsmart.ui;

import android.graphics.Typeface;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.team8.splitsmart.Money;
import com.team8.splitsmart.R;
import com.team8.splitsmart.SplitSmartApp;
import com.team8.splitsmart.data.Reminder;
import com.team8.splitsmart.data.User;
import com.team8.splitsmart.reminder.DebtTarget;
import com.team8.splitsmart.reminder.ReminderItem;
import com.team8.splitsmart.reminder.ReminderService;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;

/** The logged-in user's reminder inbox and the flow for sending a payment reminder. */
public class RemindersActivity extends AppCompatActivity {
    private ReminderService reminderService;
    private User user;

    private SwipeRefreshLayout swipe;
    private TextView emptyText;
    private BindingAdapter<ReminderItem> adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        user = Screens.requireUser(this);
        if (user == null) {
            return;
        }
        setContentView(R.layout.activity_list);
        setTitle(R.string.reminders);
        getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        reminderService = SplitSmartApp.get().reminders();

        swipe = findViewById(R.id.swipe);
        emptyText = findViewById(R.id.emptyText);
        swipe.setOnRefreshListener(this::load);
        RecyclerView list = findViewById(R.id.list);
        list.setLayoutManager(new LinearLayoutManager(this));
        adapter = new BindingAdapter<>(R.layout.item_reminder, this::bindReminder, this::toggleRead);
        list.setAdapter(adapter);

        ExtendedFloatingActionButton fab = findViewById(R.id.fab);
        fab.setText(R.string.send_reminder);
        fab.setIconResource(R.drawable.ic_notification);
        fab.setOnClickListener(v -> onSendClicked());
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (user != null) {
            load();
        }
    }

    private void load() {
        swipe.setRefreshing(true);
        UiAsync.run(this, () -> reminderService.getInbox(user), items -> {
            swipe.setRefreshing(false);
            adapter.setItems(items);
            emptyText.setText(R.string.no_reminders);
            emptyText.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
        }, message -> {
            swipe.setRefreshing(false);
            UiAsync.showError(this, message);
        });
    }

    private void bindReminder(View row, ReminderItem item) {
        Reminder reminder = item.reminder;
        ((TextView) row.findViewById(R.id.avatar)).setText(GroupActivity.initial(item.senderName));

        TextView title = row.findViewById(R.id.title);
        title.setText(getString(R.string.reminder_from, item.senderName));
        title.setTypeface(null, reminder.isRead ? Typeface.NORMAL : Typeface.BOLD);

        String date = formatDate(reminder.createdAt);
        ((TextView) row.findViewById(R.id.group))
                .setText(date.isEmpty() ? item.groupName : item.groupName + " · " + date);

        TextView note = row.findViewById(R.id.note);
        if (reminder.note == null || reminder.note.trim().isEmpty()) {
            note.setVisibility(View.GONE);
        } else {
            note.setVisibility(View.VISIBLE);
            note.setText(reminder.note);
        }

        ((TextView) row.findViewById(R.id.amount)).setText(Money.format(reminder.amountCents));

        TextView toggle = row.findViewById(R.id.toggleRead);
        toggle.setText(reminder.isRead ? R.string.mark_unread : R.string.mark_read);
        toggle.setOnClickListener(v -> toggleRead(item));
    }

    private void toggleRead(ReminderItem item) {
        boolean read = !item.reminder.isRead;
        UiAsync.run(this, () -> reminderService.setRead(item.reminder.reminderId, user, read), updated -> {
            item.reminder.isRead = read;
            item.reminder.readAt = updated == null ? null : updated.readAt;
            adapter.notifyDataSetChanged();
        });
    }

    private void onSendClicked() {
        UiAsync.run(this, () -> reminderService.getDebtors(user), targets -> {
            if (targets.isEmpty()) {
                UiAsync.showError(this, getString(R.string.no_debtors));
                return;
            }
            String[] labels = new String[targets.size()];
            for (int i = 0; i < targets.size(); i++) {
                DebtTarget target = targets.get(i);
                labels[i] = String.format(Locale.US, "%s · %s · %s",
                        target.recipientName, target.groupName, Money.format(target.amountCents));
            }
            new MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.choose_member)
                    .setItems(labels, (dialog, which) -> showSendDialog(targets.get(which)))
                    .setNegativeButton(R.string.cancel, null)
                    .show();
        });
    }

    private void showSendDialog(DebtTarget target) {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_reminder, null);
        ((TextView) view.findViewById(R.id.reminderSummary)).setText(getString(
                R.string.reminder_summary, target.recipientName,
                Money.format(target.amountCents), target.groupName));
        TextInputLayout noteLayout = view.findViewById(R.id.noteLayout);
        noteLayout.setHint(R.string.note_optional);
        TextInputEditText noteInput = view.findViewById(R.id.noteInput);

        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle(getString(R.string.remind_member, target.recipientName))
                .setView(view)
                .setPositiveButton(R.string.send_reminder, null)
                .setNegativeButton(R.string.cancel, null)
                .show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String note = AuthActivity.text(noteInput);
            UiAsync.run(this,
                    () -> reminderService.sendReminder(target.groupId, target.recipientId, user, note),
                    reminder -> {
                        dialog.dismiss();
                        UiAsync.showError(this, getString(R.string.reminder_sent));
                    },
                    message -> UiAsync.showError(this, message));
        });
    }

    private String formatDate(String iso) {
        if (iso == null || iso.length() < 10) {
            return "";
        }
        try {
            return LocalDate.parse(iso.substring(0, 10))
                    .format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US));
        } catch (DateTimeParseException e) {
            return "";
        }
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }
}
